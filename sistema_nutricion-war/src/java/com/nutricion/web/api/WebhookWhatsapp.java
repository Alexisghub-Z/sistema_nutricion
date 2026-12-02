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
// Ruta completa: /api (ApiRest) + whatsapp/webhook. Es RequestScoped: se crea una instancia por petición de Meta.
@Path("whatsapp/webhook")
@RequestScoped
public class WebhookWhatsapp {

    private static final Logger LOG = Logger.getLogger(WebhookWhatsapp.class.getName());
    /** Tope de tamaño del cuerpo (512 KB): protege la memoria contra peticiones gigantes. */
    private static final int MAXIMO_BYTES = 512 * 1024;

    // EJB que contiene la lógica del asistente; este recurso REST solo valida la petición y se la entrega.
    @EJB
    private AsistenteWhatsapp asistente;

    /** Verificación que hace Meta al registrar el webhook: devuelve el desafío si el token coincide. */
    // GET: Meta lo llama una sola vez al registrar el webhook en su panel para comprobar que el servidor es nuestro.
    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public Response verificar(@QueryParam("hub.mode") String modo,
            @QueryParam("hub.verify_token") String token, @QueryParam("hub.challenge") String desafio) {
        // Se compara el token con tiempo constante (FirmaWebhook.tokenIgual) para que no se pueda adivinar midiendo tiempos de respuesta.
        // Se responde el "desafío" solo si: modo correcto, webhook configurado, token igual (tiempo constante)
        // y desafío con formato seguro (evita reflejar texto arbitrario en la respuesta).
        boolean valido = "subscribe".equals(modo) && ConfiguracionAsistente.webhookListo()
                && FirmaWebhook.tokenIgual(token, ConfiguracionAsistente.whatsapp("verifyToken"))
                && desafio != null && desafio.matches("[A-Za-z0-9_-]{1,100}");
        return valido ? Response.ok(desafio).build() : Response.status(Response.Status.FORBIDDEN).build();
    }

    /** Recibe los mensajes. Responde 200 enseguida; el asistente los atiende en segundo plano. */
    // POST: Meta envía aquí cada mensaje entrante. Se acepta cualquier tipo de contenido porque se valida a mano.
    @POST
    @Consumes(MediaType.WILDCARD)
    public Response recibir(@HeaderParam("X-Hub-Signature-256") String firma, InputStream cuerpo) throws IOException {
        // La firma HMAC-SHA256 se calcula sobre los bytes crudos del cuerpo, por eso se leen primero como bytes y no como texto.
        // Orden de defensas: 1) configurado, 2) tamaño, 3) firma HMAC auténtica, y solo entonces 4) se procesa.
        if (!ConfiguracionAsistente.webhookListo()) {
            LOG.warning("Llegó un mensaje al webhook de WhatsApp, pero falta verifyToken o appSecret.");
            return Response.status(Response.Status.FORBIDDEN).build();
        }
        byte[] bytes = leer(cuerpo);
        // leer devuelve null cuando el cuerpo excede el límite: se responde 413 (demasiado grande).
        if (bytes == null) {
            return Response.status(Response.Status.REQUEST_ENTITY_TOO_LARGE).build();
        }
        // Compara la firma de la cabecera X-Hub-Signature-256 con la calculada con el secreto de la app; así solo Meta puede enviar mensajes válidos.
        if (!FirmaWebhook.valida(bytes, firma, ConfiguracionAsistente.whatsapp("appSecret"))) {
            LOG.warning("Se rechazó una petición al webhook de WhatsApp con firma inválida.");
            return Response.status(Response.Status.FORBIDDEN).build();
        }
        String numeroId = ConfiguracionAsistente.whatsapp("numeroId");
        // Un mismo POST puede traer varios mensajes; ParserWebhook los convierte en objetos MensajeEntrante.
        for (MensajeEntrante mensaje : ParserWebhook.parsear(new String(bytes, StandardCharsets.UTF_8))) {
            // Solo se atienden los mensajes dirigidos al número de este consultorio.
            if (!numeroId.isEmpty() && numeroId.equals(mensaje.getPhoneNumberId())) {
                asistente.procesar(mensaje); // asíncrono: aquí solo se encola y se responde 200 a Meta
            }
        }
        // Siempre 200 si la firma fue válida: si respondiéramos lento o con error, Meta reintentaría el envío.
        return Response.ok().build();
    }

    /** Lee el cuerpo completo, o devuelve null si supera el límite. */
    // Lee el cuerpo por bloques de 8 KB y corta en cuanto pasa el máximo, sin esperar a recibirlo completo.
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
