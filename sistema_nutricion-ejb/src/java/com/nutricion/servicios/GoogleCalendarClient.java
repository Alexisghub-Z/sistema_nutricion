package com.nutricion.servicios;

import com.nutricion.util.ConfiguracionGoogle;
import com.nutricion.util.ReglaNegocioException;
import java.io.StringReader;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import javax.json.Json;
import javax.json.JsonArray;
import javax.json.JsonObject;
import javax.json.JsonObjectBuilder;
import javax.json.JsonReader;
import javax.json.JsonValue;
import javax.ws.rs.client.Client;
import javax.ws.rs.client.ClientBuilder;
import javax.ws.rs.client.Entity;
import javax.ws.rs.client.Invocation;
import javax.ws.rs.client.WebTarget;
import javax.ws.rs.core.Form;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.UriBuilder;

/**
 * Cliente HTTP de Google (OAuth 2.0 y Calendar API v3). Solo habla con Google; no toca nuestra base de datos.
 *
 * Flujo OAuth (el que estamos integrando): autorizacion() arma la URL a la que se manda al nutriólogo ->
 * Google lo regresa con un "code" a /api/google/callback -> canjear() cambia ese code por un refresh token ->
 * refrescar() obtiene access tokens de corta vida cada vez que se sincroniza.
 * Alcance mínimo: calendar.events.owned (solo eventos de calendarios propios, no todo Google).
 *
 * OAuth de servidor y Calendar v3. La agenda se limita al calendario principal. */
public final class GoogleCalendarClient implements AutoCloseable {

    // Permiso (scope) mínimo que pedimos a Google: solo eventos de calendarios propios. Principio de mínimo privilegio.
    private static final String ALCANCE = "https://www.googleapis.com/auth/calendar.events.owned";
    // Nombre de la propiedad privada del evento donde guardamos la marca del consultorio; así reconocemos nuestros eventos.
    private static final String MARCA_PRIVADA = "nutrivida";

    // Cliente HTTP (JAX-RS) y los dos destinos: el endpoint de tokens de OAuth y la lista de eventos del calendario principal.
    private final Client http;
    private final WebTarget tokenUrl;
    private final WebTarget eventosUrl;
    private String cuenta = "";

    /** Correo (título del calendario principal) leído en la última consulta de eventos; vacío si no se leyó. */
    String cuenta() { return cuenta; }

    /** Constructor de producción: apunta a los servidores reales de Google. */
    public GoogleCalendarClient() {
        this("https://oauth2.googleapis.com/token",
                "https://www.googleapis.com/calendar/v3/calendars/primary/events");
    }

    // El constructor de paquete permite probar el protocolo con un servidor de prueba local.
    GoogleCalendarClient(String tokenUrl, String eventosUrl) {
        // Tiempos límite cortos (3 s conectar, 8 s leer) para que una caída de Google no deje colgado al servidor.
        // Los redireccionamientos se desactivan para que el token Bearer no se reenvíe a otro host.
        http = ClientBuilder.newBuilder().connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS).property("jersey.config.client.followRedirects", false).build();
        this.tokenUrl = http.target(tokenUrl);
        this.eventosUrl = http.target(eventosUrl);
    }

    /**
     * Arma la URL de consentimiento de Google a la que se redirige al nutriólogo.
     * access_type=offline + prompt=consent hacen que Google entregue un refresh token (duradero).
     * "estado" es el parámetro state de OAuth: sirve para validar en el retorno que la respuesta
     * corresponde a nuestra solicitud (protección contra CSRF) y para saber a qué consultorio pertenece.
     */
    // https://developers.google.com/identity/protocols/oauth2/web-server
    public static URI autorizacion(ConfiguracionGoogle config, String estado) {
        return UriBuilder.fromUri("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", config.getCliente()).queryParam("redirect_uri", config.getRetorno())
                .queryParam("response_type", "code").queryParam("scope", ALCANCE)
                .queryParam("access_type", "offline").queryParam("prompt", "consent")
                .queryParam("state", estado).build();
    }

    /** Cambia el "code" de un solo uso que trajo Google por el refresh token; este es el que luego se guarda cifrado. */
    public String canjear(ConfiguracionGoogle config, String codigo) {
        return pedirToken(config, new Form("grant_type", "authorization_code")
                .param("code", codigo).param("redirect_uri", config.getRetorno().toASCIIString()), "refresh_token");
    }

    /** Usa el refresh token para pedir un access token de corta vida; es el que se manda en cada llamada a Calendar. */
    String refrescar(ConfiguracionGoogle config, String token) {
        return pedirToken(config, new Form("grant_type", "refresh_token")
                .param("refresh_token", token), "access_token");
    }

    // Envía el formulario al endpoint de tokens y extrae un campo ("refresh_token" o "access_token").
    // Si Google no lo devuelve, se lanza una regla de negocio con mensaje genérico (sin exponer la respuesta ni secretos).
    private String pedirToken(ConfiguracionGoogle config, Form solicitud, String campo) {
        solicitud.param("client_id", config.getCliente()).param("client_secret", config.getSecreto());
        try (Response response = tokenUrl.request(MediaType.APPLICATION_JSON_TYPE).post(Entity.form(solicitud))) {
            String token = json(response).getString(campo, "");
            if (token.isEmpty()) {
                throw new ReglaNegocioException("Google no entregó una autorización válida para sincronizar.");
            }
            return token;
        }
    }

    /**
     * Lista los eventos del calendario principal entre dos instantes. singleEvents=true hace que Google
     * expanda los eventos recurrentes en ocurrencias individuales. Recorre todas las páginas de resultados
     * (nextPageToken), omite los cancelados y los de duración inválida. También lee el título del
     * calendario, que es el correo de la cuenta vinculada.
     */
    // https://developers.google.com/workspace/calendar/api/v3/reference/events/list
    List<Evento> eventos(String token, Instant desde, Instant hasta) {
        WebTarget consulta = eventosUrl.queryParam("singleEvents", true).queryParam("timeMin", desde.toString())
                .queryParam("timeMax", hasta.toString()).queryParam("maxResults", 250)
                .queryParam("fields", "nextPageToken,timeZone,summary,items(id,status,transparency,eventType,start,end,extendedProperties(private))");
        List<Evento> eventos = new ArrayList<>();
        String pagina = "";
        do {
            WebTarget target = pagina.isEmpty() ? consulta : consulta.queryParam("pageToken", pagina);
            try (Response response = peticion(target, token).get()) {
                JsonObject datos = json(response);
                ZoneId zona = ZoneId.of(datos.getString("timeZone", "America/Mexico_City"));
                // En el calendario principal el título ("summary") es el correo de la cuenta de Google vinculada.
                cuenta = datos.getString("summary", cuenta);
                JsonArray items = datos.getJsonArray("items");
                for (JsonValue valor : items == null ? JsonValue.EMPTY_JSON_ARRAY : items) {
                    JsonObject item = (JsonObject) valor;
                    if ("cancelled".equals(item.getString("status", ""))) {
                        continue;
                    }
                    Evento evento = new Evento(item, zona);
                    if (evento.inicio.isBefore(evento.fin)) {
                        eventos.add(evento);
                    }
                }
                pagina = datos.getString("nextPageToken", "");
            }
        } while (!pagina.isEmpty());
        return eventos;
    }

    /**
     * Publica una cita como evento en Google. PRIVACIDAD: el título siempre es "Consulta NutriVida" y la
     * visibilidad privada; no se envía nombre ni dato alguno del paciente. La "marca" va en una propiedad
     * privada para reconocer luego nuestros eventos. Si el evento ya existe solo se actualiza cuando cambió
     * el horario; si no existe se inserta con un id determinista (idempotencia: reintentar no duplica).
     * sendUpdates=none evita que Google mande correos de invitación.
     */
    // https://developers.google.com/workspace/calendar/api/v3/reference/events/insert
    void publicar(String token, String id, String marca, Instant inicio, Instant fin, Evento existente) {
        JsonObjectBuilder contenido = Json.createObjectBuilder().add("summary", "Consulta NutriVida")
                .add("visibility", "private")
                .add("start", Json.createObjectBuilder().add("dateTime", inicio.toString()))
                .add("end", Json.createObjectBuilder().add("dateTime", fin.toString()))
                .add("extendedProperties", Json.createObjectBuilder()
                        .add("private", Json.createObjectBuilder().add(MARCA_PRIVADA, marca)));
        if (existente != null) {
            if (!existente.inicio.equals(inicio) || !existente.fin.equals(fin)) {
                actualizar(token, existente.id, contenido.build());
            }
            return;
        }
        JsonObject datos = contenido.add("id", id).build();
        if (insertar(token, datos)) {
            return;
        }
        // El insert devolvió 409 (id ya existe). Un alta anterior puede haber llegado a Google antes de cortar la conexión.
        // Se consulta ese id: si fue borrado/cancelado se crea con un id nuevo (Google no deja reutilizar ids borrados);
        // si existe y es nuestro (misma marca) se actualiza; si es de otro, se aborta para no pisar eventos ajenos.
        boolean eliminado;
        try (Response response = peticion(eventosUrl.path(id), token).get()) {
            eliminado = response.getStatus() == 404 || response.getStatus() == 410;
            if (!eliminado) {
                JsonObject remoto = json(response);
                eliminado = "cancelled".equals(remoto.getString("status", ""));
                if (!eliminado && !marca.equals(marcaPrivada(remoto))) {
                    throw new ReglaNegocioException("Google devolvió un identificador de evento en uso.");
                }
            }
        }
        if (eliminado) {
            String nuevoId = id + UUID.randomUUID().toString().replace("-", "");
            if (!insertar(token, Json.createObjectBuilder(datos).add("id", nuevoId).build())) {
                throw new ReglaNegocioException("Google mantiene ocupado el identificador de la cita.");
            }
        } else {
            actualizar(token, id, datos);
        }
    }

    // Devuelve false si Google responde 409 (conflicto: el id ya existe); cualquier otro error lanza excepción.
    private boolean insertar(String token, JsonObject datos) {
        try (Response response = peticion(eventosUrl.queryParam("sendUpdates", "none"), token)
                .post(Entity.entity(datos.toString(), MediaType.APPLICATION_JSON_TYPE))) {
            if (response.getStatus() == 409) {
                return false;
            }
            verificar(response);
            return true;
        }
    }

    private void actualizar(String token, String id, JsonObject datos) {
        try (Response response = peticion(eventosUrl.path(id).queryParam("sendUpdates", "none"), token)
                .put(Entity.entity(datos.toString(), MediaType.APPLICATION_JSON_TYPE))) {
            verificar(response);
        }
    }

    /** Borra un evento nuestro de Google. Si ya no existe (404/410) se considera logrado: borrar es idempotente. */
    void cancelar(String token, String id) {
        try (Response response = peticion(eventosUrl.path(id).queryParam("sendUpdates", "none"), token).delete()) {
            if (response.getStatus() != 404 && response.getStatus() != 410) {
                verificar(response);
            }
        }
    }

    // Prepara una petición a Calendar con el access token en la cabecera Authorization (esquema Bearer).
    private Invocation.Builder peticion(WebTarget target, String token) {
        return target.request(MediaType.APPLICATION_JSON_TYPE).header("Authorization", "Bearer " + token);
    }

    // Valida el HTTP y convierte el cuerpo de la respuesta en un objeto JSON.
    private static JsonObject json(Response response) {
        verificar(response);
        try (JsonReader reader = Json.createReader(new StringReader(response.readEntity(String.class)))) {
            return reader.readObject();
        }
    }

    // Cualquier respuesta que no sea 2xx se convierte en error de negocio; el mensaje solo incluye el código HTTP.
    private static void verificar(Response response) {
        if (response.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL) {
            throw new ReglaNegocioException("Google Calendar respondió HTTP " + response.getStatus() + ".");
        }
    }

    // Lee la marca guardada en extendedProperties.private; cadena vacía si el evento no es nuestro.
    private static String marcaPrivada(JsonObject item) {
        JsonObject extensiones = item.getJsonObject("extendedProperties");
        JsonObject valores = extensiones == null ? null : extensiones.getJsonObject("private");
        return valores == null ? "" : valores.getString(MARCA_PRIVADA, "");
    }

    // Google manda "dateTime" (con hora y zona) o "date" (evento de todo el día, sin hora);
    // en el segundo caso se toma la medianoche de la zona horaria del calendario.
    private static Instant instante(JsonObject fecha, ZoneId zona) {
        String dateTime = fecha.getString("dateTime", "");
        return dateTime.isEmpty()
                ? LocalDate.parse(fecha.getString("date")).atStartOfDay(zona).toInstant()
                : OffsetDateTime.parse(dateTime).toInstant();
    }

    /**
     * Evento de Google reducido a lo que nos importa: id, marca (si es nuestro), inicio, fin y si "ocupa" tiempo.
     * ocupado es falso cuando el evento está marcado como "disponible" (transparent) o es solo una
     * ubicación de trabajo; esos no deben bloquear horarios de citas.
     */
    static final class Evento {
        final String id;
        final String marca;
        final Instant inicio;
        final Instant fin;
        final boolean ocupado;

        Evento(JsonObject item, ZoneId zona) {
            id = item.getString("id");
            marca = marcaPrivada(item);
            inicio = instante(item.getJsonObject("start"), zona);
            fin = instante(item.getJsonObject("end"), zona);
            ocupado = !"transparent".equals(item.getString("transparency", "opaque"))
                    && !"workingLocation".equals(item.getString("eventType", ""));
        }
    }

    /** Libera el cliente HTTP; por eso se usa con try-with-resources (AutoCloseable). */
    @Override
    public void close() {
        http.close();
    }
}
