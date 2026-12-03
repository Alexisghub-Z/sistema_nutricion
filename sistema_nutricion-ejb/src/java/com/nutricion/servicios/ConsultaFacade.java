package com.nutricion.servicios;

import com.nutricion.entidades.Cita;
import com.nutricion.entidades.Consulta;
import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.EstadoCita;
import com.nutricion.entidades.EstadoPago;
import com.nutricion.entidades.MetodoPago;
import com.nutricion.entidades.Paciente;
import com.nutricion.util.ReglaNegocioException;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;
import javax.persistence.TypedQuery;

@Stateless
/**
 * Fachada EJB de las consultas (mediciones antropométricas y cobro de cada visita). Valida rangos clínicos, que la consulta pertenezca al
 * consultorio, el cierre en solo lectura y la sincronización con Pagos. @Stateless: cada método público corre en una transacción del contenedor.
 */
public class ConsultaFacade extends AbstractFacade<Consulta> {

    @PersistenceContext(unitName = "NutricionPU")
    private EntityManager em;

    @EJB
    private PagoFacade pagoFacade;

    // Indica a la fachada genérica (AbstractFacade) que esta fachada maneja la entidad Consulta.
    public ConsultaFacade() {
        super(Consulta.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    /** Historial de un paciente, más reciente primero. */
    public List<Consulta> historial(Paciente p) {
        return em.createNamedQuery("Consulta.porPaciente", Consulta.class).setParameter("paciente", p).getResultList();
    }

    /** Historial en orden cronológico (para la gráfica de evolución). */
    public List<Consulta> evolucion(Paciente p) {
        return em.createNamedQuery("Consulta.porPacienteAsc", Consulta.class).setParameter("paciente", p).getResultList();
    }

    /**
     * Mediciones que puede ver el paciente en su portal: solo de consultas cerradas o de citas completadas y con peso registrado.
     * Los borradores abiertos no se muestran.
     */
    public List<Consulta> medicionesParaPortal(Paciente paciente) {
        return em.createQuery("SELECT c FROM Consulta c LEFT JOIN c.cita cita "
                + "WHERE c.paciente = :paciente AND (c.cerrada = true OR cita.estado = :completada) "
                + "AND c.peso IS NOT NULL ORDER BY c.fecha, c.id", Consulta.class)
                .setParameter("paciente", paciente).setParameter("completada", EstadoCita.COMPLETADA)
                .getResultList();
    }

    /**
     * Una consulta por id solo si pertenece al paciente indicado; si no, null (evita ver consultas ajenas cambiando el id).
     */
    public Consulta detalle(Long id, Paciente paciente) {
        return em.createQuery("SELECT c FROM Consulta c WHERE c.id = :id AND c.paciente = :paciente", Consulta.class)
                .setParameter("id", id).setParameter("paciente", paciente)
                .getResultStream().findFirst().orElse(null);
    }

    /** Citas de la fecha de la consulta que todavía se pueden asociar desde el expediente. */
    public List<Cita> citasParaConsulta(Paciente paciente, Date fecha) {
        Date desde = Fechas.inicioDelDia(fecha);
        return em.createQuery("SELECT cita FROM Cita cita LEFT JOIN cita.consulta vinculada "
                + "WHERE cita.paciente = :paciente AND cita.fechaHora >= :desde AND cita.fechaHora < :hasta "
                + "AND cita.estado IN (:pendiente, :confirmada) AND vinculada.id IS NULL ORDER BY cita.fechaHora", Cita.class)
                .setParameter("paciente", paciente)
                .setParameter("desde", desde)
                .setParameter("hasta", Fechas.sumarDias(desde, 1))
                .setParameter("pendiente", EstadoCita.PENDIENTE)
                .setParameter("confirmada", EstadoCita.CONFIRMADA)
                .getResultList();
    }

    /** Historial en orden cronológico filtrado por rango de fechas (HU-09). */
    public List<Consulta> evolucion(Paciente p, Date desde, Date hasta) {
        StringBuilder jpql = new StringBuilder("SELECT c FROM Consulta c WHERE c.paciente = :paciente");
        if (desde != null) {
            jpql.append(" AND c.fecha >= :desde");
        }
        // Rango [desde, hasta + 1 día): así se incluye completo el día final elegido.
        if (hasta != null) {
            jpql.append(" AND c.fecha < :hasta");
        }
        jpql.append(" ORDER BY c.fecha, c.id");
        javax.persistence.TypedQuery<Consulta> q = em.createQuery(jpql.toString(), Consulta.class)
                .setParameter("paciente", p);
        if (desde != null) {
            q.setParameter("desde", Fechas.inicioDelDia(desde));
        }
        if (hasta != null) {
            q.setParameter("hasta", Fechas.sumarDias(Fechas.inicioDelDia(hasta), 1));
        }
        return q.getResultList();
    }

    /**
     * Las últimas consultas del consultorio (para el panel).
     */
    public List<Consulta> recientes(int max, Consultorio c) {
        return em.createQuery("SELECT c FROM Consulta c WHERE c.paciente.consultorio = :consultorio ORDER BY c.fecha DESC",
                Consulta.class)
                .setParameter("consultorio", c)
                .setMaxResults(max)
                .getResultList();
    }

    private static boolean vacio(String texto) {
        return texto == null || texto.trim().isEmpty();
    }

    /** Registra o edita la consulta, con opción de cerrarla en solo lectura. */
    public Consulta guardar(Consulta c, boolean cerrar, Consultorio consultorio) {
        return guardar(c, cerrar, consultorio, null);
    }

    /** El expediente puede seleccionar una cita aún sin vincularla a un borrador. */
    public Consulta guardar(Consulta c, boolean cerrar, Consultorio consultorio, Long citaId) {
        // validar() revisa pertenencia, estado y rangos; devuelve la versión guardada (bloqueada) si se está editando.
        Consulta existente = validar(c, consultorio);
        // Cita que ya tenía la consulta guardada y cita que pide el formulario: no pueden ser distintas.
        Long idGuardado = existente != null && existente.getCita() != null ? existente.getCita().getId() : null;
        Long idSolicitado = c.getCita() != null ? c.getCita().getId() : citaId;
        if (idGuardado != null && idSolicitado != null && !idGuardado.equals(idSolicitado)) {
            throw new ReglaNegocioException("La consulta ya está vinculada a otra cita.");
        }
        Cita cita = validarCita(idGuardado != null ? idGuardado : idSolicitado, c);
        if (existente != null && tienePago(existente) && c.getFechaPago() == null) {
            // El cobro se liquidó en Pagos mientras el expediente seguía abierto: se conserva ese registro.
            c.setEstadoPago(EstadoPago.PAGADO);
            c.setMetodoPago(existente.getMetodoPago());
            c.setMontoConsulta(existente.getMontoConsulta());
            c.setFechaPago(existente.getFechaPago());
        }
        // Regla de negocio: no se puede cerrar una consulta sin su cobro registrado como pagado.
        if (cerrar && !tienePago(c)) {
            throw new ReglaNegocioException("Para cerrar la consulta registra su cobro: captura el monto y marca "
                    + "el estado de pago como Pagado.");
        }
        // Apartados mínimos para cerrar (propuesta del nutriólogo): motivo, diagnóstico, intervención y monitoreo.
        // Actividad física y signos pueden escribirse «sin datos».
        if (cerrar && (vacio(c.getMotivo()) || vacio(c.getDiagnostico()) || vacio(c.getIntervencion())
                || vacio(c.getMonitoreo()))) {
            throw new ReglaNegocioException("Para cerrar la consulta captura al menos el motivo, el diagnóstico, la "
                    + "intervención y el monitoreo. Si un apartado no aplica, escribe «sin datos».");
        }
        c.setCita(cita);
        // La fecha de pago se fija una sola vez (se conserva la original si ya estaba pagada).
        if (tienePago(c)) {
            c.setFechaPago(existente != null && tienePago(existente) ? existente.getFechaPago() : new Date());
        } else {
            c.setFechaPago(null);
        }
        // Cerrar la consulta la deja en solo lectura y registra la fecha de cierre.
        if (cerrar) {
            c.setCerrada(true);
            if (c.getFechaCierre() == null) {
                c.setFechaCierre(new Date());
            }
        }
        Consulta guardada;
        if (c.getId() == null) {
            em.persist(c);
            guardada = c;
        } else {
            guardada = em.merge(c);
        }
        // El identificador de la consulta nueva se asigna al escribirla.
        em.flush();
        // Mantiene el registro de Pagos alineado con el estado de pago de la consulta.
        pagoFacade.sincronizar(guardada);
        if (cita != null) {
            cita.setConsulta(guardada);
            if (cerrar) {
                // Solo la consulta concluida da por atendida la cita; un borrador la deja en su estado.
                cita.setEstado(EstadoCita.COMPLETADA);
                cita.setExpiraApartado(null);
            }
        }
        return guardada;
    }

    /**
     * Número de consultas del mes en curso del consultorio (rango [inicio del mes, inicio del mes siguiente)).
     */
    public long consultasDelMes(Consultorio c) {
        Date hoy = new Date();
        return em.createQuery(
                "SELECT COUNT(c) FROM Consulta c WHERE c.paciente.consultorio = :consultorio AND c.fecha >= :desde AND c.fecha < :hasta",
                Long.class)
                .setParameter("consultorio", c)
                .setParameter("desde", Fechas.inicioDelMes(hoy))
                .setParameter("hasta", Fechas.inicioMesSiguiente(hoy))
                .getSingleResult();
    }

    /** Ingresos calculados a partir de los pagos registrados (HU-38). */
    public BigDecimal ingresosEntre(Consultorio c, Date desde, Date hasta) {
        return pagoFacade.ingresosEntre(c, desde, hasta);
    }

    /**
     * Pacientes distintos con al menos una consulta concluida (cerrada o de cita completada) en los últimos {@code dias} días.
     */
    public long contarPacientesActivos(Consultorio consultorio, Date ahora, int dias) {
        return em.createQuery("SELECT COUNT(DISTINCT c.paciente.id) FROM Consulta c LEFT JOIN c.cita cita "
                + "WHERE c.paciente.consultorio = :consultorio AND (c.cerrada = true OR cita.estado = :completada) "
                + "AND c.fecha >= :desde AND c.fecha <= :ahora", Long.class)
                .setParameter("consultorio", consultorio)
                .setParameter("completada", EstadoCita.COMPLETADA)
                .setParameter("desde", Fechas.sumarDias(Fechas.inicioDelDia(ahora), 1 - dias))
                .setParameter("ahora", ahora)
                .getSingleResult();
    }

    /**
     * Consultas con cobro pendiente (monto mayor a 0 y no pagado), con filtros opcionales por nombre del paciente y rango de fechas.
     * La JPQL se arma con parámetros (nunca concatenando el texto del usuario), lo que evita inyección SQL.
     */
    public List<PagoPendiente> pagosPendientes(Consultorio consultorio, String paciente, Date desde, Date hasta) {
        Date inicio = desde == null ? null : Fechas.inicioDelDia(desde);
        Date fin = hasta == null ? null : Fechas.inicioDelDia(hasta);
        String nombre = paciente == null ? "" : paciente.trim().toLowerCase(Locale.ROOT);
        if (inicio != null && fin != null && inicio.after(fin)) {
            throw new ReglaNegocioException("La fecha inicial debe ser anterior o igual a la final.");
        }
        String jpql = "SELECT NEW com.nutricion.servicios.PagoPendiente(c.id, c.paciente.nombre, c.fecha, "
                + "c.montoConsulta, c.estadoPago) FROM Consulta c WHERE c.paciente.consultorio = :consultorio "
                + "AND c.estadoPago <> :pagado AND c.montoConsulta > 0";
        if (!nombre.isEmpty()) jpql += " AND LOCATE(:nombre, LOWER(c.paciente.nombre)) > 0";
        if (inicio != null) jpql += " AND c.fecha >= :desde";
        if (fin != null) jpql += " AND c.fecha < :hasta";
        TypedQuery<PagoPendiente> consulta = em.createQuery(jpql + " ORDER BY c.fecha, c.id", PagoPendiente.class)
                .setParameter("consultorio", consultorio).setParameter("pagado", EstadoPago.PAGADO);
        if (!nombre.isEmpty()) consulta.setParameter("nombre", nombre);
        if (inicio != null) consulta.setParameter("desde", inicio);
        if (fin != null) consulta.setParameter("hasta", Fechas.sumarDias(fin, 1));
        return consulta.getResultList();
    }

    /**
     * Marca como pagada una consulta del consultorio con el método indicado. Usa bloqueo pesimista para que dos usuarios no la liquiden a la vez.
     * @return true si se liquidó ahora; false si ya estaba pagada (operación idempotente).
     */
    public boolean liquidarPago(Long id, Consultorio consultorio, MetodoPago metodo) {
        if (id == null || consultorio == null || metodo == null) {
            throw new ReglaNegocioException("Selecciona un pago y su método de cobro.");
        }
        Consulta consulta = em.createQuery("SELECT c FROM Consulta c WHERE c.id = :id "
                + "AND c.paciente.consultorio = :consultorio AND c.montoConsulta > 0",
                Consulta.class).setParameter("id", id).setParameter("consultorio", consultorio)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultStream().findFirst().orElse(null);
        if (consulta == null) {
            throw new ReglaNegocioException("El pago no está disponible en este consultorio.");
        }
        // Vuelve a leer la consulta con bloqueo, para decidir con su estado más reciente.
        em.refresh(consulta, LockModeType.PESSIMISTIC_WRITE);
        if (consulta.getEstadoPago() == EstadoPago.PAGADO) return false;
        consulta.setEstadoPago(EstadoPago.PAGADO);
        consulta.setMetodoPago(metodo);
        consulta.setFechaPago(new Date());
        pagoFacade.sincronizar(consulta);
        return true;
    }

    /**
     * Hay pago válido si el estado es PAGADO y el monto es mayor que cero.
     */
    private boolean tienePago(Consulta consulta) {
        return consulta.getEstadoPago() == EstadoPago.PAGADO && consulta.getMontoConsulta() != null
                && consulta.getMontoConsulta().signum() > 0;
    }

    /**
     * Valida paciente del consultorio, consulta editable, fecha, rangos de medición y monto.
     * @return la consulta guardada previamente (bloqueada para escritura) o null si es nueva.
     */
    private Consulta validar(Consulta c, Consultorio consultorio) {
        Paciente paciente = c == null || c.getPaciente() == null || c.getPaciente().getId() == null
                ? null : em.find(Paciente.class, c.getPaciente().getId());
        if (paciente == null || consultorio == null || !consultorio.equals(paciente.getConsultorio())) {
            throw new ReglaNegocioException("La consulta debe pertenecer a un paciente de este consultorio.");
        }
        Consulta existente = null;
        if (c.getId() != null) {
            existente = em.find(Consulta.class, c.getId(), LockModeType.PESSIMISTIC_WRITE);
            if (existente == null || !paciente.equals(existente.getPaciente())) {
                throw new ReglaNegocioException("La consulta no pertenece a este paciente.");
            }
            if (existente.isCerrada()) {
                throw new ReglaNegocioException("La consulta ya está cerrada y es de solo lectura.");
            }
        }
        if (c.getFecha() != null && c.getFecha().after(new Date())) {
            throw new ReglaNegocioException("La fecha de la consulta no puede ser futura.");
        }
        // Rangos plausibles para detectar errores de captura (por ejemplo talla en cm en lugar de metros).
        // Límites para adultos (revisados con el nutriólogo). Los niños necesitan otros estándares de crecimiento.
        if (fueraDeRango(c.getPeso(), 20, 300)) {
            throw new ReglaNegocioException("El peso debe estar entre 20 y 300 kg.");
        }
        if (fueraDeRango(c.getTalla(), 1.0, 2.3)) {
            throw new ReglaNegocioException("La talla debe estar entre 1.00 y 2.30 metros (ej. 1.65).");
        }
        if (fueraDeRango(c.getGrasaCorporal(), 3, 60)) {
            throw new ReglaNegocioException("El porcentaje de grasa debe estar entre 3% y 60%.");
        }
        if (fueraDeRango(c.getMasaMuscular(), 1, 300)) {
            throw new ReglaNegocioException("La masa muscular debe estar entre 1 y 300 kg.");
        }
        if (c.getMasaMuscular() != null && c.getPeso() != null && c.getMasaMuscular() >= c.getPeso()) {
            throw new ReglaNegocioException("La masa muscular debe ser menor que el peso.");
        }
        if (fueraDeRango(c.getGrasaVisceral(), 1, 59)) {
            throw new ReglaNegocioException("La grasa visceral debe estar entre nivel 1 y 59.");
        }
        if (fueraDeRango(c.getPorcentajeAgua(), 40, 75)) {
            throw new ReglaNegocioException("El porcentaje de agua debe estar entre 40% y 75%.");
        }
        if (fueraDeRango(c.getCintura(), 40, 200)) {
            throw new ReglaNegocioException("La cintura debe estar entre 40 y 200 cm.");
        }
        if (fueraDeRango(c.getCadera(), 40, 200)) {
            throw new ReglaNegocioException("La cadera debe estar entre 30 y 250 cm.");
        }
        if (c.getMontoConsulta() != null && c.getMontoConsulta().signum() < 0) {
            throw new ReglaNegocioException("El monto no puede ser negativo.");
        }
        if (c.getMontoConsulta() != null && (c.getMontoConsulta().compareTo(new BigDecimal("99999999.99")) > 0
                || c.getMontoConsulta().stripTrailingZeros().scale() > 2)) {
            throw new ReglaNegocioException("Escribe un monto de hasta 99,999,999.99 con dos decimales como máximo.");
        }
        if (c.getEstadoPago() == null) {
            throw new ReglaNegocioException("Selecciona el estado de pago.");
        }
        return existente;
    }

    /**
     * Verifica que la cita sea del paciente, esté activa, no sea de un día futuro y no tenga ya otra consulta.
     * La bloquea para escritura mientras se registra la consulta.
     */
    private Cita validarCita(Long id, Consulta consulta) {
        if (id == null) {
            return null;
        }
        Cita cita = em.find(Cita.class, id, LockModeType.PESSIMISTIC_WRITE);
        if (cita != null) {
            em.refresh(cita, LockModeType.PESSIMISTIC_WRITE);
        }
        if (cita == null || !consulta.getPaciente().getId().equals(cita.getPaciente().getId())) {
            throw new ReglaNegocioException("La cita no pertenece a este paciente.");
        }
        if (!citaAtendible(cita.getEstado())) {
            throw new ReglaNegocioException("La cita está " + cita.getEstado().getEtiqueta().toLowerCase(Locale.ROOT)
                    + " y no se puede registrar una consulta sobre ella.");
        }
        if (cita.getFechaHora().compareTo(Fechas.sumarDias(Fechas.inicioDelDia(new Date()), 1)) >= 0) {
            throw new ReglaNegocioException("La cita corresponde a un día futuro. Registra la consulta cuando se atienda.");
        }
        Long idConsulta = em.createQuery("SELECT c.id FROM Consulta c WHERE c.cita = :cita", Long.class)
                .setParameter("cita", cita).getResultStream().findFirst().orElse(null);
        if (idConsulta != null && !idConsulta.equals(consulta.getId())) {
            throw new ReglaNegocioException("La cita ya tiene otra consulta registrada.");
        }
        return cita;
    }

    /** Una consulta solo se registra sobre una cita activa o ya atendida, nunca sobre una cancelada o una ausencia. */
    static boolean citaAtendible(EstadoCita estado) {
        return estado == EstadoCita.PENDIENTE || estado == EstadoCita.CONFIRMADA || estado == EstadoCita.APARTADA
                || estado == EstadoCita.COMPLETADA;
    }

    // Un valor vacío se permite (campo opcional); si viene, debe ser finito y estar dentro del rango.
    private boolean fueraDeRango(Double valor, double minimo, double maximo) {
        return valor != null && (!Double.isFinite(valor) || valor < minimo || valor > maximo);
    }
}
