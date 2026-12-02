package com.nutricion.web.beans;

import com.nutricion.entidades.BloqueHorario;
import com.nutricion.entidades.ConfiguracionAgenda;
import com.nutricion.entidades.HorarioLaboral;
import com.nutricion.servicios.BloquesSemana;
import com.nutricion.servicios.DisponibilidadService;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.util.List;
import java.util.Map;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;

@Named
@ViewScoped
public class ConfigAgendaBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private DisponibilidadService disponibilidadService;

    @Inject
    private LoginBean loginBean;

    private ConfiguracionAgenda configuracion;
    private List<HorarioLaboral> horarios;
    /** Bloques de la semana que edita la cuadrícula (ver {@link BloquesSemana}). */
    private String bloquesTexto;
    /** Bloques como están guardados, para indicar cambios pendientes en la vista. */
    private String bloquesGuardados;

    @PostConstruct
    public void cargar() {
        configuracion = disponibilidadService.obtenerConfiguracion(loginBean.getConsultorioActivo());
        horarios = disponibilidadService.listarHorarios(loginBean.getConsultorioActivo());
        bloquesTexto = BloquesSemana.formatear(horarios);
        bloquesGuardados = bloquesTexto;
    }

    public void guardar() {
        try {
            Map<Integer, List<BloqueHorario>> semana = BloquesSemana.parsear(bloquesTexto);
            for (HorarioLaboral h : horarios) {
                h.reemplazarBloques(semana.get(h.getDiaSemana()));
            }
            disponibilidadService.guardar(loginBean.getConsultorioActivo(), configuracion, horarios);
            cargar();
            Mensajes.info("Horarios laborales y parámetros de agenda guardados.");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    public ConfiguracionAgenda getConfiguracion() { return configuracion; }
    public void setConfiguracion(ConfiguracionAgenda configuracion) { this.configuracion = configuracion; }
    public List<HorarioLaboral> getHorarios() { return horarios; }
    public void setHorarios(List<HorarioLaboral> horarios) { this.horarios = horarios; }
    public String getBloquesTexto() { return bloquesTexto; }
    public String getBloquesGuardados() { return bloquesGuardados; }
    public void setBloquesTexto(String bloquesTexto) { this.bloquesTexto = bloquesTexto; }
}
