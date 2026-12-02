package com.nutricion.web.beans;

import com.nutricion.entidades.Paciente;
import com.nutricion.servicios.PacienteFacade;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.util.List;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.context.RequestContext;

/**
 * Pantalla de pacientes: lista con búsqueda, alta, edición y baja. ViewScoped para mantener
 * el filtro y el paciente seleccionado mientras se usa el diálogo. Todas las operaciones pasan el
 * consultorio activo al EJB, de modo que un nutriólogo nunca ve pacientes de otro consultorio.
 */
@Named
@ViewScoped
public class PacienteBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private PacienteFacade pacienteFacade;

    @Inject
    private LoginBean loginBean;

    private List<Paciente> pacientes;
    private String filtro;
    private Paciente seleccionado = new Paciente();

    /**
     * Se ejecuta al abrir la vista: carga la lista (con el filtro vacío trae todos).
     */
    @PostConstruct
    public void cargar() {
        pacientes = pacienteFacade.buscar(filtro, loginBean.getConsultorioActivo());
    }

    // Acción del botón Buscar: vuelve a consultar con el texto del filtro.
    public void buscar() {
        cargar();
    }

    /**
     * Prepara el diálogo para un paciente nuevo, ya asociado al consultorio activo.
     */
    public void nuevo() {
        seleccionado = new Paciente();
        seleccionado.setConsultorio(loginBean.getConsultorioActivo());
    }

    /**
     * Prepara el diálogo de edición. Se vuelve a leer desde el EJB con el consultorio activo para
     * confirmar que el paciente le pertenece (no se confía en el objeto que llega de la tabla).
     */
    public void editar(Paciente p) {
        seleccionado = pacienteFacade.delConsultorio(p.getId(), loginBean.getConsultorioActivo());
    }

    /**
     * Guarda (alta o actualización). Si no tenía id es un alta, y solo cambia el texto del mensaje.
     */
    public void guardar() {
        try {
            boolean nuevo = seleccionado.getId() == null;
            pacienteFacade.guardar(seleccionado, loginBean.getConsultorioActivo());
            Mensajes.info(nuevo ? "Paciente registrado." : "Paciente actualizado.");
            cargar();
            // Con PrimeFaces se cierra el diálogo desde el servidor ejecutando JavaScript del widget dlgPaciente.
            // Solo se llega aquí si no hubo error; si falló, el diálogo queda abierto mostrando el mensaje.
            RequestContext.getCurrentInstance().execute("PF('dlgPaciente').hide()");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Elimina al paciente y, por cascada en el EJB, su historial (se avisa en el mensaje).
     */
    public void eliminar(Paciente p) {
        try {
            pacienteFacade.eliminar(p.getId(), loginBean.getConsultorioActivo());
            Mensajes.info("Se eliminó a " + p.getNombre() + " junto con su historial.");
            cargar();
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    // Getters y setters para el binding de la vista.
    public List<Paciente> getPacientes() { return pacientes; }
    public String getFiltro() { return filtro; }
    public void setFiltro(String filtro) { this.filtro = filtro; }
    public Paciente getSeleccionado() { return seleccionado; }
    public void setSeleccionado(Paciente seleccionado) { this.seleccionado = seleccionado; }
}
