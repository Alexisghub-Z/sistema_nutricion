package com.nutricion.web.beans;

import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.Rol;
import com.nutricion.entidades.Usuario;
import com.nutricion.servicios.UsuarioFacade;
import com.nutricion.util.ReglaNegocioException;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import javax.ejb.EJB;
import javax.enterprise.context.SessionScoped;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.inject.Named;
import javax.servlet.http.HttpServletRequest;

/**
 * Bean de sesión (SessionScoped): guarda al usuario conectado mientras dure la sesión HTTP.
 * Además de la propia instancia, el id de usuario, rol y consultorio se guardan como atributos de la sesión
 * con claves públicas para que el FiltroAcceso y los servlets (que no son beans JSF) puedan leerlos.
 * Casi toda la aplicación pregunta aquí el rol y el consultorio activo para filtrar datos.
 */
@Named
@SessionScoped
public class LoginBean implements Serializable {

    private static final long serialVersionUID = 1L;
    // Nombres de los atributos de sesión compartidos con FiltroAcceso y los servlets.
    public static final String ATRIBUTO_USUARIO = "usuarioConectado";
    public static final String ATRIBUTO_ROL = "rolConectado";
    public static final String ATRIBUTO_CONSULTORIO = "consultorioConectado";
    public static final String ATRIBUTO_ULTIMA_ACTIVIDAD = "ultimaActividad";
    // Revisión de credencial: número que cambia cuando se cambia la contraseña; permite cerrar las demás sesiones abiertas.
    public static final String ATRIBUTO_REVISION_CREDENCIAL = "revisionCredencialConectada";

    @EJB
    private UsuarioFacade usuarioFacade;

    private String email;
    private String password;
    private Usuario usuario;

    /**
     * Inicio de sesión. Devuelve la regla de navegación JSF: null = quedarse en la página mostrando el error;
     * una cadena con faces-redirect = ir a otra vista.
     */
    public String entrar() {
        try {
            // El EJB verifica correo y contraseña (hash) y puede lanzar ReglaNegocioException por ejemplo si hay bloqueo por intentos fallidos.
            Usuario u = usuarioFacade.autenticar(email, password);
            // La contraseña no se conserva en el bean después de usarla.
            password = null;
            if (u == null) {
                // Mensaje genérico: no se dice si falló el correo o la contraseña, para no dar pistas a un atacante.
                Mensajes.error("Correo o contraseña incorrectos.");
                return null;
            }
            ExternalContext ec = FacesContext.getCurrentInstance().getExternalContext();
            // Cambiar el id de sesión tras autenticar evita la "fijación de sesión" (que alguien use un id conocido de antemano).
            // Cambia el id de sesión al iniciar sesión (evita fijación de sesión).
            ((HttpServletRequest) ec.getRequest()).changeSessionId();
            usuario = u;
            // Se guardan datos básicos en la sesión para que el filtro de acceso valide cada petición sin consultar la base.
            ec.getSessionMap().put(ATRIBUTO_USUARIO, u.getId());
            ec.getSessionMap().put(ATRIBUTO_ROL, u.getRol());
            ec.getSessionMap().put(ATRIBUTO_CONSULTORIO, u.getConsultorio().getId());
            // Marca de actividad para expirar la sesión por inactividad.
            ec.getSessionMap().put(ATRIBUTO_ULTIMA_ACTIVIDAD, System.currentTimeMillis());
            ec.getSessionMap().put(ATRIBUTO_REVISION_CREDENCIAL, u.getRevisionCredencial());
            // Recepción entra a la agenda; los demás roles al dashboard.
            return (isRecepcion() ? "/vistas/agenda/agenda" : "/vistas/dashboard") + "?faces-redirect=true";
        } catch (ReglaNegocioException e) {
            password = null;
            Mensajes.error(e);
            return null;
        }
    }

    /**
     * Cierra sesión: invalida la sesión completa (borra bean y atributos) y vuelve a la pantalla de acceso.
     */
    public String salir() {
        FacesContext.getCurrentInstance().getExternalContext().invalidateSession();
        return "/acceso?faces-redirect=true";
    }

    // Métodos usados en las vistas (rendered="#{loginBean.admin}", etc.) para mostrar u ocultar opciones por rol.
    public boolean isConectado() {
        return usuario != null;
    }

    public boolean isAdmin() {
        return usuario != null && usuario.getRol() == Rol.ADMIN;
    }

    public boolean isNutriologo() {
        return usuario != null && usuario.getRol() == Rol.NUTRIOLOGO;
    }

    public boolean isRecepcion() {
        return usuario != null && usuario.getRol() == Rol.RECEPCION;
    }

    /** Solo ADMIN y NUTRIOLOGO pueden consultar/editar expedientes clínicos e ingresos. */
    public boolean isPuedeVerExpedientes() {
        return isAdmin() || isNutriologo();
    }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public Usuario getUsuario() { return usuario; }
    // El consultorio activo es el del usuario; es la base del aislamiento de datos entre consultorios.
    public Consultorio getConsultorioActivo() { return usuario == null ? null : usuario.getConsultorio(); }
}
