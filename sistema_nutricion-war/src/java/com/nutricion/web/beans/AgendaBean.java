package com.nutricion.web.beans;

import com.nutricion.entidades.Cita;
import com.nutricion.entidades.BloqueoCalendario;
import com.nutricion.entidades.EstadoCita;
import com.nutricion.entidades.OrigenCita;
import com.nutricion.entidades.Paciente;
import com.nutricion.servicios.CitaFacade;
import com.nutricion.servicios.DisponibilidadService;
import com.nutricion.servicios.Fechas;
import com.nutricion.servicios.PacienteFacade;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.context.RequestContext;
import org.primefaces.event.ScheduleEntryMoveEvent;
import org.primefaces.event.SelectEvent;
import org.primefaces.model.DefaultScheduleEvent;
import org.primefaces.model.LazyScheduleModel;
import org.primefaces.model.ScheduleEvent;
import org.primefaces.model.ScheduleModel;

/**
 * Pantalla de agenda del consultorio: calendario (p:schedule de PrimeFaces), lista de citas del día con
 * filtro por estado y diálogo para crear, editar, reprogramar y cambiar el estado de las citas.
 * ViewScoped: conserva el día elegido y la cita en edición mientras se trabaja en la misma vista.
 * Todas las consultas al EJB pasan el consultorio activo, así cada consultorio ve solo su agenda.
 */
@Named
@ViewScoped
public class AgendaBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private CitaFacade citaFacade;

    @EJB
    private PacienteFacade pacienteFacade;

    @EJB
    private DisponibilidadService disponibilidadService;

    @Inject
    private LoginBean loginBean;

    // Modelo del calendario, día seleccionado, filtro y lista de citas del día, y pacientes para el selector del diálogo.
    private ScheduleModel scheduleModel;
    private Date fechaSeleccionada = new Date();
    private EstadoCita filtroEstado;
    private List<Cita> citasDelDia = new ArrayList<>();
    private List<Paciente> pacientes = new ArrayList<>();

    // Cita que se edita en el diálogo y id del paciente elegido en el selector.
    private Cita citaActual = new Cita();
    private Long pacienteIdSeleccionado;

    /**
     * Al abrir la vista crea un modelo "perezoso" (LazyScheduleModel): PrimeFaces pide solo los eventos del rango
     * visible (semana o mes) cada vez que el usuario navega, en lugar de cargar toda la agenda de golpe.
     */
    @PostConstruct
    public void iniciar() {
        scheduleModel = new LazyScheduleModel() {
            private static final long serialVersionUID = 1L;

            @Override
            // PrimeFaces llama a loadEvents con el rango que muestra el calendario.
            public void loadEvents(Date start, Date end) {
                List<Cita> citas = citaFacade.entreFechas(start, end, loginBean.getConsultorioActivo());
                for (Cita c : citas) {
                    // La hora de fin se calcula con la duración de la cita.
                    Date fin = Fechas.sumarMinutos(c.getFechaHora(), c.getDuracionMinutos());
                    String titulo = c.getPaciente().getNombre() + " · " + c.getEstado().getEtiqueta();
                    // El id de la cita se guarda como "data" del evento para identificarla al hacer clic o arrastrarla.
                    DefaultScheduleEvent ev = new DefaultScheduleEvent(titulo, c.getFechaHora(), fin, c.getId());
                    ev.setStyleClass(estiloEvento(c.getEstado()));
                    // Las citas completadas o canceladas no se pueden arrastrar a otra hora.
                    ev.setEditable(c.getEstado() != EstadoCita.COMPLETADA && c.getEstado() != EstadoCita.CANCELADA);
                    addEvent(ev);
                }
                // Los horarios ocupados en el Google Calendar del consultorio se pintan como bloqueos no editables.
                for (BloqueoCalendario bloqueo : disponibilidadService.bloqueos(start, end, loginBean.getConsultorioActivo())) {
                    DefaultScheduleEvent ocupado = new DefaultScheduleEvent(
                            "Ocupado · Google Calendar", bloqueo.getInicio(), bloqueo.getFin());
                    ocupado.setEditable(false);
                    ocupado.setStyleClass("cita-bloqueo");
                    addEvent(ocupado);
                }
            }
        };
        cargarDia();
    }

    /**
     * Carga las citas del día seleccionado y, si hay filtro de estado, deja solo las de ese estado.
     */
    public void cargarDia() {
        List<Cita> delDia = citaFacade.delDia(fechaSeleccionada == null ? new Date() : fechaSeleccionada,
                loginBean.getConsultorioActivo());
        if (filtroEstado == null) {
            citasDelDia = delDia;
        } else {
            citasDelDia = new ArrayList<>();
            for (Cita c : delDia) {
                if (c.getEstado() == filtroEstado) {
                    citasDelDia.add(c);
                }
            }
        }
    }

    /**
     * Botón "Nueva cita": prepara el diálogo para el día seleccionado.
     */
    public void nuevaCita() {
        prepararCita(Fechas.inicioDelDia(fechaSeleccionada == null ? new Date() : fechaSeleccionada));
    }

    /**
     * Inicializa una cita nueva para la fecha dada, con la duración por defecto del consultorio y origen PANEL
     * (para distinguirla de las reservadas en el portal público).
     */
    private void prepararCita(Date fecha) {
        pacientes = pacienteFacade.todos(loginBean.getConsultorioActivo());
        citaActual = new Cita();
        Calendar cal = Calendar.getInstance();
        cal.setTime(fecha);
        // Si se eligió un día completo (sin hora), se propone las 10:00.
        if (cal.get(Calendar.HOUR_OF_DAY) == 0 && cal.get(Calendar.MINUTE) == 0) {
            cal.set(Calendar.HOUR_OF_DAY, 10);
        }
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        citaActual.setFechaHora(cal.getTime());
        citaActual.setDuracionMinutos(disponibilidadService.obtenerConfiguracion(loginBean.getConsultorioActivo()).getDuracionConsultaMin());
        citaActual.setOrigen(OrigenCita.PANEL);
        pacienteIdSeleccionado = null;
    }

    /**
     * Abre una cita existente para editarla. Se vuelve a leer del EJB con el consultorio activo, para que no
     * pueda editarse una cita de otro consultorio aunque se manipule el id.
     */
    public void editarCita(Cita c) {
        if (c == null || c.getId() == null) return;
        citaActual = citaFacade.delConsultorio(c.getId(), loginBean.getConsultorioActivo());
        if (citaActual == null) {
            return;
        }
        pacientes = pacienteFacade.todos(loginBean.getConsultorioActivo());
        pacienteIdSeleccionado = citaActual.getPaciente() != null ? citaActual.getPaciente().getId() : null;
    }

    /**
     * Clic en un día vacío del calendario: prepara una cita nueva en esa fecha y actualiza la lista del día.
     */
    public void onDateSelect(SelectEvent event) {
        fechaSeleccionada = (Date) event.getObject();
        prepararCita(fechaSeleccionada);
        cargarDia();
    }

    /**
     * Clic en un evento del calendario: carga esa cita y le indica al JavaScript de la vista (parámetro
     * de callback abrirCita) si debe abrir el diálogo. Los bloqueos de Google no tienen id y no abren nada.
     */
    public void onEventSelect(SelectEvent event) {
        boolean abrir = false;
        ScheduleEvent ev = (ScheduleEvent) event.getObject();
        if (ev != null && ev.getData() instanceof Long) {
            citaActual = citaFacade.delConsultorio((Long) ev.getData(), loginBean.getConsultorioActivo());
            if (citaActual != null) {
                pacientes = pacienteFacade.todos(loginBean.getConsultorioActivo());
                pacienteIdSeleccionado = citaActual.getPaciente().getId();
                fechaSeleccionada = citaActual.getFechaHora();
                cargarDia();
                abrir = true;
            }
        }
        RequestContext.getCurrentInstance().addCallbackParam("abrirCita", abrir);
    }

    /**
     * Arrastrar y soltar una cita en el calendario: la reprograma sumando los días y minutos desplazados.
     * El EJB valida que el nuevo horario esté libre y dentro del horario laboral; si no, se muestra el error.
     */
    public void onEventMove(ScheduleEntryMoveEvent event) {
        try {
            ScheduleEvent ev = event.getScheduleEvent();
            if (ev != null && ev.getData() instanceof Long) {
                Cita c = citaFacade.delConsultorio((Long) ev.getData(), loginBean.getConsultorioActivo());
                if (c != null) {
                    Calendar cal = Calendar.getInstance();
                    cal.setTime(c.getFechaHora());
                    cal.add(Calendar.DAY_OF_MONTH, event.getDayDelta());
                    cal.add(Calendar.MINUTE, event.getMinuteDelta());
                    c.setFechaHora(cal.getTime());
                    fechaSeleccionada = citaFacade.guardar(c, loginBean.getConsultorioActivo()).getFechaHora();
                    cargarDia();
                    Mensajes.info("Cita reprogramada correctamente.");
                }
            }
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Guarda la cita del diálogo (alta o edición). El paciente se busca por id dentro del consultorio activo.
     */
    public void guardarCita() {
        try {
            if (pacienteIdSeleccionado != null) {
                citaActual.setPaciente(pacienteFacade.delConsultorio(pacienteIdSeleccionado, loginBean.getConsultorioActivo()));
            }
            boolean nueva = citaActual.getId() == null;
            citaActual = citaFacade.guardar(citaActual, loginBean.getConsultorioActivo());
            fechaSeleccionada = citaActual.getFechaHora();
            cargarDia();
            Mensajes.info(nueva ? "Cita agendada." : "Cita actualizada.");
            // El diálogo se cierra desde el servidor solo si se guardó sin errores.
            RequestContext.getCurrentInstance().execute("PF('dlgCita').hide()");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Cambia el estado de una cita (confirmada, completada, cancelada, no asistió...). Las transiciones válidas las controla el EJB.
     */
    public void cambiarEstado(Cita c, EstadoCita nuevoEstado) {
        try {
            citaFacade.cambiarEstado(c.getId(), nuevoEstado, loginBean.getConsultorioActivo());
            cargarDia();
            Mensajes.info("Estado actualizado a " + nuevoEstado.getEtiqueta() + ".");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Clase CSS del evento según su estado, para colorear el calendario.
     */
    private String estiloEvento(EstadoCita estado) {
        if (estado == null) return "cita-pendiente";
        switch (estado) {
            case CONFIRMADA: return "cita-confirmada";
            case COMPLETADA: return "cita-completada";
            case CANCELADA:
            case NO_ASISTIO: return "cita-cancelada";
            default: return "cita-pendiente";
        }
    }

    // Getters y setters para el binding de la vista.
    public ScheduleModel getScheduleModel() { return scheduleModel; }
    public Date getFechaSeleccionada() { return fechaSeleccionada; }
    public void setFechaSeleccionada(Date fechaSeleccionada) { this.fechaSeleccionada = fechaSeleccionada; }
    public EstadoCita getFiltroEstado() { return filtroEstado; }
    public void setFiltroEstado(EstadoCita filtroEstado) { this.filtroEstado = filtroEstado; }
    public List<Cita> getCitasDelDia() { return citasDelDia; }
    public List<Paciente> getPacientes() { return pacientes; }
    public Cita getCitaActual() { return citaActual; }

    /* La cita se captura con fecha y hora por separado; ambas se combinan en citaActual.fechaHora. */

    public Date getFechaCita() { return citaActual == null ? null : citaActual.getFechaHora(); }

    /** Cambia solo el día de la cita y conserva la hora elegida (09:00 si aún no hay). */
    public void setFechaCita(Date fecha) {
        if (citaActual == null) {
            return;
        }
        if (fecha == null) {
            citaActual.setFechaHora(null);
            return;
        }
        Calendar hora = Calendar.getInstance();
        if (citaActual.getFechaHora() != null) {
            hora.setTime(citaActual.getFechaHora());
        } else {
            hora.set(Calendar.HOUR_OF_DAY, 9);
            hora.set(Calendar.MINUTE, 0);
        }
        Calendar dia = Calendar.getInstance();
        dia.setTime(fecha);
        dia.set(Calendar.HOUR_OF_DAY, hora.get(Calendar.HOUR_OF_DAY));
        dia.set(Calendar.MINUTE, hora.get(Calendar.MINUTE));
        dia.set(Calendar.SECOND, 0);
        dia.set(Calendar.MILLISECOND, 0);
        citaActual.setFechaHora(dia.getTime());
    }

    /**
     * Hora de la cita en texto HH:mm para el selector de hora del diálogo.
     */
    public String getHoraCita() {
        if (citaActual == null || citaActual.getFechaHora() == null) {
            return null;
        }
        Calendar c = Calendar.getInstance();
        c.setTime(citaActual.getFechaHora());
        return String.format("%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    /** Cambia solo la hora de la cita (HH:mm) y conserva el día elegido. */
    public void setHoraCita(String hora) {
        // Si el texto no tiene formato HH:mm se ignora (protege contra valores manipulados).
        if (citaActual == null || hora == null || !hora.matches("\\d{2}:\\d{2}")) {
            return;
        }
        Calendar c = Calendar.getInstance();
        if (citaActual.getFechaHora() != null) {
            c.setTime(citaActual.getFechaHora());
        }
        c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(hora.substring(0, 2)));
        c.set(Calendar.MINUTE, Integer.parseInt(hora.substring(3, 5)));
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        citaActual.setFechaHora(c.getTime());
    }

    /** Horas que se ofrecen al agendar: de 06:00 a 21:45 cada 15 minutos, más la hora actual de la cita si no coincide. */
    public List<String> getHorasCita() {
        List<String> horas = new ArrayList<>();
        for (int minuto = 6 * 60; minuto < 22 * 60; minuto += 15) {
            horas.add(String.format("%02d:%02d", minuto / 60, minuto % 60));
        }
        String actual = getHoraCita();
        // Si la cita tiene una hora que no está en la lista (por ejemplo 10:10), se agrega para que el selector la muestre.
        if (actual != null && !horas.contains(actual)) {
            horas.add(actual);
            java.util.Collections.sort(horas);
        }
        return horas;
    }
    // Setters restantes del diálogo.
    public void setCitaActual(Cita citaActual) { this.citaActual = citaActual; }
    public Long getPacienteIdSeleccionado() { return pacienteIdSeleccionado; }
    public void setPacienteIdSeleccionado(Long pacienteIdSeleccionado) { this.pacienteIdSeleccionado = pacienteIdSeleccionado; }
}
