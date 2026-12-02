package com.nutricion.web.beans;

import com.nutricion.entidades.Cita;
import com.nutricion.entidades.EstadoCita;
import com.nutricion.servicios.CitaFacade;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.util.Date;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Named;

/** Consulta y cancelación pública de una cita mediante su código (HU-20). */
@Named
@ViewScoped
public class MiCitaBean implements Serializable {

    private static final long serialVersionUID = 1L;

    // Se usa nombre completo de la clase en estos dos campos; equivale a importarla.
    @EJB
    private com.nutricion.servicios.SincronizadorCalendario sincronizador;

    @EJB
    private CitaFacade citaFacade;

    private String codigo;
    private Cita cita;

    /** Permite llegar con el código ya escrito desde la confirmación de la reserva. */
    @PostConstruct
    public void iniciar() {
        String recibido = FacesContext.getCurrentInstance().getExternalContext()
                .getRequestParameterMap().get("codigo");
        // Si la URL trae ?codigo=XXXX (por ejemplo desde la confirmación de la reserva) se busca automáticamente.
        if (recibido != null && !recibido.trim().isEmpty()) {
            codigo = recibido.trim();
            buscar();
        }
    }

    /**
     * Busca la cita por su código. Es pública (sin login): el código funciona como llave de acceso a la cita.
     */
    public void buscar() {
        // no-store: el navegador no debe guardar en caché la página con los datos de la cita.
        FacesContext.getCurrentInstance().getExternalContext().setResponseHeader("Cache-Control", "no-store");
        if (codigo == null || codigo.trim().isEmpty()) {
            Mensajes.error("Escribe el código de tu cita.");
            return;
        }
        // La búsqueda se hace solo por código exacto, sin listar citas de otros pacientes.
        cita = citaFacade.porCodigo(codigo);
        if (cita == null) {
            Mensajes.error("No encontramos ninguna cita con ese código. Revisa que esté bien escrito.");
        }
    }

    /**
     * Cancela la cita encontrada por su código, y avisa al calendario de Google del consultorio.
     */
    public void cancelar() {
        if (cita == null) {
            return;
        }
        try {
            cita = citaFacade.cancelarPorCodigo(cita.getCodigo());
            // Se retira el evento del Google Calendar del consultorio sin esperar al temporizador.
            sincronizador.sincronizarAhora(cita.getPaciente().getConsultorio());
            Mensajes.info("Tu cita " + cita.getCodigo() + " fue cancelada.");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /** Enlace "Agregar a mi Google Calendar" para la cita consultada. */
    public String getEnlaceGoogleCalendar() {
        return com.nutricion.util.EnlaceCalendario.google(cita);
    }

    /**
     * Limpia la pantalla para consultar otro código.
     */
    public void otraCita() {
        cita = null;
        codigo = null;
    }

    /** Solo las citas futuras y activas pueden cancelarse desde aquí. */
    public boolean isCancelable() {
        // No se puede cancelar si no hay cita, si ya tiene consulta registrada, si no tiene fecha o si ya pasó.
        if (cita == null || cita.getConsulta() != null || cita.getFechaHora() == null
                || !cita.getFechaHora().after(new Date())) {
            return false;
        }
        // Además, el estado debe ser uno activo (no cancelada, completada ni inasistencia).
        EstadoCita e = cita.getEstado();
        return e == EstadoCita.PENDIENTE || e == EstadoCita.CONFIRMADA || e == EstadoCita.APARTADA;
    }

    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public Cita getCita() { return cita; }
}
