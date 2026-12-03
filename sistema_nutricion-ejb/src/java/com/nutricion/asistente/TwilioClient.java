package com.nutricion.asistente;

import java.io.StringReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.json.Json;
import javax.json.JsonReader;
import javax.ws.rs.client.Client;
import javax.ws.rs.client.ClientBuilder;
import javax.ws.rs.client.Entity;
import javax.ws.rs.core.Form;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

/**
 * Proveedor alternativo de WhatsApp: Twilio (el mismo que usa paulnutriologo).
 *
 * Se activa con la propiedad {@code nutricion.whatsapp.proveedor=twilio}. Hace dos cosas:
 *  1. Enviar texto con la API REST de Twilio (POST de formulario a Messages.json, autenticación básica SID:token).
 *  2. Validar la firma {@code X-Twilio-Signature} de los mensajes que Twilio manda al webhook, para que nadie más
 *     pueda hacerse pasar por Twilio.
 *
 * Los números viajan como {@code whatsapp:+5219511234567}; dentro del sistema se guardan solo los dígitos,
 * igual que con Meta, para que la búsqueda del paciente por teléfono funcione con ambos proveedores.
 */
public final class TwilioClient {

    private static final Logger LOG = Logger.getLogger(TwilioClient.class.getName());
    private static final String BASE = "https://api.twilio.com";

    // Clase de utilidades estáticas: no se instancia.
    private TwilioClient() {
    }

    /** true si están el SID de la cuenta, su token y el número remitente de Twilio. */
    public static boolean listo() {
        return ConfiguracionAsistente.whatsapp("twilioSid").matches("AC[0-9a-fA-F]{32}")
                && !ConfiguracionAsistente.whatsapp("twilioToken").isEmpty()
                && !digitos(ConfiguracionAsistente.whatsapp("twilioNumero")).isEmpty();
    }

    /** Envía con la configuración del dominio. Devuelve el SID del mensaje o null si no se pudo enviar. */
    public static String enviarTexto(String numero, String texto) {
        URI endpoint = endpointCuenta();
        if (endpoint == null) {
            return null;
        }
        return enviarTexto(endpoint, ConfiguracionAsistente.whatsapp("twilioSid"), ConfiguracionAsistente.whatsapp("twilioToken"),
                ConfiguracionAsistente.whatsapp("twilioNumero"), numero, texto);
    }

    /**
     * Envía una plantilla aprobada de Twilio (ContentSid HX…), necesaria fuera de la ventana de 24 h.
     * {@code parametro} rellena la variable {{1}} de la plantilla.
     */
    public static String enviarPlantilla(String numero, String contentSid, String parametro) {
        URI endpoint = endpointCuenta();
        if (endpoint == null) {
            return null;
        }
        return enviarPlantilla(endpoint, ConfiguracionAsistente.whatsapp("twilioSid"), ConfiguracionAsistente.whatsapp("twilioToken"),
                ConfiguracionAsistente.whatsapp("twilioNumero"), numero, contentSid, parametro);
    }

    /** URL de Messages.json de la cuenta configurada, o null si Twilio no está listo o la URL base no es segura. */
    private static URI endpointCuenta() {
        if (!listo()) {
            LOG.warning("Twilio no está configurado; no se envió el mensaje.");
            return null;
        }
        String sid = ConfiguracionAsistente.whatsapp("twilioSid");
        String base = ConfiguracionAsistente.whatsapp("baseUrl");
        URI raiz = ConfiguracionAsistente.urlSegura(base.isEmpty() ? BASE : base);
        if (raiz == null) {
            return null;
        }
        return URI.create(raiz.toString().replaceAll("/+$", "") + "/2010-04-01/Accounts/" + sid + "/Messages.json");
    }

    /** Versión con todos los datos explícitos; la usan las pruebas con un servidor HTTP local. */
    static String enviarTexto(URI endpoint, String sid, String token, String remitente, String numero, String texto) {
        String destino = digitos(numero);
        if (destino.isEmpty()) {
            return null;
        }
        Form formulario = new Form()
                .param("From", "whatsapp:+" + digitos(remitente))
                .param("To", "whatsapp:+" + destino)
                .param("Body", texto);
        return publicar(endpoint, sid, token, formulario);
    }

    /** Plantilla aprobada: Twilio la identifica por ContentSid y rellena sus variables con ContentVariables (JSON). */
    static String enviarPlantilla(URI endpoint, String sid, String token, String remitente, String numero, String contentSid,
            String parametro) {
        String destino = digitos(numero);
        if (destino.isEmpty()) {
            return null;
        }
        Form formulario = new Form()
                .param("From", "whatsapp:+" + digitos(remitente))
                .param("To", "whatsapp:+" + destino)
                .param("ContentSid", contentSid)
                .param("ContentVariables", Json.createObjectBuilder().add("1", parametro).build().toString());
        return publicar(endpoint, sid, token, formulario);
    }

    /** POST de formulario a Messages.json. Devuelve el SID del mensaje creado, o null si Twilio no lo acepta. */
    private static String publicar(URI endpoint, String sid, String token, Form formulario) {
        String credencial = Base64.getEncoder().encodeToString((sid + ":" + token).getBytes(StandardCharsets.UTF_8));
        Client cliente = ClientBuilder.newBuilder().connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS).property("jersey.config.client.followRedirects", false).build();
        try (Response respuesta = cliente.target(endpoint).request(MediaType.APPLICATION_JSON_TYPE)
                .header("Authorization", "Basic " + credencial)
                .post(Entity.entity(formulario, MediaType.APPLICATION_FORM_URLENCODED_TYPE))) {
            // Twilio responde 201 Created con el JSON del mensaje; cualquier otro código es un rechazo.
            if (respuesta.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL || !respuesta.hasEntity()) {
                LOG.log(Level.WARNING, "Twilio rechazó el envío (HTTP {0}).", respuesta.getStatus());
                return null;
            }
            try (JsonReader json = Json.createReader(new StringReader(respuesta.readEntity(String.class)))) {
                String id = json.readObject().getString("sid", "");
                return id.isEmpty() ? null : id;
            }
        } catch (RuntimeException e) {
            // No se registra el texto ni el número: solo el tipo de error.
            LOG.log(Level.WARNING, "Falló el envío por Twilio ({0}).", e.getClass().getSimpleName());
            return null;
        } finally {
            cliente.close();
        }
    }

    /**
     * Valida la cabecera X-Twilio-Signature. Twilio firma con HMAC-SHA1 (clave = token de la cuenta) la URL pública
     * exacta del webhook seguida de cada parámetro del formulario ordenado por nombre (nombre + valor, sin separadores),
     * y la manda en Base64. Si cualquier dato falta, se rechaza (falla cerrada).
     */
    public static boolean firmaValida(String url, Map<String, List<String>> parametros, String firma, String token) {
        if (url == null || url.isEmpty() || parametros == null || firma == null || token == null || token.isEmpty()) {
            return false;
        }
        try {
            StringBuilder datos = new StringBuilder(url);
            List<String> nombres = new ArrayList<>(parametros.keySet());
            Collections.sort(nombres);
            for (String nombre : nombres) {
                List<String> valores = new ArrayList<>(parametros.get(nombre));
                Collections.sort(valores);
                for (String valor : valores) {
                    datos.append(nombre).append(valor);
                }
            }
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(token.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
            String esperada = Base64.getEncoder().encodeToString(mac.doFinal(datos.toString().getBytes(StandardCharsets.UTF_8)));
            // Comparación en tiempo constante, igual que con la firma de Meta.
            return MessageDigest.isEqual(esperada.getBytes(StandardCharsets.UTF_8), firma.trim().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }

    /** Deja solo los dígitos: "whatsapp:+52 951…" → "52951…". */
    public static String digitos(String numero) {
        return numero == null ? "" : numero.replaceAll("[^0-9]", "");
    }
}
