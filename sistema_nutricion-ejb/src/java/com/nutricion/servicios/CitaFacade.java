package com.nutricion.servicios;

import com.nutricion.entidades.Cita;
import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.EstadoCita;
import com.nutricion.entidades.OrigenCita;
import com.nutricion.entidades.Paciente;
import com.nutricion.util.ContactoReservaException;
import com.nutricion.util.ReglaNegocioException;
import com.nutricion.util.Seguridad;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;

/**
 * Fachada de citas: concentra las reglas de negocio de la agenda (horario laboral, empalmes, citas apartadas
 * con plazo, reservas desde el portal público y cancelación por código).
 * <p>
 * Es un EJB {@code @Stateless}: el contenedor abre una transacción por cada método de negocio público
 * (REQUIRED por defecto) y la confirma o revierte al terminar; si se lanza una {@link ReglaNegocioException}
 * (excepción de aplicación) la capa web muestra el mensaje al usuario.
 * Para evitar que dos personas reserven el mismo horario a la vez, las operaciones que modifican la agenda
 * bloquean primero la fila del consultorio (bloqueo pesimista, ver {@code bloquearConsultorio}).
 */
@Stateless
public class CitaFacade extends AbstractFacade<Cita> {

    // El contenedor inyecta el EntityManager de la unidad de persistencia NutricionPU (persistence.xml).
    @PersistenceContext(unitName = "NutricionPU")
    private EntityManager em;

    @EJB
    // Se reutiliza la fachada de pacientes para validar que el paciente pertenezca al consultorio y para crear pacientes nuevos.
    private PacienteFacade pacienteFacade;

    @EJB
    // Servicio que sabe los horarios laborales, los bloqueos de Google Calendar y los huecos libres.
    private DisponibilidadService disponibilidadService;

    // Indica a la fachada genérica (AbstractFacade) que esta fachada maneja la entidad Cita.
    public CitaFacade() {
        super(Cita.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    /** Citas de un día completo (de las 00:00 a las 00:00 del día siguiente) de un consultorio. */
    public List<Cita> delDia(Date dia, Consultorio c) {
        // Normaliza al inicio del día y consulta hasta el inicio del día siguiente.
        Date desde = Fechas.inicioDelDia(dia);
        return entreFechas(desde, Fechas.sumarDias(desde, 1), c);
    }

    /**
     * Citas cuyo inicio cae en [desde, hasta). Se filtra por el consultorio del paciente para que un consultorio
     * nunca vea las citas de otro (aislamiento entre consultorios).
     */
    public List<Cita> entreFechas(Date desde, Date hasta, Consultorio c) {
        return em.createQuery(
                "SELECT c FROM Cita c WHERE c.paciente.consultorio = :consultorio AND c.fechaHora >= :desde AND c.fechaHora < :hasta ORDER BY c.fechaHora",
                Cita.class)
                .setParameter("consultorio", c)
                .setParameter("desde", desde)
                .setParameter("hasta", hasta)
                .getResultList();
    }

    /** Las próximas {@code max} citas activas (pendiente, confirmada o apartada) a partir de este momento. */
    public List<Cita> proximas(int max, Consultorio c) {
        return em.createQuery(
                "SELECT c FROM Cita c WHERE c.paciente.consultorio = :consultorio AND c.fechaHora >= :desde "
                + "AND c.estado IN (com.nutricion.entidades.EstadoCita.PENDIENTE, com.nutricion.entidades.EstadoCita.CONFIRMADA, com.nutricion.entidades.EstadoCita.APARTADA) "
                + "ORDER BY c.fechaHora", Cita.class)
                .setParameter("consultorio", c)
                .setParameter("desde", new Date())
                .setMaxResults(max)
                .getResultList();
    }

    /** Próxima cita futura del paciente (pendiente o confirmada) o {@code null} si no tiene; se usa en el portal del paciente. */
    public Cita siguienteDePaciente(Paciente paciente) {
        return em.createQuery("SELECT c FROM Cita c WHERE c.paciente = :paciente AND c.fechaHora > :ahora "
                + "AND c.estado IN :estados ORDER BY c.fechaHora", Cita.class)
                .setParameter("paciente", paciente).setParameter("ahora", new Date())
                .setParameter("estados", java.util.Arrays.asList(EstadoCita.PENDIENTE, EstadoCita.CONFIRMADA))
                .setMaxResults(1).getResultStream().findFirst().orElse(null);
    }

    /**
     * Busca una cita por id pero SOLO si pertenece al consultorio indicado; devuelve {@code null} en caso contrario.
     * Es la barrera de seguridad que impide manipular citas de otro consultorio cambiando el id.
     */
    public Cita delConsultorio(Long id, Consultorio consultorio) {
        if (id == null || consultorio == null) {
            return null;
        }
        return em.createQuery("SELECT c FROM Cita c WHERE c.id = :id AND c.paciente.consultorio = :consultorio", Cita.class)
                .setParameter("id", id).setParameter("consultorio", consultorio)
                .getResultStream().findFirst().orElse(null);
    }

    /** Busca una cita por su código público (se normaliza a mayúsculas y sin espacios). Devuelve {@code null} si no existe. */
    public Cita porCodigo(String codigo) {
        if (codigo == null) {
            return null;
        }
        List<Cita> r = em.createNamedQuery("Cita.porCodigo", Cita.class)
                .setParameter("codigo", codigo.trim().toUpperCase(Locale.ROOT)).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /**
     * Reporte de asistencia por paciente en un rango: cuenta las citas completadas (asistió) y las de "no asistió"
     * y las agrupa por paciente. Las demás (canceladas, pendientes) no cuentan para este porcentaje.
     */
    public List<ResumenAsistencia> asistenciaEntre(Consultorio consultorio, Date desde, Date hasta) {
        return em.createQuery("SELECT NEW com.nutricion.servicios.ResumenAsistencia(p.nombre, COUNT(c), "
                + "SUM(CASE WHEN c.estado = :asistio THEN 1 ELSE 0 END)) FROM Cita c JOIN c.paciente p "
                + "WHERE p.consultorio = :consultorio AND c.fechaHora >= :desde AND c.fechaHora <= :hasta "
                + "AND c.estado IN (:asistio, :ausente) GROUP BY p.id, p.nombre ORDER BY p.nombre, p.id",
                ResumenAsistencia.class).setParameter("consultorio", consultorio).setParameter("desde", desde)
                .setParameter("hasta", hasta).setParameter("asistio", EstadoCita.COMPLETADA)
                .setParameter("ausente", EstadoCita.NO_ASISTIO).getResultList();
    }

    /** Agenda (o reprograma) una cita validando horario y empalmes. */
    public Cita guardar(Cita c, Consultorio consultorio) {
        bloquearConsultorio(consultorio);
        validarDatosCita(c);
        if (c.getPaciente() == null || pacienteFacade.delConsultorio(c.getPaciente().getId(), consultorio) == null) {
            throw new ReglaNegocioException("Selecciona un paciente de este consultorio.");
        }
        // Se recuerda el estado y el plazo anteriores para conservar el plazo de una cita que ya estaba apartada.
        EstadoCita estadoAnterior = null;
        Date expiraAnterior = null;
        if (c.getId() != null) {
            Cita anterior = delConsultorio(c.getId(), consultorio);
            if (anterior == null || anterior.getConsulta() != null) {
                throw new ReglaNegocioException("No se puede modificar esta cita.");
            }
            estadoAnterior = anterior.getEstado();
            expiraAnterior = anterior.getExpiraApartado();
        }
        // La cita debe caer dentro del horario laboral configurado y no empalmarse con otra cita ni con Google Calendar.
        disponibilidadService.validarDentroDeHorario(c.getFechaHora(), c.getDuracionMinutos(), consultorio);
        validarEmpalmes(c, c.getEstado(), consultorio);
        // Calcula (o limpia) el plazo de vencimiento según el estado: solo las citas APARTADAS tienen plazo.
        c.setExpiraApartado(expiracionApartado(estadoAnterior, expiraAnterior, c.getEstado(), new Date(),
                minutosApartado(consultorio)));
        // Sin id es una cita nueva (INSERT con código); con id se reprograma (merge = UPDATE).
        if (c.getId() == null) {
            return crearCita(c);
        }
        return em.merge(c);
    }

    /** Asigna un código público único y guarda la cita nueva. */
    private Cita crearCita(Cita cita) {
        cita.setCodigo(codigoUnico());
        em.persist(cita);
        return cita;
    }

    /**
     * Reserva hecha por un visitante desde el portal público, sin sesión. La cita nace PENDIENTE con origen PORTAL.
     * Si el paciente no existe (por correo y teléfono) se crea; si ya existe se reutiliza.
     * Reglas: consultorio activo, horario realmente libre y una sola cita próxima activa por paciente.
     */
    public Cita agendarPublica(Paciente datos, Cita cita, Consultorio consultorio) {
        Consultorio actual = bloquearConsultorio(consultorio);
        if (!actual.isActivo()) {
            throw new ReglaNegocioException("Selecciona un consultorio disponible.");
        }
        // El visitante no elige estado ni duración: el sistema los fija (pendiente de confirmar; duración de la configuración).
        cita.setEstado(EstadoCita.PENDIENTE);
        cita.setOrigen(OrigenCita.PORTAL);
        cita.setDuracionMinutos(disponibilidadService.obtenerConfiguracion(actual).getDuracionConsultaMin());
        validarDatosCita(cita);
        // Se vuelve a verificar el horario dentro del bloqueo: otra persona pudo tomarlo después de que se mostró la lista.
        if (!disponibilidadService.slotsDisponibles(cita.getFechaHora(), actual).contains(cita.getFechaHora())) {
            throw new ReglaNegocioException("Ese horario ya no está disponible. Elige otra hora.");
        }

        // Busca si ya existe un paciente con ese correo y/o ese teléfono en el consultorio.
        Paciente p = pacienteFacade.porEmail(datos.getEmail(), actual);
        Paciente porTelefono = pacienteFacade.porTelefono(datos.getTelefono(), actual);
        // Los dos rechazos por contacto usan el mismo mensaje para no revelar si el correo o el teléfono
        // pertenecen a un paciente; la capa web además limita los intentos rechazados.
        if ((p != null || porTelefono != null) && (p == null || !p.equals(porTelefono))) {
            throw new ContactoReservaException();
        }
        if (p == null) {
            p = pacienteFacade.guardar(datos, actual);
        } else if (tieneCitaProximaActiva(p)) {
            // La reserva pública admite una cita próxima por paciente; el consultorio puede agendar más desde la agenda.
            throw new ContactoReservaException();
        }
        cita.setPaciente(p);
        return crearCita(cita);
    }

    /** Indica si el paciente tiene una cita futura que todavía ocupa horario. */
    private boolean tieneCitaProximaActiva(Paciente paciente) {
        return em.createQuery("SELECT COUNT(c) FROM Cita c WHERE c.paciente = :paciente AND c.fechaHora > :ahora "
                + "AND c.estado IN (com.nutricion.entidades.EstadoCita.PENDIENTE, "
                + "com.nutricion.entidades.EstadoCita.CONFIRMADA, com.nutricion.entidades.EstadoCita.APARTADA)",
                Long.class).setParameter("paciente", paciente).setParameter("ahora", new Date())
                .getSingleResult() > 0;
    }

    /**
     * Marca que ya se envió un recordatorio por WhatsApp (HU-33) para que no se repita. Lo usa el temporizador,
     * que ya validó el consultorio de la cita; por eso no pide el consultorio.
     */
    public void marcarAvisoWhatsapp(Long id, boolean veinticuatroHoras, Date cuando) {
        Cita c = em.find(Cita.class, id);
        if (c != null) {
            if (veinticuatroHoras) {
                c.setAvisoWa24(cuando);
            } else {
                c.setAvisoWa1(cuando);
            }
        }
    }

    /** Cambia el estado de una cita del consultorio (confirmar, cancelar, completar...) revalidando empalmes si vuelve a ocupar horario. */
    public void cambiarEstado(Long id, EstadoCita estado, Consultorio consultorio) {
        bloquearConsultorio(consultorio);
        Cita c = delConsultorio(id, consultorio);
        // Una cita que ya generó una consulta clínica queda cerrada y no se puede alterar.
        if (c == null || estado == null || c.getConsulta() != null) {
            throw new ReglaNegocioException("No se puede cambiar el estado de esta cita.");
        }
        validarEmpalmes(c, estado, consultorio);
        c.setExpiraApartado(expiracionApartado(c.getEstado(), c.getExpiraApartado(), estado, new Date(),
                minutosApartado(consultorio)));
        c.setEstado(estado);
    }

    /**
     * Cancela las citas apartadas del consultorio cuyo plazo venció, para liberar su horario (HU-31 y HU-32).
     * Lo ejecuta {@link ProgramadorRecordatorios} cada minuto.
     * @return número de citas liberadas
     */
    public int liberarApartadosVencidos(Consultorio consultorio) {
        Date ahora = new Date();
        int minutos = minutosApartado(consultorio);
        List<Cita> apartadas = apartadasDe(consultorio);
        // Revisión previa sin bloqueo: si no hay nada vencido, no se bloquea la agenda del consultorio.
        if (apartadas.stream().noneMatch(c -> apartadoVencido(c, ahora, minutos))) {
            return 0;
        }
        bloquearConsultorio(consultorio);
        int liberadas = 0;
        for (Cita c : apartadasDe(consultorio)) {
            if (apartadoVencido(c, ahora, minutos)) {
                c.setEstado(EstadoCita.CANCELADA);
                c.setExpiraApartado(null);
                liberadas++;
            }
        }
        return liberadas;
    }

    /** Citas en estado APARTADA del consultorio, leídas siempre desde la base de datos. */
    private List<Cita> apartadasDe(Consultorio consultorio) {
        return em.createQuery("SELECT c FROM Cita c WHERE c.paciente.consultorio = :consultorio "
                + "AND c.estado = com.nutricion.entidades.EstadoCita.APARTADA", Cita.class)
                // Lee el plazo de la base y no de la caché compartida, por si otra instancia o un ajuste
                // directo lo cambió.
                .setHint("eclipselink.refresh", "true")
                .setParameter("consultorio", consultorio).getResultList();
    }

    /** Minutos de plazo de una cita apartada según la configuración del consultorio (15 si no es válido). */
    private int minutosApartado(Consultorio consultorio) {
        int minutos = disponibilidadService.obtenerConfiguracion(consultorio).getMinutosExpiracionApartado();
        return minutos < 1 ? 15 : minutos;
    }

    /**
     * Plazo de una cita apartada: empieza al apartarla y se conserva mientras siga apartada.
     * Cualquier otro estado no tiene plazo.
     */
    static Date expiracionApartado(EstadoCita anterior, Date expiraAnterior, EstadoCita nuevo, Date ahora, int minutos) {
        if (nuevo != EstadoCita.APARTADA) {
            return null;
        }
        if (anterior == EstadoCita.APARTADA && expiraAnterior != null) {
            return expiraAnterior;
        }
        return Fechas.sumarMinutos(ahora, minutos);
    }

    /** Una cita apartada vence en su plazo; las apartadas antes de existir el plazo vencen desde su registro. */
    static boolean apartadoVencido(Cita c, Date ahora, int minutos) {
        if (c.getEstado() != EstadoCita.APARTADA || c.getConsulta() != null) {
            return false;
        }
        Date limite = c.getExpiraApartado();
        if (limite == null) {
            limite = c.getFechaRegistro() == null ? ahora : Fechas.sumarMinutos(c.getFechaRegistro(), minutos);
        }
        return !limite.after(ahora);
    }

    /**
     * Acción del paciente autenticado en su portal: solo puede confirmar o cancelar SUS propias citas futuras
     * y activas, nunca cambiarlas a otros estados.
     */
    public void actualizarDesdePortal(Long id, Paciente paciente, EstadoCita estado) {
        Consultorio consultorio = paciente.getConsultorio();
        bloquearConsultorio(consultorio);
        Cita c = delConsultorio(id, consultorio);
        if (c == null || !paciente.equals(c.getPaciente())
                || (estado != EstadoCita.CONFIRMADA && estado != EstadoCita.CANCELADA)) {
            throw new ReglaNegocioException("No se puede actualizar esta cita desde el portal.");
        }
        validarCitaFuturaActiva(c);
        c.setEstado(estado);
    }

    /** Cancelación hecha por el propio paciente con su código. */
    public Cita cancelarPorCodigo(String codigo) {
        Cita c = porCodigo(codigo);
        if (c == null) {
            throw new ReglaNegocioException("No encontramos una cita con ese código.");
        }
        // Se recarga con bloqueo de escritura para que dos cancelaciones simultáneas con el mismo código no choquen.
        em.refresh(c, LockModeType.PESSIMISTIC_WRITE);
        validarCitaFuturaActiva(c);
        c.setEstado(EstadoCita.CANCELADA);
        return c;
    }

    /** Verifica que la cita sea futura, siga ocupando horario y no tenga consulta ya registrada. */
    private void validarCitaFuturaActiva(Cita c) {
        if (!c.getFechaHora().after(new Date()) || !ocupaHorario(c.getEstado()) || c.getConsulta() != null) {
            throw new ReglaNegocioException("Solo se pueden actualizar citas futuras y activas.");
        }
    }

    /** Obtiene el consultorio con bloqueo pesimista de escritura; así las operaciones sobre su agenda se hacen una por una. */
    private Consultorio bloquearConsultorio(Consultorio consultorio) {
        // Una fila ya existente serializa las modificaciones de la agenda de este consultorio.
        if (consultorio == null || consultorio.getId() == null) {
            throw new ReglaNegocioException("Selecciona un consultorio.");
        }
        Consultorio c = em.find(Consultorio.class, consultorio.getId(), LockModeType.PESSIMISTIC_WRITE);
        if (c == null) {
            throw new ReglaNegocioException("Selecciona un consultorio.");
        }
        return c;
    }

    /** Validaciones básicas de los campos de la cita (fecha, motivo, estado, modalidad y duración 15 a 180 min). */
    private void validarDatosCita(Cita c) {
        if (c.getFechaHora() == null) {
            throw new ReglaNegocioException("Indica la fecha y hora de la cita.");
        }
        if (c.getMotivo() == null || c.getMotivo().trim().isEmpty() || c.getMotivo().length() > 1000) {
            throw new ReglaNegocioException("Indica el motivo de la cita (hasta 1000 caracteres).");
        }
        if (c.getEstado() == null || c.getTipo() == null) {
            throw new ReglaNegocioException("Selecciona el estado y la modalidad de la cita.");
        }
        if (c.getDuracionMinutos() < 15 || c.getDuracionMinutos() > 180) {
            throw new ReglaNegocioException("La duración debe estar entre 15 y 180 minutos.");
        }
    }

    /** Indica si el estado reserva el horario: solo pendiente, confirmada y apartada; las canceladas o completadas lo liberan. */
    private boolean ocupaHorario(EstadoCita estado) {
        return estado == EstadoCita.PENDIENTE || estado == EstadoCita.CONFIRMADA || estado == EstadoCita.APARTADA;
    }

    /** Rechaza la cita si choca con un evento de Google Calendar o con otra cita que ocupe horario. */
    private void validarEmpalmes(Cita c, EstadoCita estado, Consultorio consultorio) {
        if (!ocupaHorario(estado)) {
            return;
        }
        Date fin = Fechas.sumarMinutos(c.getFechaHora(), c.getDuracionMinutos());
        // Primero se revisan los bloqueos externos (Google Calendar).
        if (!disponibilidadService.bloqueos(c.getFechaHora(), fin, consultorio).isEmpty()) {
            throw new ReglaNegocioException("Ese horario está ocupado en Google Calendar. Elige otra hora.");
        }
        // Después las demás citas; se ignora la misma cita (reprogramación) y se compara el fin de la otra contra el inicio de esta.
        for (Cita o : disponibilidadService.citasQueOcupan(c.getFechaHora(), fin, consultorio)) {
            if (!o.getId().equals(c.getId()) && Fechas.sumarMinutos(o.getFechaHora(), o.getDuracionMinutos()).after(c.getFechaHora())) {
                throw new ReglaNegocioException("Ese horario se empalma con otra cita. Elige otra hora.");
            }
        }
    }

    /** Genera códigos aleatorios hasta encontrar uno que no exista, para que cada cita tenga un código público único. */
    private String codigoUnico() {
        String codigo;
        do {
            codigo = Seguridad.codigoCita();
        } while (porCodigo(codigo) != null);
        return codigo;
    }
}
