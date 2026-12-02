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
    private com.nutricion.servicios.SincronizadorCalendario sincronizador;

    private List<Consultorio> consultorios = new ArrayList<>();
    private Long consultorioId;
    private Date fecha;
    private List<Date> slots = new ArrayList<>();
    private Long slotSeleccionadoMs;

    private Paciente paciente = new Paciente();
    private Cita cita = new Cita();
    private Cita citaConfirmada;
    private boolean confirmacionWhatsapp;
    private boolean confirmacionEnviada;

    @PostConstruct
    public void iniciar() {
        consultorios = consultorioFacade.activos();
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
        fecha = Fechas.sumarDias(new Date(), 1);
        cita.setTipo(TipoCita.PRESENCIAL);
        cargarHorarios();
    }

    public void cargarHorarios() {
        Consultorio c = consultorioSeleccionado();
        slots = disponibilidadService.slotsDisponibles(fecha, c);
        slotSeleccionadoMs = null;
    }

    public void seleccionarSlot(Date slot) {
        if (slot != null) {
            this.slotSeleccionadoMs = slot.getTime();
        }
    }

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

    public void reservar() {
        if (citaConfirmada != null) {
            return;
        }
        if (confirmacionWhatsapp && !notificacionService.telefonoWhatsappValido(paciente.getTelefono())) {
            Mensajes.error("Para WhatsApp, escribe el teléfono con + y código de país.");
            return;
        }
        Deque<Long> rechazos = rechazosDeContacto();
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
            citaConfirmada = citaFacade.agendarPublica(paciente, cita, c);
            // La cita ya está guardada: se publica en el Google Calendar del consultorio sin esperar los 5 min.
            sincronizador.sincronizarAhora(c);
            try {
                confirmacionEnviada = notificacionService.enviarConfirmacion(citaConfirmada, confirmacionWhatsapp);
            } catch (EJBException e) {
                confirmacionEnviada = false;
            }
            Mensajes.info("Tu cita quedó agendada con código " + citaConfirmada.getCodigo() + ".");
            paciente = new Paciente();
            cita = new Cita();
            cita.setTipo(TipoCita.PRESENCIAL);
            cargarHorarios();
        } catch (ContactoReservaException e) {
            synchronized (rechazos) {
                LimiteIntentos.registrarRechazo(rechazos, System.currentTimeMillis());
            }
            Mensajes.error(e);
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

    public void nuevaReserva() {
        citaConfirmada = null;
        confirmacionWhatsapp = false;
        confirmacionEnviada = false;
        cargarHorarios();
    }

    public boolean isWhatsappDisponible() {
        return notificacionService.whatsappDisponible();
    }

    public boolean isConfirmacionWhatsapp() {
        return confirmacionWhatsapp;
    }

    public void setConfirmacionWhatsapp(boolean confirmacionWhatsapp) {
        this.confirmacionWhatsapp = confirmacionWhatsapp;
    }

    public String getMensajeConfirmacion() {
        if (!confirmacionEnviada) {
            return "El envío de la confirmación no está disponible. Usa tu código para consultar la cita.";
        }
        return confirmacionWhatsapp ? "Confirmación enviada por WhatsApp." : "Confirmación enviada por correo.";
    }

    private Consultorio consultorioSeleccionado() {
        if (consultorioId == null) {
            return null;
        }
        return consultorios.stream().filter(c -> consultorioId.equals(c.getId())).findFirst().orElse(null);
    }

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
