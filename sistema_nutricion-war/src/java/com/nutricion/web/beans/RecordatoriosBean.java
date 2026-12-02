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

    @PostConstruct
    public void cargar() {
        avisos = consultar();
        conversacionesPendientes = contarConversaciones();
    }

    public void actualizar() {
        List<Cita> actuales = consultar();
        long pendientes = contarConversaciones();
        if (!mismosAvisos(actuales) || pendientes != conversacionesPendientes) {
            avisos = actuales;
            conversacionesPendientes = pendientes;
            RequestContext.getCurrentInstance().update("frmRecordatorios:avisos");
        }
    }

    /** Conversaciones de WhatsApp que esperan a una persona (HU-36); solo las ve el equipo clínico. */
    private long contarConversaciones() {
        Rol rol = login.getUsuario().getRol();
        return rol == Rol.ADMIN || rol == Rol.NUTRIOLOGO
                ? conversaciones.contarPendientes(login.getConsultorioActivo()) : 0;
    }

    private List<Cita> consultar() {
        return recordatorios.vigentes(login.getConsultorioActivo(), login.getUsuario().getRol());
    }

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

    public List<Cita> getAvisos() { return avisos; }
    public long getConversacionesPendientes() { return conversacionesPendientes; }
}
