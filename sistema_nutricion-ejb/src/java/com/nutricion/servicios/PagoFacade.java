package com.nutricion.servicios;

import com.nutricion.entidades.Consulta;
import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.EstadoPago;
import com.nutricion.entidades.MetodoPago;
import com.nutricion.entidades.Pago;
import com.nutricion.entidades.Paciente;
import com.nutricion.util.ReglaNegocioException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;

/**
 * Registro de cobros liquidados por consultorio (HU-38, HU-39).
 * Hay a lo sumo un pago por consulta; se sincroniza cada vez que la consulta cambia su cobro.
 */
@Stateless
public class PagoFacade extends AbstractFacade<Pago> {

    // EJB @Stateless: cada método corre en una transacción del contenedor; el EntityManager lo inyecta el servidor.
    @PersistenceContext(unitName = "NutricionPU")
    private EntityManager em;

    public PagoFacade() {
        super(Pago.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    /** Indica si la consulta representa un cobro liquidado. */
    // Solo cuenta como ingreso si está PAGADO y con un monto mayor que cero.
    static boolean esCobroLiquidado(Consulta consulta) {
        return consulta.getEstadoPago() == EstadoPago.PAGADO && consulta.getMontoConsulta() != null
                && consulta.getMontoConsulta().signum() > 0;
    }

    /**
     * Crea, actualiza o retira el pago de la consulta según su estado de cobro.
     * La fecha del pago es la de liquidación; los cobros históricos sin ella usan la fecha de la consulta.
     */
    public void sincronizar(Consulta consulta) {
        if (consulta == null || consulta.getId() == null) {
            return;
        }
        Pago pago = deConsulta(consulta);
        // Si la consulta dejó de estar pagada, se retira su pago para que no infle los ingresos.
        if (!esCobroLiquidado(consulta)) {
            if (pago != null) {
                em.remove(pago);
            }
            return;
        }
        if (pago == null) {
            pago = new Pago();
            pago.setConsulta(consulta);
        }
        // Se copian los datos de cobro; la fecha de consulta se guarda aparte para conservarla si se borra el paciente.
        pago.setPaciente(consulta.getPaciente());
        pago.setFechaConsulta(consulta.getFecha());
        pago.setConsultorio(consulta.getPaciente().getConsultorio());
        pago.setMonto(consulta.getMontoConsulta());
        pago.setMetodo(consulta.getMetodoPago());
        pago.setEstado(EstadoPago.PAGADO);
        pago.setFecha(consulta.getFechaPago() != null ? consulta.getFechaPago() : consulta.getFecha());
        if (pago.getId() == null) {
            em.persist(pago);
        }
    }

    /** El pago asociado a la consulta, si existe (hay a lo sumo uno). */
    private Pago deConsulta(Consulta consulta) {
        return em.createQuery("SELECT p FROM Pago p WHERE p.consulta = :consulta", Pago.class)
                .setParameter("consulta", consulta).getResultStream().findFirst().orElse(null);
    }

    /** Ingresos del consultorio: suma de pagos liquidados dentro del intervalo [desde, hasta). */
    public BigDecimal ingresosEntre(Consultorio consultorio, Date desde, Date hasta) {
        BigDecimal total = em.createQuery("SELECT SUM(p.monto) FROM Pago p WHERE p.consultorio = :consultorio "
                + "AND p.estado = :pagado AND p.fecha >= :desde AND p.fecha < :hasta", BigDecimal.class)
                .setParameter("consultorio", consultorio).setParameter("pagado", EstadoPago.PAGADO)
                .setParameter("desde", desde).setParameter("hasta", hasta).getSingleResult();
        // SUM devuelve null cuando no hay filas; se informa cero.
        return total == null ? BigDecimal.ZERO : total;
    }

    /** Pagos registrados del consultorio, filtrados por paciente y por fecha de liquidación, más recientes primero. */
    public List<PagoRegistrado> registrados(Consultorio consultorio, String paciente, Date desde, Date hasta, int maximo) {
        Date inicio = desde == null ? null : Fechas.inicioDelDia(desde);
        Date fin = hasta == null ? null : Fechas.inicioDelDia(hasta);
        if (inicio != null && fin != null && inicio.after(fin)) {
            throw new ReglaNegocioException("La fecha inicial debe ser anterior o igual a la final.");
        }
        String nombre = paciente == null ? "" : paciente.trim().toLowerCase(Locale.ROOT);
        // LEFT JOIN: los cobros de pacientes eliminados siguen contando y se listan sin nombre.
        String jpql = "SELECT p.id, pa.nombre, co.fecha, p.fechaConsulta, p.fecha, p.monto, p.metodo FROM Pago p "
                + "LEFT JOIN p.paciente pa LEFT JOIN p.consulta co WHERE p.consultorio = :consultorio";
        // La consulta se arma solo con los filtros que el usuario llenó; los valores van como parámetros (evita inyección SQL).
        if (!nombre.isEmpty()) jpql += " AND LOCATE(:nombre, LOWER(pa.nombre)) > 0";
        if (inicio != null) jpql += " AND p.fecha >= :desde";
        if (fin != null) jpql += " AND p.fecha < :hasta";
        TypedQuery<Object[]> consulta = em.createQuery(jpql + " ORDER BY p.fecha DESC, p.id DESC",
                Object[].class).setParameter("consultorio", consultorio).setMaxResults(maximo);
        if (!nombre.isEmpty()) consulta.setParameter("nombre", nombre);
        if (inicio != null) consulta.setParameter("desde", inicio);
        // Se suma un día para que la fecha final sea inclusiva (hasta el final de ese día).
        if (fin != null) consulta.setParameter("hasta", Fechas.sumarDias(fin, 1));
        List<PagoRegistrado> pagos = new ArrayList<>();
        // Cada fila se convierte en un PagoRegistrado (objeto de solo lectura para recepción, sin datos clínicos).
        for (Object[] fila : consulta.getResultList()) {
            String nombrePaciente = fila[1] == null ? PACIENTE_ELIMINADO : (String) fila[1];
            Date fechaConsulta = fila[2] != null ? (Date) fila[2] : (Date) fila[3];
            pagos.add(new PagoRegistrado((Long) fila[0], nombrePaciente, fechaConsulta, (Date) fila[4],
                    (BigDecimal) fila[5], (MetodoPago) fila[6]));
        }
        return pagos;
    }

    /** Texto que sustituye al nombre en los cobros de un paciente eliminado. */
    public static final String PACIENTE_ELIMINADO = "Paciente eliminado";

    /**
     * Antes de eliminar el expediente, desvincula sus cobros: se conservan con su monto, método y fechas para que
     * los ingresos de meses anteriores no cambien, sin guardar datos personales del paciente.
     */
    public void desvincularDelPaciente(Paciente paciente) {
        List<Pago> pagos = em.createQuery("SELECT p FROM Pago p WHERE p.paciente = :paciente", Pago.class)
                .setParameter("paciente", paciente).getResultList();
        for (Pago pago : pagos) {
            if (pago.getFechaConsulta() == null && pago.getConsulta() != null) {
                pago.setFechaConsulta(pago.getConsulta().getFecha());
            }
            pago.setPaciente(null);
            pago.setConsulta(null);
        }
        // Se escribe antes de borrar las consultas para que ninguna llave foránea apunte a ellas.
        em.flush();
    }

    /**
     * Convierte en pendientes los cobros que quedaron con el estado «Parcial», que ya no existe.
     * @return número de consultas actualizadas
     */
    // Consulta nativa (SQL directo) porque el valor PARCIAL ya no existe en el enum y JPA no podría leerlo.
    public int retirarEstadoParcial() {
        return em.createNativeQuery("UPDATE consultas SET estado_pago = 'PENDIENTE' WHERE estado_pago = 'PARCIAL'")
                .executeUpdate();
    }

    /**
     * Registra un pago por cada consulta cobrada que todavía no lo tenga (datos anteriores a la tabla de pagos).
     * @return número de pagos creados
     */
    public int completarHistoricos() {
        List<Consulta> sinPago = em.createQuery("SELECT c FROM Consulta c WHERE c.estadoPago = :pagado "
                + "AND c.montoConsulta > 0 AND NOT EXISTS (SELECT p FROM Pago p WHERE p.consulta = c)", Consulta.class)
                .setParameter("pagado", EstadoPago.PAGADO).getResultList();
        // Reutiliza la misma regla de sincronización para crear cada pago faltante.
        for (Consulta consulta : sinPago) {
            sincronizar(consulta);
        }
        return sinPago.size();
    }
}
