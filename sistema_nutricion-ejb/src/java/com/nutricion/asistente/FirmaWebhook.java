package com.nutricion.asistente;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Comprobaciones de seguridad del webhook de WhatsApp. */
public final class FirmaWebhook {

    private FirmaWebhook() {
    }

    /** Valida la cabecera {@code X-Hub-Signature-256} ("sha256=" + HMAC-SHA256 del cuerpo con el secreto de la app). */
    public static boolean valida(byte[] cuerpo, String cabecera, String secreto) {
        if (cuerpo == null || cabecera == null || secreto == null || secreto.isEmpty() || !cabecera.startsWith("sha256=")) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String esperada = "sha256=" + hex(mac.doFinal(cuerpo));
            return MessageDigest.isEqual(esperada.getBytes(StandardCharsets.UTF_8),
                    cabecera.trim().toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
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

    /** Comparación en tiempo constante, para el token de verificación. */
    public static boolean tokenIgual(String recibido, String esperado) {
        if (recibido == null || esperado == null || esperado.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(recibido.getBytes(StandardCharsets.UTF_8), esperado.getBytes(StandardCharsets.UTF_8));
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
