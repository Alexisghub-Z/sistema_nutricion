package com.nutricion.web.beans;

import com.nutricion.servicios.RecuperacionCorreo;
import com.nutricion.servicios.UsuarioFacade;
import com.nutricion.util.ReglaNegocioException;
import com.nutricion.web.util.Mensajes;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.faces.context.FacesContext;
import javax.inject.Named;

/**
 * Bean de la pantalla de recuperación de contraseña (olvidé mi contraseña / restablecer).
 * Es RequestScoped porque cada paso es una petición independiente; el código de recuperación
 * llega por correo y se escribe en la pantalla de restablecer.
 */
@Named
@RequestScoped
public class RecuperacionBean {

    // Clave de sesión donde se guarda el instante de la última solicitud (límite de frecuencia).
    private static final String ULTIMA_SOLICITUD = "solicitudRecuperacion";

    @EJB
    private RecuperacionCorreo recuperacionCorreo;
    @EJB
    private UsuarioFacade usuarioFacade;

    private String correo;
    private String codigo;
    private String password;
    private String confirmacion;
    private boolean restablecida;

    /**
     * Paso 1: el usuario escribe su correo y pide el enlace. Para evitar abusar del envío de correos,
     * solo se procesa una solicitud cada 10 segundos por sesión. El mensaje es siempre el mismo
     * (exista o no la cuenta) para no revelar qué correos están registrados (enumeración de usuarios).
     */
    public void solicitar() {
        Map<String, Object> sesion = FacesContext.getCurrentInstance().getExternalContext().getSessionMap();
        Long anterior = (Long) sesion.get(ULTIMA_SOLICITUD);
        long ahora = System.currentTimeMillis();
        // Si nunca solicitó o ya pasaron 10 s, se procesa; si no, se ignora en silencio pero se responde igual.
        if (anterior == null || ahora - anterior >= 10_000L) {
            sesion.put(ULTIMA_SOLICITUD, ahora);
            recuperacionCorreo.solicitar(correo);
        }
        Mensajes.info("Si la cuenta admite recuperación, recibirás un enlace en tu correo.");
        correo = null;
    }

    /**
     * Paso 2: con el código recibido y la nueva contraseña, cambia la contraseña.
     * La validación (código vigente, contraseñas iguales y seguras) la hace el EJB UsuarioFacade.
     */
    public void restablecer() {
        try {
            String destinatario = usuarioFacade.restablecerPassword(codigo, password, confirmacion);
            restablecida = true;
            codigo = null;
            // Se avisa por correo que la contraseña cambió, como alerta de seguridad.
            recuperacionCorreo.notificarCambio(destinatario);
        } catch (ReglaNegocioException e) {
            Mensajes.error(e);
        } finally {
            // Pase lo que pase se borran las contraseñas del bean para que no queden en memoria ni se vuelvan a pintar.
            password = null;
            confirmacion = null;
        }
    }

    // Getters y setters de los campos del formulario.
    public String getCorreo() { return correo; }
    public void setCorreo(String correo) { this.correo = correo; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getConfirmacion() { return confirmacion; }
    public void setConfirmacion(String confirmacion) { this.confirmacion = confirmacion; }
    public boolean isRestablecida() { return restablecida; }
}
