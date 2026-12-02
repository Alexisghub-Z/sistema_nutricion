package com.nutricion.web.api;

import com.nutricion.asistente.ConfiguracionAsistente;
import com.nutricion.asistente.FirmaWebhook;
import com.nutricion.asistente.MensajeEntrante;
import com.nutricion.asistente.ParserWebhook;
import com.nutricion.servicios.AsistenteWhatsapp;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.ws.rs.Consumes;
import javax.ws.rs.GET;
import javax.ws.rs.HeaderParam;
import javax.ws.rs.POST;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

/**
 * Webhook de WhatsApp Cloud API: {@code GET/POST /api/whatsapp/webhook}.
 * Meta lo verifica con GET (token) y entrega los mensajes con POST firmado (HMAC-SHA256).
 * Sin token ni secreto configurados, o con una firma inválida, no se procesa nada.
 */
@Path("whatsapp/webhook")
@RequestScoped
public class WebhookWhatsapp {

    private static final Logger LOG = Logger.getLogger(WebhookWhatsapp.class.getName());
    /** Tope de tamaño del cuerpo (512 KB): protege la memoria contra peticiones gigantes. */
    private static final int MAXIMO_BYTES = 512 * 1024;

    @EJB
    private AsistenteWhatsapp asistente;

    /** Verificación que hace Meta al registrar el webhook: devuelve el desafío si el token coincide. */
    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public Response verificar(@QueryParam("hub.mode") String modo,
            @QueryParam("hub.verify_token") String token, @QueryParam("hub.challenge") String desafio) {
        // Se responde el "desafío" solo si: modo correcto, webhook configurado, token igual (tiempo constante)
        // y desafío con formato seguro (evita reflejar texto arbitrario en la respuesta).
        boolean valido = "subscribe".equals(modo) && ConfiguracionAsistente.webhookListo()
                && FirmaWebhook.tokenIgual(token, ConfiguracionAsistente.whatsapp("verifyToken"))
                && desafio != null && desafio.matches("[A-Za-z0-9_-]{1,100}");
        return valido ? Response.ok(desafio).build() : Response.status(Response.Status.FORBIDDEN).build();
    }

    /** Recibe los mensajes. Responde 200 enseguida; el asistente los atiende en segundo plano. */
    @POST
    @Consumes(MediaType.WILDCARD)
    public Response recibir(@HeaderParam("X-Hub-Signature-256") String firma, InputStream cuerpo) throws IOException {
        // Orden de defensas: 1) configurado, 2) tamaño, 3) firma HMAC auténtica, y solo entonces 4) se procesa.
        if (!ConfiguracionAsistente.webhookListo()) {
            LOG.warning("Llegó un mensaje al webhook de WhatsApp, pero falta verifyToken o appSecret.");
            return Response.status(Response.Status.FORBIDDEN).build();
        }
        byte[] bytes = leer(cuerpo);
        if (bytes == null) {
            return Response.status(Response.Status.REQUEST_ENTITY_TOO_LARGE).build();
        }
        if (!FirmaWebhook.valida(bytes, firma, ConfiguracionAsistente.whatsapp("appSecret"))) {
            LOG.warning("Se rechazó una petición al webhook de WhatsApp con firma inválida.");
            return Response.status(Response.Status.FORBIDDEN).build();
        }
        String numeroId = ConfiguracionAsistente.whatsapp("numeroId");
        for (MensajeEntrante mensaje : ParserWebhook.parsear(new String(bytes, StandardCharsets.UTF_8))) {
            // Solo se atienden los mensajes dirigidos al número de este consultorio.
            if (!numeroId.isEmpty() && numeroId.equals(mensaje.getPhoneNumberId())) {
                asistente.procesar(mensaje); // asíncrono: aquí solo se encola y se responde 200 a Meta
            }
        }
        return Response.ok().build();
    }

    /** Lee el cuerpo completo, o devuelve null si supera el límite. */
    private static byte[] leer(InputStream entrada) throws IOException {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = entrada.read(buffer)) > 0) {
            salida.write(buffer, 0, n);
            if (salida.size() > MAXIMO_BYTES) {
                return null;
            }
        }
        return salida.toByteArray();
    }
}
