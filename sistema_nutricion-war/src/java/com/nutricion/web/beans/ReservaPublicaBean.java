package com.nutricion.web.beans;

import com.nutricion.entidades.Cita;
import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.Paciente;
import com.nutricion.entidades.TipoCita;
import com.nutricion.servicios.CitaFacade;
import com.nutricion.servicios.ConsultorioFacade;
import com.nutricion.servicios.DisponibilidadService;
import com.nutricion.servicios.Fechas;
import com.nutricion.servicios.NotificacionService;
import com.nutricion.util.ContactoReservaException;
import com.nutricion.util.LimiteIntentos;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.ejb.EJBException;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Named;

/** Flujo público de disponibilidad, reserva y confirmación (HU-19 a HU-21). */
// Portal público de reservas (sin login). Pasos de la pantalla: 1) elegir consultorio, 2) elegir fecha,
// 3) elegir un horario libre (slot), 4) capturar datos del paciente y 5) confirmar. ViewScoped mantiene la
// selección mientras el usuario interactúa con AJAX en la misma página.
@Named
@ViewScoped
public class ReservaPublicaBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private ConsultorioFacade consultorioFacade;

    @EJB
    private DisponibilidadService disponibilidadService;

    @EJB
    private CitaFacade citaFacade;
    @EJB
    private NotificacionService notificacionService;
    @EJB
    // Sincroniza con Google Calendar del consultorio (nombre completo de la clase en lugar de import).
    private com.nutricion.servicios.SincronizadorCalendario sincronizador;

    // Estado del asistente de reserva: consultorios disponibles, consultorio y fecha elegidos, horarios libres
    // del día y el horario seleccionado (en milisegundos, para enviarlo fácilmente desde la vista).
    private List<Consultorio> consultorios = new ArrayList<>();
    private Long consultorioId;
    private Date fecha;
    private List<Date> slots = new ArrayList<>();
    private Long slotSeleccionadoMs;

    // Datos capturados del paciente y de la cita; citaConfirmada se llena al terminar y cambia la vista a la confirmación.
    private Paciente paciente = new Paciente();
    private Cita cita = new Cita();
    private Cita citaConfirmada;
    private boolean confirmacionWhatsapp;
    private boolean confirmacionEnviada;

    /**
     * Inicializa la reserva al abrir la página. Acepta ?c=slug para llegar directo al consultorio desde un enlace compartido.
     */
    @PostConstruct
    public void iniciar() {
        consultorios = consultorioFacade.activos();
        // El slug es el identificador legible del consultorio en la URL; solo se acepta si existe y está activo.
        String slug = FacesContext.getCurrentInstance().getExternalContext().getRequestParameterMap().get("c");
        if (slug != null) {
            Consultorio elegido = consultorioFacade.porSlug(slug);
            if (elegido != null && elegido.isActivo()) {
                consultorioId = elegido.getId();
            } else {
                Mensajes.error("Este consultorio no está disponible. Elige uno de la lista.");
            }
        } else if (consultorios.size() == 1) {
            // Sin enlace de consultorio solo se preselecciona cuando hay uno; con varios, el paciente elige.
            consultorioId = consultorios.get(0).getId();
        }
        // Por defecto se propone el día de mañana y una cita presencial.
        fecha = Fechas.sumarDias(new Date(), 1);
        cita.setTipo(TipoCita.PRESENCIAL);
        cargarHorarios();
    }

    /**
     * Recalcula los horarios libres del día elegido (se llama al cambiar consultorio o fecha) y borra la selección anterior.
     */
    public void cargarHorarios() {
        Consultorio c = consultorioSeleccionado();
        // El EJB calcula los slots con los horarios laborales del consultorio, menos las citas ya ocupadas.
        slots = disponibilidadService.slotsDisponibles(fecha, c);
        slotSeleccionadoMs = null;
    }

    /**
     * Guarda el horario que el paciente pulsó.
     */
    public void seleccionarSlot(Date slot) {
        if (slot != null) {
            this.slotSeleccionadoMs = slot.getTime();
        }
    }

    /**
     * Hora de un slot en formato 24 h para los botones de horario.
     */
    public String horaSlot(Date slot) {
        return new SimpleDateFormat("HH:mm", new Locale("es", "MX")).format(slot);
    }

    /** Fecha elegida en texto, por ejemplo «lunes 30 de noviembre». */
    public String getFechaLegible() {
        return fecha == null ? "" : new SimpleDateFormat("EEEE d 'de' MMMM", new Locale("es", "MX")).format(fecha);
    }

    /** Resumen de la fecha y hora elegidas para mostrarlo junto al botón de confirmar; vacío si falta la hora. */
    public String getResumenSeleccion() {
        if (slotSeleccionadoMs == null) {
            return "";
        }
        Date slot = new Date(slotSeleccionadoMs);
        return new SimpleDateFormat("EEEE d 'de' MMMM", new Locale("es", "MX")).format(slot) + " a las " + horaSlot(slot);
    }

    /** Nombre del consultorio elegido, o vacío si aún no hay uno. */
    public String getNombreConsultorio() {
        if (consultorioId == null || consultorios == null) {
            return "";
        }
        for (Consultorio c : consultorios) {
            if (consultorioId.equals(c.getId())) {
                return c.getNombre();
            }
        }
        return "";
    }

    /**
     * Crea la cita. Antes valida el teléfono si eligió WhatsApp y un límite de intentos fallidos por sesión
     * (evita que alguien pruebe muchos datos de contacto para averiguar quién es paciente). Luego el EJB guarda paciente y cita validando que el
     * horario siga libre, se sincroniza el calendario y se envía la confirmación.
     */
    public void reservar() {
        // Evita doble reserva si el botón se pulsa de nuevo cuando ya se mostró la confirmación.
        if (citaConfirmada != null) {
            return;
        }
        if (confirmacionWhatsapp && !notificacionService.telefonoWhatsappValido(paciente.getTelefono())) {
            Mensajes.error("Para WhatsApp, escribe el teléfono con + y código de país.");
            return;
        }
        Deque<Long> rechazos = rechazosDeContacto();
        // synchronized: la cola de rechazos vive en la sesión y podría usarse desde dos peticiones a la vez.
        synchronized (rechazos) {
            if (!LimiteIntentos.permitido(rechazos, System.currentTimeMillis())) {
                Mensajes.error("Hiciste varios intentos que no se pudieron completar. Vuelve a intentarlo en "
                        + LimiteIntentos.minutosDeEspera(rechazos, System.currentTimeMillis())
                        + " minutos o comunícate con el consultorio.");
                return;
            }
        }
        try {
            if (slotSeleccionadoMs == null) {
                Mensajes.error("Selecciona un horario disponible.");
                return;
            }
            Consultorio c = consultorioSeleccionado();
            cita.setFechaHora(new Date(slotSeleccionadoMs));
            // agendarPublica valida datos y disponibilidad en el servidor; aunque el slot se viera libre, si otra persona
            // lo tomó un instante antes, el EJB lo rechaza y se muestra el mensaje.
            citaConfirmada = citaFacade.agendarPublica(paciente, cita, c);
            // La cita ya está guardada: se publica en el Google Calendar del consultorio sin esperar los 5 min.
            sincronizador.sincronizarAhora(c);
            // Si falla el envío de confirmación la cita sigue siendo válida: solo se avisa que no se envió.
            try {
                confirmacionEnviada = notificacionService.enviarConfirmacion(citaConfirmada, confirmacionWhatsapp);
            } catch (EJBException e) {
                confirmacionEnviada = false;
            }
            Mensajes.info("Tu cita quedó agendada con código " + citaConfirmada.getCodigo() + ".");
            // Se limpia el formulario para que no queden los datos personales del paciente en la vista.
            paciente = new Paciente();
            cita = new Cita();
            cita.setTipo(TipoCita.PRESENCIAL);
            cargarHorarios();
        } catch (ContactoReservaException e) {
            // Rechazo por datos de contacto (correo y teléfono que no corresponden al mismo paciente, o paciente que ya
            // tiene una cita próxima): siempre el mismo mensaje, sin revelar
            // de quién es el correo o teléfono, y cuenta como intento fallido para el límite.
            synchronized (rechazos) {
                LimiteIntentos.registrarRechazo(rechazos, System.currentTimeMillis());
            }
            Mensajes.error(e);
            // En cualquier error se recargan los horarios, por si el slot elegido ya no está libre.
            cargarHorarios();
        } catch (Exception e) {
            Mensajes.error(e);
            cargarHorarios();
        }
    }

    /** Rechazos por contacto de esta sesión: sobreviven a recargar la página de reserva. */
    @SuppressWarnings("unchecked")
    private Deque<Long> rechazosDeContacto() {
        Map<String, Object> sesion = FacesContext.getCurrentInstance().getExternalContext().getSessionMap();
        return (Deque<Long>) sesion.computeIfAbsent("reserva.rechazosContacto", k -> new ArrayDeque<Long>());
    }

    /**
     * Vuelve al paso inicial para hacer otra reserva.
     */
    public void nuevaReserva() {
        citaConfirmada = null;
        confirmacionWhatsapp = false;
        confirmacionEnviada = false;
        cargarHorarios();
    }

    // Opciones de confirmación por WhatsApp (solo si el servicio está configurado en el servidor).
    public boolean isWhatsappDisponible() {
        return notificacionService.whatsappDisponible();
    }

    public boolean isConfirmacionWhatsapp() {
        return confirmacionWhatsapp;
    }

    public void setConfirmacionWhatsapp(boolean confirmacionWhatsapp) {
        this.confirmacionWhatsapp = confirmacionWhatsapp;
    }

    /**
     * Texto que se muestra en la confirmación según si se pudo enviar el aviso y por qué medio.
     */
    public String getMensajeConfirmacion() {
        if (!confirmacionEnviada) {
            return "El envío de la confirmación no está disponible. Usa tu código para consultar la cita.";
        }
        return confirmacionWhatsapp ? "Confirmación enviada por WhatsApp." : "Confirmación enviada por correo.";
    }

    /**
     * Busca el consultorio elegido dentro de la lista de activos cargada; si el id no está ahí, devuelve null
     * (un id manipulado no da acceso a consultorios inactivos).
     */
    private Consultorio consultorioSeleccionado() {
        if (consultorioId == null) {
            return null;
        }
        return consultorios.stream().filter(c -> consultorioId.equals(c.getId())).findFirst().orElse(null);
    }

    // Getters y setters; getFechaMinima impide elegir fechas pasadas en el calendario de la vista.
    public Date getFechaMinima() { return new Date(); }
    public List<Consultorio> getConsultorios() { return consultorios; }
    public Long getConsultorioId() { return consultorioId; }
    public void setConsultorioId(Long consultorioId) { this.consultorioId = consultorioId; }
    public Date getFecha() { return fecha; }
    public void setFecha(Date fecha) { this.fecha = fecha; }
    public List<Date> getSlots() { return slots; }
    public Long getSlotSeleccionadoMs() { return slotSeleccionadoMs; }
    public void setSlotSeleccionadoMs(Long slotSeleccionadoMs) { this.slotSeleccionadoMs = slotSeleccionadoMs; }
    public Paciente getPaciente() { return paciente; }
    public Cita getCita() { return cita; }
    public Cita getCitaConfirmada() { return citaConfirmada; }

    /** Enlace "Agregar a mi Google Calendar" para el paciente (no requiere iniciar sesión ni OAuth). */
    public String getEnlaceGoogleCalendar() {
        return com.nutricion.util.EnlaceCalendario.google(citaConfirmada);
    }
}
