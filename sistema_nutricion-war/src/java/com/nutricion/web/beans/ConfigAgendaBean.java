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

/**
 * Pantalla de configuración de la agenda: horarios laborales por día (bloques) y parámetros
 * (duración, anticipación, etc.). ViewScoped: conserva lo editado mientras el usuario permanece
 * en la misma vista. Todo se consulta y guarda por consultorio activo (aislamiento entre consultorios).
 */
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

    /**
     * Carga la configuración y los horarios del consultorio activo; se ejecuta al crear el bean
     * y de nuevo después de guardar para mostrar lo realmente persistido.
     */
    @PostConstruct
    public void cargar() {
        configuracion = disponibilidadService.obtenerConfiguracion(loginBean.getConsultorioActivo());
        horarios = disponibilidadService.listarHorarios(loginBean.getConsultorioActivo());
        // La cuadrícula visual trabaja con un texto compacto de bloques; BloquesSemana convierte entre ese texto y los objetos.
        bloquesTexto = BloquesSemana.formatear(horarios);
        bloquesGuardados = bloquesTexto;
    }

    /**
     * Guarda horarios y parámetros: convierte el texto de la cuadrícula en bloques por día,
     * se los asigna a cada HorarioLaboral y delega en el EJB (que valida, p. ej. bloques que no se traslapen).
     */
    public void guardar() {
        try {
            // Si el texto es inválido, parsear lanza una excepción que se muestra como mensaje.
            Map<Integer, List<BloqueHorario>> semana = BloquesSemana.parsear(bloquesTexto);
            for (HorarioLaboral h : horarios) {
                // Cada día de la semana recibe su lista de bloques (puede quedar vacía = día no laborable).
                h.reemplazarBloques(semana.get(h.getDiaSemana()));
            }
            disponibilidadService.guardar(loginBean.getConsultorioActivo(), configuracion, horarios);
            // Se recarga desde la base para que la pantalla refleje lo guardado y se limpie el aviso de cambios pendientes.
            cargar();
            Mensajes.info("Horarios laborales y parámetros de agenda guardados.");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    // Getters y setters para el binding de la vista.
    public ConfiguracionAgenda getConfiguracion() { return configuracion; }
    public void setConfiguracion(ConfiguracionAgenda configuracion) { this.configuracion = configuracion; }
    public List<HorarioLaboral> getHorarios() { return horarios; }
    public void setHorarios(List<HorarioLaboral> horarios) { this.horarios = horarios; }
    public String getBloquesTexto() { return bloquesTexto; }
    public String getBloquesGuardados() { return bloquesGuardados; }
    public void setBloquesTexto(String bloquesTexto) { this.bloquesTexto = bloquesTexto; }
}
