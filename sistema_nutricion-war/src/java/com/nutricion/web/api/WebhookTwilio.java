package com.nutricion.web.api;

import com.nutricion.asistente.ConfiguracionAsistente;
import com.nutricion.asistente.MensajeEntrante;
import com.nutricion.asistente.ParserWebhook;
import com.nutricion.asistente.TwilioClient;
import com.nutricion.servicios.AsistenteWhatsapp;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.ws.rs.Consumes;
import javax.ws.rs.HeaderParam;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.MultivaluedMap;
import javax.ws.rs.core.Response;

/**
 * Webhook de WhatsApp cuando el proveedor es Twilio: POST /api/whatsapp/twilio.
 *
 * Twilio manda cada mensaje como formulario (From, To, Body, MessageSid, ProfileName…) y firma la petición en
 * la cabecera X-Twilio-Signature. Este endpoint valida la firma, convierte el formulario al mismo
 * MensajeEntrante que produce el webhook de Meta y lo entrega al MISMO asistente (AsistenteWhatsapp), así que
 * las reglas, la IA, la agenda por WhatsApp y la bandeja funcionan igual con los dos proveedores.
 */
@Path("whatsapp/twilio")
@RequestScoped
public class WebhookTwilio {

    private static final Logger LOG = Logger.getLogger(WebhookTwilio.class.getName());
    /** Respuesta TwiML vacía: le dice a Twilio "recibido, no contestes nada aquí" (la respuesta sale por la API). */
    private static final String TWIML_VACIO = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Response></Response>";

    @EJB
    private AsistenteWhatsapp asistente;

    @POST
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    @Produces(MediaType.TEXT_XML)
    public Response recibir(@HeaderParam("X-Twilio-Signature") String firma, MultivaluedMap<String, String> formulario) {
        if (!ConfiguracionAsistente.webhookTwilioListo()) {
            LOG.warning("Llegó un mensaje al webhook de Twilio, pero falta el proveedor, el token o la URL pública.");
            return Response.status(Response.Status.FORBIDDEN).build();
        }
        // La firma se calcula sobre la URL pública registrada en Twilio (la del túnel), no la de localhost.
        if (!TwilioClient.firmaValida(ConfiguracionAsistente.whatsapp("webhookUrl"), formulario, firma,
                ConfiguracionAsistente.whatsapp("twilioToken"))) {
            LOG.warning("Se rechazó una petición al webhook de Twilio con firma inválida.");
            return Response.status(Response.Status.FORBIDDEN).build();
        }
        String para = TwilioClient.digitos(formulario.getFirst("To"));
        String desde = TwilioClient.digitos(formulario.getFirst("From"));
        String texto = formulario.getFirst("Body");
        String id = formulario.getFirst("MessageSid");
        // Solo se atienden mensajes de texto dirigidos a nuestro número; lo demás se confirma y se ignora.
        if (para.equals(TwilioClient.digitos(ConfiguracionAsistente.whatsapp("twilioNumero")))
                && !desde.isEmpty() && id != null && !id.isEmpty() && texto != null && !texto.trim().isEmpty()) {
            // Mismos topes que el webhook de Meta: texto hasta 1000 caracteres y nombre hasta 120.
            String limpio = texto.trim();
            if (limpio.length() > ParserWebhook.LONGITUD_MAXIMA_TEXTO) {
                limpio = limpio.substring(0, ParserWebhook.LONGITUD_MAXIMA_TEXTO);
            }
            String nombre = formulario.getFirst("ProfileName");
            nombre = nombre == null ? "" : nombre.length() > 120 ? nombre.substring(0, 120) : nombre;
            asistente.procesar(new MensajeEntrante(para, desde, nombre, id, limpio));
        }
        return Response.ok(TWIML_VACIO).build();
    }
}
