package com.nutricion.asistente;

import com.nutricion.entidades.MotivoDerivacion;
import java.io.StringReader;
import java.net.URI;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.json.Json;
import javax.json.JsonArray;
import javax.json.JsonArrayBuilder;
import javax.json.JsonException;
import javax.json.JsonNumber;
import javax.json.JsonObject;
import javax.json.JsonReader;
import javax.json.JsonValue;
import javax.ws.rs.client.Client;
import javax.ws.rs.client.ClientBuilder;
import javax.ws.rs.client.Entity;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

/**
 * Cliente de un endpoint de chat compatible con OpenAI ({@code /v1/chat/completions}).
 * Se le pide una respuesta en JSON con respuesta, derivar, motivo y confianza.
 */
public final class IaClient implements ProveedorIa, ProveedorJson {

    private static final Logger LOG = Logger.getLogger(IaClient.class.getName());
    private static final int RESPUESTA_MAXIMA = 600;

    private final URI endpoint;
    private final String apiKey;
    private final String modelo;

    public IaClient(URI endpoint, String apiKey, String modelo) {
        this.endpoint = endpoint;
        this.apiKey = apiKey;
        this.modelo = modelo;
    }

    /** Cliente con la configuración del dominio, o null si falta algo. */
    public static IaClient configurado() {
        return ConfiguracionAsistente.iaConfigurada()
                ? new IaClient(ConfiguracionAsistente.endpointIa(), ConfiguracionAsistente.ia("apiKey"),
                        ConfiguracionAsistente.ia("modelo"))
                : null;
    }

    @Override
    public RespuestaIa consultar(String sistema, List<TurnoConversacion> historial) throws IaNoDisponibleException {
        JsonArrayBuilder mensajes = Json.createArrayBuilder()
                .add(Json.createObjectBuilder().add("role", "system").add("content", sistema));
        for (TurnoConversacion t : historial) {
            mensajes.add(Json.createObjectBuilder()
                    .add("role", t.isDelPaciente() ? "user" : "assistant").add("content", t.getTexto()));
        }
        RespuestaIa r = interpretar(solicitar(mensajes, 0.3, 400, 20));
        if (r == null) {
            throw new IaNoDisponibleException("La IA no devolvió el formato esperado");
        }
        return r;
    }

    @Override
    public String completar(String sistema, String usuario, int maxTokens, int segundosLectura)
            throws IaNoDisponibleException {
        JsonArrayBuilder mensajes = Json.createArrayBuilder()
                .add(Json.createObjectBuilder().add("role", "system").add("content", sistema))
                .add(Json.createObjectBuilder().add("role", "user").add("content", usuario));
        return solicitar(mensajes, 0.4, maxTokens, segundosLectura);
    }

    /** Llamada común: pide un objeto JSON y devuelve el texto de la primera respuesta. */
    private String solicitar(JsonArrayBuilder mensajes, double temperatura, int maxTokens, int segundosLectura)
            throws IaNoDisponibleException {
        JsonObject peticion = Json.createObjectBuilder()
                .add("model", modelo)
                .add("temperature", temperatura)
                .add("max_tokens", maxTokens)
                .add("response_format", Json.createObjectBuilder().add("type", "json_object"))
                .add("messages", mensajes)
                .build();
        Client cliente = ClientBuilder.newBuilder().connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(segundosLectura, TimeUnit.SECONDS).property("jersey.config.client.followRedirects", false).build();
        try (Response respuesta = cliente.target(endpoint).request(MediaType.APPLICATION_JSON_TYPE)
                .header("Authorization", "Bearer " + apiKey).post(Entity.json(peticion.toString()))) {
            if (respuesta.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL || !respuesta.hasEntity()) {
                throw new IaNoDisponibleException("La IA respondió HTTP " + respuesta.getStatus());
            }
            return contenidoDe(respuesta.readEntity(String.class));
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Falló la consulta a la IA ({0}).", e.getClass().getSimpleName());
            throw new IaNoDisponibleException("Falló la consulta a la IA", e);
        } finally {
            cliente.close();
        }
    }

    /** Texto del primer mensaje de la respuesta tipo OpenAI, o "" si no viene. */
    static String contenidoDe(String cuerpo) {
        try (JsonReader lector = Json.createReader(new StringReader(cuerpo))) {
            JsonArray opciones = lector.readObject().getJsonArray("choices");
            if (opciones == null || opciones.isEmpty()) {
                return "";
            }
            JsonObject mensaje = opciones.getJsonObject(0).getJsonObject("message");
            return mensaje == null ? "" : mensaje.getString("content", "");
        } catch (JsonException | ClassCastException e) {
            return "";
        }
    }

    /**
     * Valida el JSON del modelo. Devuelve null si no es utilizable (no es JSON, falta la respuesta,
     * o los tipos no coinciden); nunca se responde al paciente con texto que no se pudo validar.
     */
    static RespuestaIa interpretar(String contenido) {
        if (contenido == null) {
            return null;
        }
        int ini = contenido.indexOf('{');
        int fin = contenido.lastIndexOf('}');
        if (ini < 0 || fin <= ini) {
            return null;
        }
        try (JsonReader lector = Json.createReader(new StringReader(contenido.substring(ini, fin + 1)))) {
            JsonObject json = lector.readObject();
            JsonValue texto = json.get("respuesta");
            if (texto == null || texto.getValueType() != JsonValue.ValueType.STRING) {
                return null;
            }
            String respuesta = json.getString("respuesta").trim();
            boolean derivar = json.get("derivar") != null
                    && json.get("derivar").getValueType() == JsonValue.ValueType.TRUE;
            double confianza = 0;
            JsonValue c = json.get("confianza");
            if (c != null && c.getValueType() == JsonValue.ValueType.NUMBER) {
                confianza = ((JsonNumber) c).doubleValue();
            }
            if (respuesta.isEmpty() && !derivar) {
                return null;
            }
            if (respuesta.length() > RESPUESTA_MAXIMA) {
                respuesta = respuesta.substring(0, RESPUESTA_MAXIMA);
            }
            return new RespuestaIa(respuesta, derivar, motivoDe(json.getString("motivo", "")),
                    Math.max(0, Math.min(1, confianza)));
        } catch (JsonException | ClassCastException e) {
            return null;
        }
    }

    private static MotivoDerivacion motivoDe(String texto) {
        switch (texto.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "clinico":
                return MotivoDerivacion.CLINICO;
            case "pidio_persona":
                return MotivoDerivacion.PIDIO_PERSONA;
            case "gestion_cita":
                return MotivoDerivacion.GESTION_CITA;
            default:
                return MotivoDerivacion.OTRO;
        }
    }
}
