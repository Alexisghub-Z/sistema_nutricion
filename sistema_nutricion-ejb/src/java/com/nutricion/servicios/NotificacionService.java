package com.nutricion.servicios;

import com.nutricion.asistente.ConfiguracionAsistente;
import com.nutricion.asistente.TwilioClient;
import com.nutricion.asistente.WhatsappClient;
import com.nutricion.entidades.Cita;
import com.nutricion.entidades.Consultorio;
import java.io.StringReader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.json.Json;
import javax.json.JsonArray;
import javax.json.JsonArrayBuilder;
import javax.json.JsonObject;
import javax.json.JsonReader;
import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import javax.naming.InitialContext;
import javax.naming.NameNotFoundException;
import javax.naming.NamingException;
import javax.ws.rs.client.Client;
import javax.ws.rs.client.ClientBuilder;
import javax.ws.rs.client.Entity;
import javax.ws.rs.core.MediaType;
import javax.ws.rs.core.Response;

/**
 * Envía la confirmación de una reserva al paciente, por correo (JavaMail) o por WhatsApp (plantilla
 * aprobada de la API de WhatsApp Cloud de Meta). Las notificaciones son "mejor esfuerzo": si algo falla
 * se devuelve false y se registra una advertencia, pero la cita ya guardada no se deshace.
 *
 * NOT_SUPPORTED: se llama después de guardar la cita y hace llamadas de red; no debe correr dentro de una
 * transacción para no retener bloqueos de la base mientras se espera al servidor de correo o a Meta.
 *
 * La configuración (token, plantilla, idioma, versión de la API e id del número) se lee de propiedades
 * del sistema del servidor con prefijo "nutricion.whatsapp."; nunca se escribe en el código.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class NotificacionService {

    /** Para guardar la confirmación en la conversación de WhatsApp del paciente. */
    @javax.ejb.EJB
    private ConversacionFacade conversaciones;

    private static final Logger LOG = Logger.getLogger(NotificacionService.class.getName());
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/uuuu");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final String PREFIJO = "nutricion.whatsapp.";

    /** true solo si están configurados todos los datos para mandar plantillas de WhatsApp. */
    public boolean whatsappDisponible() {
        // Con Twilio la confirmación va como texto libre (dentro de la ventana de conversación), sin plantilla.
        if (ConfiguracionAsistente.usaTwilio()) {
            return TwilioClient.listo();
        }
        return endpointWhatsapp() != null && !propiedad("token").isEmpty()
                && !propiedad("plantilla").isEmpty() && !propiedad("idioma").isEmpty();
    }

    /** Valida el teléfono en formato internacional E.164: signo +, lada de país sin cero inicial y 10 a 15 dígitos. */
    public boolean telefonoWhatsappValido(String telefono) {
        String normalizado = PacienteFacade.normalizarTelefono(telefono);
        return normalizado != null && normalizado.matches("\\+[1-9][0-9]{9,14}");
    }

    /**
     * Notifica después de guardar la cita. El resultado indica la aceptación
     * del mensaje por el servidor que lo recibe.
     */
    public boolean enviarConfirmacion(Cita cita, boolean porWhatsapp) {
        Consultorio consultorio = cita.getPaciente().getConsultorio();
        String direccion = consultorio.getDireccion();
        // Sin dirección del consultorio la confirmación quedaría incompleta: no se envía.
        if (direccion == null || direccion.trim().isEmpty()) {
            return false;
        }
        String ubicacion = consultorio.getNombre() + ", " + direccion.trim();
        ZonedDateTime fechaHora = cita.getFechaHora().toInstant().atZone(ZoneId.systemDefault());
        String dia = DIA.format(fechaHora);
        String hora = HORA.format(fechaHora);
        try {
            if (porWhatsapp) {
                if (!whatsappDisponible() || !telefonoWhatsappValido(cita.getPaciente().getTelefono())) {
                    return false;
                }
                // La API de Meta espera el número sin el signo "+", por eso se quita el primer carácter.
                String numero = PacienteFacade.normalizarTelefono(cita.getPaciente().getTelefono()).substring(1);
                if (ConfiguracionAsistente.usaTwilio()) {
                    return confirmarPorTwilio(consultorio, cita, numero, dia, hora, ubicacion);
                }
                JsonObject mensaje = crearWhatsapp(numero, propiedad("plantilla"), propiedad("idioma"),
                        dia, hora, ubicacion, cita.getCodigo());
                return enviarWhatsapp(endpointWhatsapp(), propiedad("token"), mensaje);
            }
            // La búsqueda diferida permite reservar también en dominios sin correo.
            Session sesion = InitialContext.doLookup("mail/nutricion");
            Transport.send(crearCorreo(sesion, cita.getPaciente().getEmail(), dia, hora, ubicacion, cita.getCodigo()));
            return true;
        } catch (NameNotFoundException e) {
            // El servidor no tiene configurado el recurso de correo: simplemente no se notifica.
            return false;
        } catch (NamingException | MessagingException | RuntimeException e) {
            // Solo se registran el id de la cita y el tipo de error; nada del paciente (correo, teléfono, nombre).
            LOG.log(Level.WARNING, "Falló la notificación de reserva para la cita {0} ({1}).",
                    new Object[]{cita.getId(), e.getClass().getSimpleName()});
            return false;
        }
    }

    /**
     * Confirmación por Twilio como mensaje de texto libre. WhatsApp solo entrega texto libre si el paciente
     * escribió en las últimas 24 h (ventana de conversación); fuera de ella haría falta una plantilla aprobada.
     * El aviso se guarda en la conversación del paciente para que el consultorio lo vea en Mensajes.
     */
    private boolean confirmarPorTwilio(Consultorio consultorio, Cita cita, String numero, String dia, String hora,
            String ubicacion) {
        String destino = conversaciones.telefonoParaEscribir(consultorio, numero);
        String texto = "¡Hola, " + primerNombre(cita.getPaciente().getNombre()) + "! Tu cita en " + consultorio.getNombre()
                + " quedó registrada ✅\n\n📅 " + dia + "\n🕒 " + hora + "\n📍 " + ubicacion
                + "\n🔑 Código: " + cita.getCodigo()
                + "\n\nCon tu código puedes consultar o cancelar la cita en el portal. ¡Te esperamos!";
        String id = WhatsappClient.enviarTexto(destino, texto);
        boolean entregado = id != null;
        if (entregado || ConfiguracionAsistente.modoDemo()) {
            conversaciones.registrarAviso(consultorio, destino, cita.getPaciente().getNombre(), texto, id, entregado);
        }
        return entregado;
    }

    /** Primer nombre del paciente para saludarlo; si el nombre tiene una sola palabra, la devuelve completa. */
    private static String primerNombre(String nombre) {
        String n = nombre == null ? "" : nombre.trim();
        int espacio = n.indexOf(' ');
        return espacio > 0 ? n.substring(0, espacio) : n;
    }

    /**
     * Arma el correo de confirmación (asunto y cuerpo en UTF-8 para conservar acentos). setFrom() sin argumento
     * toma el remitente configurado en la sesión de correo del servidor. El segundo argumento true de
     * InternetAddress activa la validación estricta de la dirección.
     */
    static MimeMessage crearCorreo(Session sesion, String destinatario, String dia,
            String hora, String ubicacion, String codigo) throws MessagingException {
        MimeMessage mensaje = new MimeMessage(sesion);
        mensaje.setFrom();
        mensaje.setRecipient(Message.RecipientType.TO, new InternetAddress(destinatario, true));
        mensaje.setSubject("Confirmación de reserva de NutriVida", StandardCharsets.UTF_8.name());
        mensaje.setText("Tu reserva quedó registrada.\n\nFecha: " + dia + "\nHora: " + hora
                + "\nUbicación: " + ubicacion + "\nCódigo de cita: " + codigo
                + "\n\nUsa tu código para consultar o cancelar la cita en NutriVida.",
                StandardCharsets.UTF_8.name());
        return mensaje;
    }

    /**
     * Arma el JSON de un mensaje de plantilla de WhatsApp. Meta solo permite iniciar una conversación con
     * plantillas aprobadas; los cuatro parámetros (día, hora, ubicación y código) rellenan las variables
     * del cuerpo de la plantilla en ese orden.
     */
    static JsonObject crearWhatsapp(String numero, String plantilla, String idioma,
            String dia, String hora, String ubicacion, String codigo) {
        JsonArrayBuilder parametros = Json.createArrayBuilder();
        for (String texto : new String[]{dia, hora, ubicacion, codigo}) {
            parametros.add(Json.createObjectBuilder().add("type", "text").add("text", texto));
        }
        return Json.createObjectBuilder()
                .add("messaging_product", "whatsapp")
                .add("to", numero)
                .add("type", "template")
                .add("template", Json.createObjectBuilder()
                        .add("name", plantilla)
                        .add("language", Json.createObjectBuilder().add("code", idioma))
                        .add("components", Json.createArrayBuilder().add(Json.createObjectBuilder()
                                .add("type", "body").add("parameters", parametros))))
                .build();
    }

    /**
     * Envía el mensaje a la Graph API de Meta. Tiempos límite cortos y sin seguir redirecciones (el token
     * no debe viajar a otro host). Se considera enviado solo si la respuesta es 2xx y trae el id del mensaje
     * en "messages"; el cliente HTTP se cierra siempre en el finally.
     */
    static boolean enviarWhatsapp(URI endpoint, String token, JsonObject mensaje) {
        Client cliente = ClientBuilder.newBuilder().connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS).property("jersey.config.client.followRedirects", false).build();
        try (Response respuesta = cliente.target(endpoint).request(MediaType.APPLICATION_JSON_TYPE)
                .header("Authorization", "Bearer " + token).post(Entity.json(mensaje.toString()))) {
            if (respuesta.getStatusInfo().getFamily() != Response.Status.Family.SUCCESSFUL || !respuesta.hasEntity()) {
                return false;
            }
            try (JsonReader json = Json.createReader(new StringReader(respuesta.readEntity(String.class)))) {
                JsonArray mensajes = json.readObject().getJsonArray("messages");
                return mensajes != null && !mensajes.isEmpty()
                        && !mensajes.getJsonObject(0).getString("id", "").isEmpty();
            }
        } finally {
            cliente.close();
        }
    }

    // Construye la URL de envío. Valida el formato de versión (p. ej. v20.0) y que el id del número sea numérico
    // para evitar que una propiedad mal escrita forme una URL arbitraria; si no es válido devuelve null.
    private static URI endpointWhatsapp() {
        String version = propiedad("version");
        String numeroId = propiedad("numeroId");
        if (!version.matches("v[0-9]+\\.[0-9]+") || !numeroId.matches("[0-9]+")) {
            return null;
        }
        return URI.create("https://graph.facebook.com/" + version + "/" + numeroId + "/messages");
    }

    // Lee una propiedad del sistema (definida en el servidor de aplicaciones, fuera del código); vacía si no existe.
    private static String propiedad(String nombre) {
        return System.getProperty(PREFIJO + nombre, "").trim();
    }
}
