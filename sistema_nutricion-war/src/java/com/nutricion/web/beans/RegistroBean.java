package com.nutricion.web.beans;

import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.Usuario;
import com.nutricion.servicios.ConsultorioFacade;
import com.nutricion.util.ReglaNegocioException;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.util.Map;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Named;

/**
 * Registro público de un consultorio con su primera cuenta de administración (HU-01).
 * El alta crea el consultorio y el administrador en la misma transacción; los datos quedan aislados
 * de los demás consultorios (HU-05).
 */
@Named
@ViewScoped
public class RegistroBean implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOG = Logger.getLogger(RegistroBean.class.getName());
    private static final String ULTIMO_REGISTRO = "ultimoRegistroConsultorio";
    /** Espera mínima entre dos altas desde la misma sesión del navegador. */
    private static final long ESPERA_MS = 60_000L;

    @EJB
    private ConsultorioFacade consultorioFacade;

    private Consultorio consultorio = new Consultorio();
    private String nombreAdministrador;
    private String correoAdministrador;
    private String password;
    private String confirmacion;
    /** Campo trampa: las personas no lo ven; si llega con texto, se descarta la solicitud. */
    private String sitioWeb;
    private Consultorio registrado;

    /** El registro público se puede desactivar con la propiedad JVM nutricion.registro.publico=false. */
    public boolean isHabilitado() {
        return !"false".equalsIgnoreCase(System.getProperty("nutricion.registro.publico", "true").trim());
    }

    public void registrar() {
        try {
            if (!isHabilitado()) {
                throw new ReglaNegocioException("El registro público de consultorios no está disponible.");
            }
            if (sitioWeb != null && !sitioWeb.trim().isEmpty()) {
                LOG.warning("Se descartó un registro de consultorio con el campo trampa lleno.");
                throw new ReglaNegocioException("No se pudo completar el registro.");
            }
            Map<String, Object> sesion = FacesContext.getCurrentInstance().getExternalContext().getSessionMap();
            Long anterior = (Long) sesion.get(ULTIMO_REGISTRO);
            long ahora = System.currentTimeMillis();
            if (anterior != null && ahora - anterior < ESPERA_MS) {
                throw new ReglaNegocioException("Espera un minuto antes de registrar otro consultorio.");
            }
            if (password == null || !password.equals(confirmacion)) {
                throw new ReglaNegocioException("La confirmación no coincide con la contraseña.");
            }
            if (nombreAdministrador == null || nombreAdministrador.trim().isEmpty()) {
                throw new ReglaNegocioException("Escribe el nombre de la persona administradora.");
            }
            Usuario administrador = new Usuario();
            administrador.setNombre(nombreAdministrador.trim());
            administrador.setEmail(correoAdministrador);
            consultorio.setActivo(true);
            registrado = consultorioFacade.registrar(consultorio, administrador, password);
            sesion.put(ULTIMO_REGISTRO, ahora);
        } catch (RuntimeException e) {
            // La transacción se revirtió: el formulario conserva los datos como consultorio nuevo.
            consultorio.setId(null);
            Mensajes.error(e);
        } finally {
            password = null;
            confirmacion = null;
        }
    }

    public Consultorio getConsultorio() { return consultorio; }
    public String getNombreAdministrador() { return nombreAdministrador; }
    public void setNombreAdministrador(String nombreAdministrador) { this.nombreAdministrador = nombreAdministrador; }
    public String getCorreoAdministrador() { return correoAdministrador; }
    public void setCorreoAdministrador(String correoAdministrador) { this.correoAdministrador = correoAdministrador; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getConfirmacion() { return confirmacion; }
    public void setConfirmacion(String confirmacion) { this.confirmacion = confirmacion; }
    public String getSitioWeb() { return sitioWeb; }
    public void setSitioWeb(String sitioWeb) { this.sitioWeb = sitioWeb; }
    public Consultorio getRegistrado() { return registrado; }
}
