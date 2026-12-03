package com.nutricion.asistente;

import java.net.URI;
import java.util.Locale;

/**
 * Configuración del asistente de WhatsApp. Todo vive en propiedades JVM del dominio de Payara
 * (nunca en el proyecto):
 *
 * <pre>
 * nutricion.whatsapp.version      p. ej. v21.0
 * nutricion.whatsapp.numeroId     identificador del número de WhatsApp Business
 * nutricion.whatsapp.token        token de acceso permanente
 * nutricion.whatsapp.verifyToken  texto que se escribe en Meta al verificar el webhook
 * nutricion.whatsapp.appSecret    secreto de la app de Meta (firma de los mensajes entrantes)
 * nutricion.whatsapp.consultorio  slug del consultorio que atiende este número (opcional)
 * nutricion.whatsapp.baseUrl      solo pruebas; por omisión https://graph.facebook.com
 * nutricion.whatsapp.idiomaPlantilla          idioma de las plantillas de Meta (por omisión es_MX)
 * nutricion.whatsapp.plantillaRecordatorio24  plantilla de recordatorio de 24 h: nombre en Meta o ContentSid HX… en Twilio
 * nutricion.whatsapp.plantillaRecordatorio1   plantilla de recordatorio de 1 h, mismo formato
 *                                             (cada plantilla lleva una variable {{1}}: fecha u hora)
 * nutricion.ia.endpoint           URL completa del endpoint de chat compatible con OpenAI
 * nutricion.ia.apiKey             llave del proveedor
 * nutricion.ia.modelo             nombre del modelo
 * nutricion.ia.umbral             confianza mínima para responder sin persona (0 a 1; 0.7 por omisión)
 * nutricion.publicUrl             URL pública del sitio, para dar el enlace de reservación (opcional)
 * </pre>
 */
public final class ConfiguracionAsistente {
    // Toda la configuración llega por propiedades de JVM (-Dnutricion....). Así las claves no viven en el
    // repositorio, ni en la base, ni en domain.xml; cada máquina pone las suyas al arrancar Payara.

    private static final String WHATSAPP = "nutricion.whatsapp.";
    private static final String IA = "nutricion.ia.";
    public static final double UMBRAL_PREDETERMINADO = 0.7;

    // Solo métodos estáticos: no se instancia.
    private ConfiguracionAsistente() {
    }

    /** Lee nutricion.whatsapp.&lt;nombre&gt; (vacío si no existe). */
    public static String whatsapp(String nombre) {
        return System.getProperty(WHATSAPP + nombre, "").trim();
    }

    /** Lee nutricion.ia.&lt;nombre&gt;: endpoint, apiKey, modelo, umbral. */
    public static String ia(String nombre) {
        return System.getProperty(IA + nombre, "").trim();
    }

    /** URL pública del sitio, sin "/" final, para armar el enlace de reservación. */
    public static String urlPublica() {
        String url = System.getProperty("nutricion.publicUrl", "").trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** El webhook solo se acepta con el token de verificación y el secreto de la app. */
    public static boolean webhookListo() {
        return !whatsapp("verifyToken").isEmpty() && !whatsapp("appSecret").isEmpty();
    }

    /**
     * ¿Se usa Twilio en lugar de la Cloud API de Meta? Se elige con nutricion.whatsapp.proveedor=twilio.
     * Sin la propiedad (o con otro valor) todo sigue funcionando con Meta, como antes.
     */
    public static boolean usaTwilio() {
        return "twilio".equalsIgnoreCase(whatsapp("proveedor"));
    }

    /**
     * El webhook de Twilio necesita el token de la cuenta (para validar la firma) y la URL pública exacta
     * que se registró en Twilio (nutricion.whatsapp.webhookUrl), porque la firma se calcula sobre esa URL.
     */
    public static boolean webhookTwilioListo() {
        return usaTwilio() && !whatsapp("twilioToken").isEmpty() && urlSegura(whatsapp("webhookUrl")) != null;
    }

    /**
     * Modo demostración (nutricion.whatsapp.modoDemo=true): si el proveedor no entrega la respuesta (por ejemplo,
     * se acabó el saldo de prueba de Twilio), la respuesta del asistente se guarda igual, marcada como no entregada,
     * y la conversación NO se deriva por falla técnica. Así se puede ver en el panel cómo se comporta el asistente.
     * Sin la propiedad, una falla de envío deriva la conversación a una persona, como siempre.
     */
    public static boolean modoDemo() {
        return "true".equalsIgnoreCase(whatsapp("modoDemo"));
    }

    /**
     * Modo "la IA siempre contesta" (nutricion.whatsapp.siempreIa=true): el asistente ya no deriva a una persona.
     * Responde saludos y preguntas frecuentes con sus reglas y todo lo demás con la IA, aunque sea un tema clínico
     * (con orientación general y sin recetar), y sigue contestando en conversaciones que antes se habían derivado.
     * Sin la propiedad se mantiene el comportamiento normal de HU-35: lo clínico y lo dudoso pasan a una persona.
     */
    public static boolean siempreIa() {
        Boolean elegido = siempreIaElegido;
        return elegido != null ? elegido : "true".equalsIgnoreCase(whatsapp("siempreIa"));
    }

    /**
     * Valor elegido desde el panel (interruptor de Mensajes). Vive en memoria: al reiniciar Payara se vuelve a
     * usar la propiedad. volatile para que todos los hilos (webhook, asistente, panel) vean el último valor.
     */
    private static volatile Boolean siempreIaElegido;

    /** Cambia en caliente si el asistente deriva a una persona (false) o la IA contesta todo (true). */
    public static void elegirSiempreIa(boolean valor) {
        siempreIaElegido = valor;
    }

    /** ¿Hay lo necesario para ENVIAR mensajes (endpoint válido y token)? */
    public static boolean whatsappListo() {
        return endpointMensajes() != null && !whatsapp("token").isEmpty();
    }

    /** Endpoint de envío de mensajes de la API de WhatsApp, o null si falta configuración. */
    public static URI endpointMensajes() {
        String version = whatsapp("version");
        String numeroId = whatsapp("numeroId");
        // Validar el formato evita armar URLs raras a partir de configuración mal escrita.
        if (!version.matches("v[0-9]+\\.[0-9]+") || !numeroId.matches("[0-9]+")) {
            return null;
        }
        String base = whatsapp("baseUrl");
        if (base.isEmpty()) {
            base = "https://graph.facebook.com";
        }
        URI uri = urlSegura(base);
        return uri == null ? null : URI.create(uri.toString().replaceAll("/+$", "") + "/" + version + "/" + numeroId + "/messages");
    }

    /** ¿Hay endpoint seguro, apiKey y modelo? Si no, el sistema funciona sin IA (deriva o avisa). */
    public static boolean iaConfigurada() {
        return endpointIa() != null && !ia("apiKey").isEmpty() && !ia("modelo").isEmpty();
    }

    /** Endpoint de IA validado por urlSegura, o null. */
    public static URI endpointIa() {
        return urlSegura(ia("endpoint"));
    }

    /** Confianza mínima (0 a 1) para que el asistente conteste sin una persona; 0.7 si no se configura. */
    public static double umbral() {
        try {
            double valor = Double.parseDouble(ia("umbral"));
            return valor >= 0 && valor <= 1 ? valor : UMBRAL_PREDETERMINADO;
        } catch (NumberFormatException e) {
            // Vacío o mal escrito: se usa el valor seguro por omisión en lugar de fallar.
            return UMBRAL_PREDETERMINADO;
        }
    }

    /** Solo https, o http hacia la propia máquina (para pruebas). Evita enviar claves en claro. */
    static URI urlSegura(String texto) {
        if (texto == null || texto.isEmpty()) {
            return null;
        }
        try {
            URI uri = URI.create(texto);
            String esquema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            // Se rechaza: sin host, con usuario/contraseña incrustados en la URL, o sin cifrado fuera de la máquina local.
            boolean local = host.equals("localhost") || host.equals("127.0.0.1");
            if (host.isEmpty() || uri.getUserInfo() != null || (!esquema.equals("https") && !(esquema.equals("http") && local))) {
                return null;
            }
            return uri;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
