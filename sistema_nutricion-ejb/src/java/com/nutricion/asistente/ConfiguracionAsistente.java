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
 * nutricion.ia.endpoint           URL completa del endpoint de chat compatible con OpenAI
 * nutricion.ia.apiKey             llave del proveedor
 * nutricion.ia.modelo             nombre del modelo
 * nutricion.ia.umbral             confianza mínima para responder sin persona (0 a 1; 0.7 por omisión)
 * nutricion.publicUrl             URL pública del sitio, para dar el enlace de reservación (opcional)
 * </pre>
 */
public final class ConfiguracionAsistente {

    private static final String WHATSAPP = "nutricion.whatsapp.";
    private static final String IA = "nutricion.ia.";
    public static final double UMBRAL_PREDETERMINADO = 0.7;

    private ConfiguracionAsistente() {
    }

    public static String whatsapp(String nombre) {
        return System.getProperty(WHATSAPP + nombre, "").trim();
    }

    public static String ia(String nombre) {
        return System.getProperty(IA + nombre, "").trim();
    }

    public static String urlPublica() {
        String url = System.getProperty("nutricion.publicUrl", "").trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    /** El webhook solo se acepta con el token de verificación y el secreto de la app. */
    public static boolean webhookListo() {
        return !whatsapp("verifyToken").isEmpty() && !whatsapp("appSecret").isEmpty();
    }

    public static boolean whatsappListo() {
        return endpointMensajes() != null && !whatsapp("token").isEmpty();
    }

    /** Endpoint de envío de mensajes de la API de WhatsApp, o null si falta configuración. */
    public static URI endpointMensajes() {
        String version = whatsapp("version");
        String numeroId = whatsapp("numeroId");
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

    public static boolean iaConfigurada() {
        return endpointIa() != null && !ia("apiKey").isEmpty() && !ia("modelo").isEmpty();
    }

    public static URI endpointIa() {
        return urlSegura(ia("endpoint"));
    }

    public static double umbral() {
        try {
            double valor = Double.parseDouble(ia("umbral"));
            return valor >= 0 && valor <= 1 ? valor : UMBRAL_PREDETERMINADO;
        } catch (NumberFormatException e) {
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
