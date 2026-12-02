package com.nutricion.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Hash de contraseñas con PBKDF2 (incluido en el JDK, sin librerías extra).
 * Formato guardado: iteraciones:salBase64:hashBase64
 */
public final class Seguridad {

    // 65536 iteraciones hacen lento el cálculo a propósito, lo que encarece los ataques de fuerza bruta;
    // el hash resultante mide 256 bits.
    private static final int ITERACIONES = 65536;
    private static final int LONGITUD = 256;
    // SecureRandom: generador aleatorio criptográficamente seguro (no predecible como Random).
    private static final SecureRandom RANDOM = new SecureRandom();
    // Alfabeto de los códigos: sin 0, O, 1 ni I para que no se confundan al dictarlos o escribirlos.
    private static final String CARACTERES_CODIGO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private Seguridad() {
    }

    /**
     * Genera el hash de una contraseña con una sal aleatoria de 16 bytes. Guardar las iteraciones y la sal
     * junto al hash permite verificarlo después y cambiar las iteraciones en el futuro sin romper
     * contraseñas existentes.
     */
    public static String hash(String password) {
        byte[] sal = new byte[16];
        RANDOM.nextBytes(sal);
        byte[] h = pbkdf2(password.toCharArray(), sal, ITERACIONES);
        return ITERACIONES + ":" + Base64.getEncoder().encodeToString(sal) + ":" + Base64.getEncoder().encodeToString(h);
    }

    /** Comprueba una contraseña: recalcula el hash con la misma sal e iteraciones guardadas y lo compara. */
    public static boolean verificar(String password, String guardado) {
        if (password == null || guardado == null) {
            return false;
        }
        String[] partes = guardado.split(":");
        if (partes.length != 3) {
            return false;
        }
        int it = Integer.parseInt(partes[0]);
        byte[] sal = Base64.getDecoder().decode(partes[1]);
        byte[] esperado = Base64.getDecoder().decode(partes[2]);
        byte[] actual = pbkdf2(password.toCharArray(), sal, it);
        // isEqual compara en tiempo constante: no revela por el tiempo de respuesta cuántos bytes coinciden.
        return java.security.MessageDigest.isEqual(esperado, actual);
    }

    /** Código corto y legible para que el paciente consulte su cita (sin 0/O ni 1/I). */
    public static String codigoCita() {
        return codigo(8);
    }

    // Código más largo (12 caracteres) para el acceso del paciente al portal.
    public static String codigoPortal() {
        return codigo(12);
    }

    /**
     * Token aleatorio de 32 bytes para el enlace de recuperación de contraseña, en Base64 apto para URL
     * (43 caracteres). Este token se envía al usuario; en la base solo se guarda su huella.
     */
    public static String generarTokenRecuperacion() {
        byte[] aleatorio = new byte[32];
        RANDOM.nextBytes(aleatorio);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(aleatorio);
    }

    /**
     * Calcula la huella SHA-256 del token. Si alguien lee la base, no puede usar las huellas para
     * recuperar cuentas. Rechaza tokens con formato inválido devolviendo null.
     */
    public static String huellaTokenRecuperacion(String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) return null;
        try {
            byte[] huella = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(huella);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("No se pudo verificar el enlace de recuperación.", e);
        }
    }

    // Arma un código eligiendo caracteres al azar del alfabeto seguro.
    private static String codigo(int longitud) {
        StringBuilder sb = new StringBuilder(longitud);
        for (int i = 0; i < longitud; i++) {
            sb.append(CARACTERES_CODIGO.charAt(RANDOM.nextInt(CARACTERES_CODIGO.length())));
        }
        return sb.toString();
    }

    // Calcula PBKDF2 con HMAC-SHA256, incluido en el JDK.
    private static byte[] pbkdf2(char[] password, byte[] sal, int iteraciones) {
        try {
            KeySpec spec = new PBEKeySpec(password, sal, iteraciones, LONGITUD);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo calcular el hash", e);
        }
    }
}
