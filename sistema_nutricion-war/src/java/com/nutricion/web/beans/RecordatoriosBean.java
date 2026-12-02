package com.nutricion.web.beans;

import com.nutricion.entidades.Cita;
import com.nutricion.entidades.Rol;
import com.nutricion.servicios.ConversacionFacade;
import com.nutricion.servicios.RecordatorioFacade;
import java.io.Serializable;
import java.util.List;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.context.RequestContext;

/**
 * Bean del panel de avisos (campana de recordatorios y contador de conversaciones de WhatsApp pendientes).
 * Se refresca periódicamente con un componente p:poll que llama a actualizar(). Muestra solo lo que corresponde
 * al rol del usuario y a su consultorio.
 */
@Named
@ViewScoped
public class RecordatoriosBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private RecordatorioFacade recordatorios;

    @EJB
    private ConversacionFacade conversaciones;

    @Inject
    private LoginBean login;

    private List<Cita> avisos;
    private long conversacionesPendientes;

    /**
     * Carga inicial al abrir la página.
     */
    @PostConstruct
    public void cargar() {
        avisos = consultar();
        conversacionesPendientes = contarConversaciones();
    }

    /**
     * Llamada periódica (polling): consulta de nuevo y solo repinta el panel si algo cambió, para no
     * recargar la pantalla en cada tick ni hacer parpadear los avisos.
     */
    public void actualizar() {
        List<Cita> actuales = consultar();
        long pendientes = contarConversaciones();
        if (!mismosAvisos(actuales) || pendientes != conversacionesPendientes) {
            avisos = actuales;
            conversacionesPendientes = pendientes;
            // Actualiza únicamente el componente JSF frmRecordatorios:avisos (id del formulario y del contenedor en la vista).
            RequestContext.getCurrentInstance().update("frmRecordatorios:avisos");
        }
    }

    /** Conversaciones de WhatsApp que esperan a una persona (HU-36); solo las ve el equipo clínico. */
    private long contarConversaciones() {
        Rol rol = login.getUsuario().getRol();
        // Recepción no ve conversaciones: pueden contener información clínica y solo las atiende el equipo clínico.
        return rol == Rol.ADMIN || rol == Rol.NUTRIOLOGO
                ? conversaciones.contarPendientes(login.getConsultorioActivo()) : 0;
    }

    // Citas con aviso vigente según el rol (cada rol ve distintos recordatorios).
    private List<Cita> consultar() {
        return recordatorios.vigentes(login.getConsultorioActivo(), login.getUsuario().getRol());
    }

    /**
     * Compara las listas actual y anterior (cantidad, cita, hora, nombre del paciente y motivo) para decidir si hay algo nuevo que pintar.
     */
    private boolean mismosAvisos(List<Cita> actuales) {
        if (avisos.size() != actuales.size()) {
            return false;
        }
        for (int i = 0; i < avisos.size(); i++) {
            Cita anterior = avisos.get(i);
            Cita actual = actuales.get(i);
            if (!anterior.equals(actual) || !anterior.getFechaHora().equals(actual.getFechaHora())
                    || !anterior.getPaciente().getNombre().equals(actual.getPaciente().getNombre())
                    || !anterior.getMotivo().equals(actual.getMotivo())) {
                return false;
            }
        }
        return true;
    }

    // Getters para la vista.
    public List<Cita> getAvisos() { return avisos; }
    public long getConversacionesPendientes() { return conversacionesPendientes; }
}
