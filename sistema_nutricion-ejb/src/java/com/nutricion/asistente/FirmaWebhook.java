package com.nutricion.asistente;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Comprobaciones de seguridad del webhook de WhatsApp. Sin esto, cualquiera podría hacer POST a nuestra URL
 * fingiendo ser Meta e inyectar mensajes. Meta firma cada cuerpo con HMAC-SHA256 usando el secreto de la app;
 * solo quien conoce el secreto produce una firma válida.
 */
public final class FirmaWebhook {

    // Clase de utilidades estáticas: constructor privado para que no se instancie.
    private FirmaWebhook() {
    }

    /** Valida la cabecera {@code X-Hub-Signature-256} ("sha256=" + HMAC-SHA256 del cuerpo con el secreto de la app). */
    public static boolean valida(byte[] cuerpo, String cabecera, String secreto) {
        // Cualquier dato faltante o formato raro = inválida (falla cerrada, nunca abierta).
        if (cuerpo == null || cabecera == null || secreto == null || secreto.isEmpty() || !cabecera.startsWith("sha256=")) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            // Calculamos la firma que DEBERÍA traer y la comparamos con la recibida.
            String esperada = "sha256=" + hex(mac.doFinal(cuerpo));
            // isEqual compara en tiempo constante: evita adivinar la firma midiendo cuánto tarda la comparación.
            return MessageDigest.isEqual(esperada.getBytes(StandardCharsets.UTF_8),
                    cabecera.trim().toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            // Cualquier error criptográfico se trata como firma inválida: ante la duda, se rechaza.
            return false;
        }
    }

    /** Firma un cuerpo con el formato de Meta; útil en pruebas. */
    public static String firmar(byte[] cuerpo, String secreto) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return "sha256=" + hex(mac.doFinal(cuerpo));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Comparación en tiempo constante, para el token de verificación del alta del webhook (GET de Meta). */
    public static boolean tokenIgual(String recibido, String esperado) {
        if (recibido == null || esperado == null || esperado.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(recibido.getBytes(StandardCharsets.UTF_8), esperado.getBytes(StandardCharsets.UTF_8));
    }

    /** Bytes a texto hexadecimal en minúsculas (formato de la firma de Meta). */
    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
