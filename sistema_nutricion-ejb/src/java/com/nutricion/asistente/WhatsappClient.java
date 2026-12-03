package com.nutricion.asistente;

import java.io.StringReader;
import java.net.URI;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.json.Json;
import javax.json.JsonArray;
import javax.json.JsonObject;
import javax.json.JsonReader;
import javax.ws.rs.client.Client;
import javax.ws.rs.client.ClientBuilder;
import javax.ws.rs.client.Entity;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

/**
 * Salida hacia WhatsApp Cloud API (Meta): único lugar que envía mensajes al paciente.
 * El texto libre solo se permite dentro de las 24 h posteriores al último mensaje del paciente, que es
 * nuestro caso porque siempre respondemos a un mensaje suyo.
 *
 * Envío de mensajes de texto libre por la API de WhatsApp Cloud (dentro de la ventana de 24 h del paciente). */
public final class WhatsappClient {

    private static final Logger LOG = Logger.getLogger(WhatsappClient.class.getName());

    // Solo métodos estáticos: no se instancia.
    private WhatsappClient() {
    }

    /** Envía con la configuración del dominio. Devuelve el id del mensaje, o null si no se pudo enviar. */
    public static String enviarTexto(String numero, String texto) {
        // Con nutricion.whatsapp.proveedor=twilio los mensajes salen por Twilio en lugar de la Cloud API de Meta.
        if (ConfiguracionAsistente.usaTwilio()) {
            return TwilioClient.enviarTexto(numero, texto);
        }
        if (!ConfiguracionAsistente.whatsappListo()) {
            LOG.warning("WhatsApp no está configurado; no se envió la respuesta.");
            return null;
        }
        return enviarTexto(ConfiguracionAsistente.endpointMensajes(), ConfiguracionAsistente.whatsapp("token"), numero, texto);
    }

    /**
     * Envía una plantilla aprobada en Meta (HU-33): fuera de la ventana de 24 h el texto libre no llega. {@code plantilla}
     * es el nombre aprobado en Meta (o el ContentSid HX… si el proveedor es Twilio) y {@code parametro} llena {{1}}.
     */
    public static String enviarPlantilla(String numero, String plantilla, String parametro) {
        if (ConfiguracionAsistente.usaTwilio()) {
            return TwilioClient.enviarPlantilla(numero, plantilla, parametro);
        }
        if (!ConfiguracionAsistente.whatsappListo()) {
            LOG.warning("WhatsApp no está configurado; no se envió la plantilla.");
            return null;
        }
        String idioma = ConfiguracionAsistente.whatsapp("idiomaPlantilla");
        return enviarPlantilla(ConfiguracionAsistente.endpointMensajes(), ConfiguracionAsistente.whatsapp("token"), numero,
                plantilla, idioma.isEmpty() ? "es_MX" : idioma, parametro);
    }

    /** Versión con endpoint explícito para plantillas; la usan las pruebas. */
    static String enviarPlantilla(URI endpoint, String token, String numero, String plantilla, String idioma, String parametro) {
        JsonObject mensaje = Json.createObjectBuilder()
                .add("messaging_product", "whatsapp")
                .add("recipient_type", "individual")
                .add("to", numero)
                .add("type", "template")
                .add("template", Json.createObjectBuilder()
                        .add("name", plantilla)
                        .add("language", Json.createObjectBuilder().add("code", idioma))
                        .add("components", Json.createArrayBuilder().add(Json.createObjectBuilder()
                                .add("type", "body")
                                .add("parameters", Json.createArrayBuilder().add(Json.createObjectBuilder()
                                        .add("type", "text").add("text", parametro))))))
                .build();
        return publicar(endpoint, token, mensaje);
    }

    /** Versión con endpoint explícito (permite probar contra un servidor falso sin tocar la configuración). */
    static String enviarTexto(URI endpoint, String token, String numero, String texto) {
        // Cuerpo que exige la API de WhatsApp: destinatario, tipo "text" y sin vista previa de enlaces.
        JsonObject mensaje = Json.createObjectBuilder()
                .add("messaging_product", "whatsapp")
                .add("recipient_type", "individual")
                .add("to", numero)
                .add("type", "text")
                .add("text", Json.createObjectBuilder().add("preview_url", false).add("body", texto))
                .build();
        return publicar(endpoint, token, mensaje);
    }

    /** POST a la Cloud API. Devuelve el id del mensaje creado, o null si Meta lo rechaza o no responde. */
    private static String publicar(URI endpoint, String token, JsonObject mensaje) {
        // Tiempos cortos: si Meta no responde no se deja colgado el hilo; el llamador deriva a una persona.
        Client cliente = ClientBuilder.newBuilder().connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS).property("jersey.config.client.followRedirects", false).build();
        try (Response respuesta = cliente.target(endpoint).request(MediaType.APPLICATION_JSON_TYPE)
                .header("Authorization", "Bearer " + token).post(Entity.json(mensaje.toString()))) {
            if (respuesta.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL || !respuesta.hasEntity()) {
                LOG.log(Level.WARNING, "WhatsApp rechazó el envío (HTTP {0}).", respuesta.getStatus());
                return null;
            }
            try (JsonReader json = Json.createReader(new StringReader(respuesta.readEntity(String.class)))) {
                JsonArray mensajes = json.readObject().getJsonArray("messages");
                // WhatsApp responde con el id del mensaje creado; sin id se trata como fallo (retorna null).
                String id = mensajes == null || mensajes.isEmpty() ? "" : mensajes.getJsonObject(0).getString("id", "");
                return id.isEmpty() ? null : id;
            }
        } catch (RuntimeException e) {
            // Errores de red o tiempo agotado: se registra solo el tipo (ni número ni texto) y se devuelve null.
            LOG.log(Level.WARNING, "Falló el envío por WhatsApp ({0}).", e.getClass().getSimpleName());
            return null;
        } finally {
            // El cliente HTTP se cierra siempre, haya éxito o error, para no fugar conexiones.
            cliente.close();
        }
    }
}
