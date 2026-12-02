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
 * ÚNICO punto de salida hacia la IA. Lo usan el asistente, los platillos y la dieta.
 *
 * Por qué "compatible con OpenAI": el endpoint, la clave y el modelo se configuran (nutricion.ia.*), así
 * que se puede cambiar de proveedor sin tocar código. Usamos gpt-4o-mini para gastar pocos tokens.
 * Seguridad: la API key llega por propiedad de JVM (nunca en el repositorio ni en logs) y no se siguen redirecciones.
 * Regla de oro: lo que devuelve el modelo es TEXTO NO CONFIABLE; cada llamador lo valida antes de usarlo.
 *
 * Cliente de un endpoint de chat compatible con OpenAI ({@code /v1/chat/completions}).
 * Se le pide una respuesta en JSON con respuesta, derivar, motivo y confianza.
 */
public final class IaClient implements ProveedorIa, ProveedorJson {

    private static final Logger LOG = Logger.getLogger(IaClient.class.getName());
    // Máximo de caracteres que se le reenvían al paciente, aunque el modelo escriba más.
    private static final int RESPUESTA_MAXIMA = 600;

    private final URI endpoint;
    private final String apiKey;
    private final String modelo;

    /** Constructor explícito: permite crear el cliente contra un servidor de prueba sin tocar la configuración. */
    public IaClient(URI endpoint, String apiKey, String modelo) {
        this.endpoint = endpoint;
        this.apiKey = apiKey;
        this.modelo = modelo;
    }

    /** Cliente con la configuración del dominio, o null si falta algo (así el resto del código sabe que no hay IA). */
    public static IaClient configurado() {
        return ConfiguracionAsistente.iaConfigurada()
                ? new IaClient(ConfiguracionAsistente.endpointIa(), ConfiguracionAsistente.ia("apiKey"),
                        ConfiguracionAsistente.ia("modelo"))
                : null;
    }

    @Override
    /** Modo conversación (asistente): temperatura baja (0.3) para respuestas estables y poco creativas. */
    public RespuestaIa consultar(String sistema, List<TurnoConversacion> historial) throws IaNoDisponibleException {
        JsonArrayBuilder mensajes = Json.createArrayBuilder()
                .add(Json.createObjectBuilder().add("role", "system").add("content", sistema));
        // Cada turno del historial se traduce al papel que espera la API: "user" (paciente) o "assistant" (consultorio).
        for (TurnoConversacion t : historial) {
            mensajes.add(Json.createObjectBuilder()
                    .add("role", t.isDelPaciente() ? "user" : "assistant").add("content", t.getTexto()));
        }
        // Hasta 400 tokens de respuesta y 20 s de espera como máximo.
        RespuestaIa r = interpretar(solicitar(mensajes, 0.3, 400, 20));
        if (r == null) {
            throw new IaNoDisponibleException("La IA no devolvió el formato esperado");
        }
        return r;
    }

    @Override
    /** Modo tarea puntual (platillos, dieta, ajustes): devuelve el JSON crudo; quien llama lo interpreta y valida. */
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
                // Obliga al modelo a contestar un objeto JSON; aun así se valida, porque puede fallar.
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
            // Errores de red o de tiempo agotado se convierten en la excepción comprobada del asistente.
            // En el log solo va el tipo de error: ni la clave ni el contenido de la conversación.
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
            // Respuesta con forma inesperada: se trata como vacía y la validación posterior la rechaza.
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
        // A veces el modelo envuelve el JSON con texto o ```; nos quedamos con lo que está entre la
        // primera '{' y la última '}'.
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
            // Solo un booleano true literal cuenta como derivar; cualquier otro valor se toma como false.
            boolean derivar = json.get("derivar") != null
                    && json.get("derivar").getValueType() == JsonValue.ValueType.TRUE;
            double confianza = 0;
            JsonValue c = json.get("confianza");
            if (c != null && c.getValueType() == JsonValue.ValueType.NUMBER) {
                confianza = ((JsonNumber) c).doubleValue();
            }
            // Sin texto y sin pedir derivar no hay nada que decirle al paciente: formato inválido.
            if (respuesta.isEmpty() && !derivar) {
                return null;
            }
            // WhatsApp no es para ensayos: se recorta la respuesta.
            if (respuesta.length() > RESPUESTA_MAXIMA) {
                respuesta = respuesta.substring(0, RESPUESTA_MAXIMA);
            }
            // La confianza se acota al rango [0, 1] por si el modelo devuelve un número fuera de rango.
            return new RespuestaIa(respuesta, derivar, motivoDe(json.getString("motivo", "")),
                    Math.max(0, Math.min(1, confianza)));
        } catch (JsonException | ClassCastException e) {
            return null;
        }
    }

    // Traduce el motivo en texto del modelo al enum; un valor desconocido se convierte en OTRO (no se confía en él).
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
