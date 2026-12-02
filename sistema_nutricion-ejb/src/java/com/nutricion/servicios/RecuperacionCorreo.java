package com.nutricion.servicios;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.logging.Logger;
import javax.ejb.Asynchronous;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import javax.naming.InitialContext;
import javax.naming.NamingException;

/**
 * Envía los correos de recuperación de contraseña y el aviso de "tu contraseña cambió".
 * <p>
 * {@code @Asynchronous}: el envío corre en segundo plano, así la página responde de inmediato y además
 * tarda lo mismo exista o no el correo (no revela qué cuentas existen).
 * {@code NOT_SUPPORTED}: este bean no abre transacción propia; el token se guarda en la transacción de
 * {@link UsuarioFacade} y el envío SMTP queda fuera de ella (un correo no se puede "deshacer").
 * El servidor SMTP se configura en Payara como recurso JavaMail (JNDI); no hay credenciales en el código.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class RecuperacionCorreo {

    private static final Logger LOG = Logger.getLogger(RecuperacionCorreo.class.getName());

    @EJB
    private UsuarioFacade usuarioFacade;

    @Asynchronous
    /**
     * Atiende la solicitud de "olvidé mi contraseña". Valida el formato del correo, pide a UsuarioFacade un
     * token y, si lo hay, envía el enlace. Ante cualquier falla solo registra el tipo de error en el log
     * (sin el correo ni el token) y nunca informa al visitante si la cuenta existe.
     */
    public void solicitar(String correo) {
        if (correo == null) return;
        String destinatario = correo.trim().toLowerCase(Locale.ROOT);
        if (destinatario.length() > 120 || !destinatario.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) return;
        try {
            // Sin una URL base segura configurada no se envía nada (evita enlaces hacia hosts no confiables).
            String base = urlBase();
            if (base == null) return;
            Session sesion = sesionCorreo();
            String token = usuarioFacade.emitirEnlaceRecuperacion(destinatario);
            if (token != null) {
                // El token va después de # (fragmento): el navegador no lo envía al servidor en la petición ni queda en logs de acceso.
                enviar(sesion, destinatario, "Recupera tu acceso a NutriVida",
                        "Abre este enlace para cambiar tu contraseña:\n\n"
                        + base + "/restablecer.xhtml#codigo=" + token
                        + "\n\nEl enlace caduca en " + UsuarioFacade.MINUTOS_RECUPERACION
                        + " minutos y admite un cambio de contraseña. Si no solicitaste el cambio, omite este correo.");
            }
        } catch (NamingException | MessagingException | RuntimeException e) {
            LOG.warning("No se pudo enviar el correo de recuperación (" + e.getClass().getSimpleName() + ").");
        }
    }

    @Asynchronous
    /** Avisa al usuario que su contraseña cambió, para que detecte un cambio que no hizo. */
    public void notificarCambio(String destinatario) {
        try {
            enviar(sesionCorreo(), destinatario, "Cambió tu contraseña de NutriVida",
                    "Tu contraseña se actualizó. Si no realizaste este cambio, contacta al administrador de tu consultorio.");
        } catch (NamingException | MessagingException | RuntimeException e) {
            LOG.warning("No se pudo enviar el aviso de cambio de contraseña (" + e.getClass().getSimpleName() + ").");
        }
    }

    /** Busca por JNDI la sesión de correo configurada en el servidor (por defecto mail/nutricion). */
    private Session sesionCorreo() throws NamingException {
        return InitialContext.doLookup(System.getProperty("nutricion.recuperacion.recursoCorreo", "mail/nutricion"));
    }

    /** Arma y envía un correo de texto en UTF-8 (para acentos y ñ); el remitente lo toma de la configuración de la sesión. */
    private void enviar(Session sesion, String destinatario, String asunto, String cuerpo) throws MessagingException {
        MimeMessage mensaje = new MimeMessage(sesion);
        mensaje.setFrom();
        mensaje.setRecipient(Message.RecipientType.TO, new InternetAddress(destinatario, true));
        mensaje.setSubject(asunto, StandardCharsets.UTF_8.name());
        mensaje.setText(cuerpo, StandardCharsets.UTF_8.name());
        Transport.send(mensaje);
    }

    /**
     * Lee la URL pública del sistema de una propiedad del servidor y la valida: debe tener host, sin usuario,
     * consulta ni fragmento, y usar HTTPS (se permite HTTP solo en localhost para pruebas). Devuelve null si no es segura.
     */
    private String urlBase() {
        String valor = System.getProperty("nutricion.recuperacion.urlBase", "").trim();
        if (valor.isEmpty()) return null;
        URI uri = URI.create(valor);
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null) {
            return null;
        }
        boolean loopback = "localhost".equalsIgnoreCase(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
        if (!"https".equalsIgnoreCase(uri.getScheme()) && !(loopback && "http".equalsIgnoreCase(uri.getScheme()))) {
            return null;
        }
        return valor.replaceFirst("/+$", "");
    }
}
