package com.nutricion.web.beans;

import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.Rol;
import com.nutricion.entidades.Usuario;
import com.nutricion.servicios.ConsultorioFacade;
import com.nutricion.servicios.UsuarioFacade;
import com.nutricion.util.ReglaNegocioException;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.util.Collections;
import java.util.List;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.context.RequestContext;

/** Administración de consultorios y usuarios/roles (HU-01, HU-03, HU-05). */
@Named
@ViewScoped
public class AdminBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private ConsultorioFacade consultorioFacade;

    @EJB
    private UsuarioFacade usuarioFacade;

    @Inject
    private LoginBean loginBean;

    // Listas que muestra la pantalla y formularios de los diálogos de consultorio y usuario.
    private List<Consultorio> consultorios;
    private List<Consultorio> consultoriosPublicos;
    private List<Usuario> usuarios;

    private Consultorio consultorioForm = new Consultorio();
    private Usuario administradorNuevo = new Usuario();
    private String passwordAdministrador;
    private Usuario usuarioForm = new Usuario();
    private String passwordNueva;

    /**
     * Carga los datos al abrir la vista. Por aislamiento, la lista de consultorios solo contiene el del
     * administrador conectado, y los usuarios son únicamente los de ese consultorio.
     */
    @PostConstruct
    public void cargar() {
        Consultorio consultorio = consultorioFacade.find(loginBean.getConsultorioActivo().getId());
        consultorios = Collections.singletonList(consultorio);
        usuarios = usuarioFacade.porConsultorio(consultorio);
        actualizarConsultoriosPublicos();
    }

    /**
     * Consultorios activos que aparecen en el portal público de reservas.
     */
    public void actualizarConsultoriosPublicos() {
        consultoriosPublicos = consultorioFacade.activos();
    }

    /**
     * Prepara el diálogo para crear un consultorio nuevo junto con su administrador.
     */
    public void nuevoConsultorio() {
        consultorioForm = new Consultorio();
        administradorNuevo = new Usuario();
        passwordAdministrador = null;
    }

    /**
     * Abre la edición solo si es el consultorio propio; ignora cualquier otro id manipulado desde el navegador.
     */
    public void editarConsultorio(Consultorio c) {
        if (loginBean.getConsultorioActivo().equals(c)) {
            consultorioForm = consultorioFacade.find(c.getId());
        }
    }

    /**
     * Guarda el consultorio: si es nuevo lo registra con su administrador; si existe, solo permite guardar el propio.
     */
    public void guardarConsultorio() {
        try {
            boolean nuevo = consultorioForm.getId() == null;
            if (nuevo) {
                consultorioFacade.registrar(consultorioForm, administradorNuevo, passwordAdministrador);
                Mensajes.info("Consultorio creado. Su administrador ya puede iniciar sesión.");
            } else if (loginBean.getConsultorioActivo().equals(consultorioForm)) {
                consultorioFacade.guardar(consultorioForm);
                Mensajes.info("Consultorio actualizado.");
            } else {
                throw new ReglaNegocioException("Selecciona tu consultorio.");
            }
            cargar();
            // Cierra el diálogo PrimeFaces solo cuando se guardó sin errores.
            RequestContext.getCurrentInstance().execute("PF('dlgConsultorio').hide()");
        } catch (Exception e) {
            Mensajes.error(e);
        } finally {
            // La contraseña se borra siempre del bean.
            passwordAdministrador = null;
        }
    }

    /**
     * Prepara el diálogo para un usuario nuevo, por defecto con rol NUTRIOLOGO y activo.
     */
    public void nuevoUsuario() {
        usuarioForm = new Usuario();
        usuarioForm.setRol(Rol.NUTRIOLOGO);
        usuarioForm.setActivo(true);
        passwordNueva = null;
    }

    /**
     * Carga el usuario a editar solo si pertenece al consultorio activo.
     */
    public void editarUsuario(Usuario u) {
        if (loginBean.getConsultorioActivo().equals(u.getConsultorio())) {
            usuarioForm = usuarioFacade.find(u.getId());
        }
        passwordNueva = null;
    }

    /**
     * Guarda un usuario. La contraseña es opcional al editar (vacía = no cambiarla); el EJB valida y aplica el hash.
     */
    public void guardarUsuario() {
        try {
            boolean nuevo = usuarioForm.getId() == null;
            usuarioFacade.guardarUsuario(usuarioForm, passwordNueva, loginBean.getConsultorioActivo());
            Mensajes.info(nuevo ? "Usuario creado." : "Usuario actualizado.");
            cargar();
            RequestContext.getCurrentInstance().execute("PF('dlgUsuario').hide()");
        } catch (Exception e) {
            Mensajes.error(e);
        } finally {
            passwordNueva = null;
        }
    }

    /**
     * Quita el bloqueo por intentos fallidos de inicio de sesión de un usuario del mismo consultorio.
     */
    public void desbloquearUsuario(Usuario u) {
        try {
            usuarioFacade.desbloquear(u.getId(), loginBean.getConsultorioActivo());
            Mensajes.info("Usuario desbloqueado.");
            cargar();
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    // Getters y setters para el binding de la vista.
    public List<Consultorio> getConsultorios() { return consultorios; }
    public List<Consultorio> getConsultoriosPublicos() { return consultoriosPublicos; }
    public List<Usuario> getUsuarios() { return usuarios; }
    public Consultorio getConsultorioForm() { return consultorioForm; }
    public void setConsultorioForm(Consultorio consultorioForm) { this.consultorioForm = consultorioForm; }
    public Usuario getUsuarioForm() { return usuarioForm; }
    public void setUsuarioForm(Usuario usuarioForm) { this.usuarioForm = usuarioForm; }
    public Usuario getAdministradorNuevo() { return administradorNuevo; }
    public String getPasswordAdministrador() { return passwordAdministrador; }
    public void setPasswordAdministrador(String passwordAdministrador) { this.passwordAdministrador = passwordAdministrador; }
    public String getPasswordNueva() { return passwordNueva; }
    public void setPasswordNueva(String passwordNueva) { this.passwordNueva = passwordNueva; }
}
