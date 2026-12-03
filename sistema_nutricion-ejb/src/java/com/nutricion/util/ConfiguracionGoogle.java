package com.nutricion.util;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Properties;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Configuración del servidor y protección de los tokens en MySQL. */
// Los datos se leen de las propiedades JVM existentes o del archivo privado del dominio Payara.
public final class ConfiguracionGoogle {

    private static final String PREFIJO = "nutricion.google.";
    private static final String[] CAMPOS = {"clientId", "clientSecret", "redirectUri", "clave"};
    // AES-GCM usa un vector de inicialización (IV) de 12 bytes, nuevo y aleatorio en cada cifrado.
    private static final int LONGITUD_IV = 12;
    private static final SecureRandom ALEATORIO = new SecureRandom();
    private final String cliente;
    private final String secreto;
    private final URI retorno;
    private final SecretKeySpec clave;

    private ConfiguracionGoogle(String cliente, String secreto, URI retorno, byte[] clave) {
        this.cliente = cliente;
        this.secreto = secreto;
        this.retorno = retorno;
        this.clave = new SecretKeySpec(clave, "AES");
    }

    /**
     * Lee y valida la configuración. Devuelve null si falta algún dato o es inválido, y entonces la
     * integración con Calendar queda deshabilitada en lugar de fallar.
     */
    public static ConfiguracionGoogle cargar() {
        Properties datos = leerPropiedades();
        String cliente = datos.getProperty(PREFIJO + "clientId", "").trim();
        String secreto = datos.getProperty(PREFIJO + "clientSecret", "").trim();
        try {
            URI retorno = URI.create(datos.getProperty(PREFIJO + "redirectUri", "").trim());
            byte[] clave = Base64.getDecoder().decode(datos.getProperty(PREFIJO + "clave", "").trim());
            // La URL de retorno debe terminar en /api/google/callback, sin usuario, parámetros ni fragmento, y
            // usar HTTPS; solo se admite HTTP en localhost para pruebas.
            boolean local = "localhost".equals(retorno.getHost()) || "127.0.0.1".equals(retorno.getHost());
            boolean valido = retorno.getHost() != null && retorno.getUserInfo() == null
                    && retorno.getQuery() == null && retorno.getFragment() == null
                    && retorno.getPath().endsWith("/api/google/callback")
                    && ("https".equals(retorno.getScheme()) || (local && "http".equals(retorno.getScheme())));
            // La clave AES debe medir exactamente 32 bytes (AES-256).
            return cliente.isEmpty() || secreto.isEmpty() || clave.length != 32 || !valido
                    ? null : new ConfiguracionGoogle(cliente, secreto, retorno, clave);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Reúne los datos de Google: primero las propiedades JVM del servidor; si no hay ninguna, lee el archivo
     * nutrivida-calendar.properties de la carpeta config del dominio Payara. Devuelve vacío si no hay nada.
     */
    private static Properties leerPropiedades() {
        Properties datos = new Properties();
        for (String campo : CAMPOS) {
            String nombre = PREFIJO + campo;
            String valor = System.getProperty(nombre, "").trim();
            if (!valor.isEmpty()) {
                datos.setProperty(nombre, valor);
            }
        }
        String raiz = System.getProperty("com.sun.aas.instanceRoot", "");
        // Una instalación que usa propiedades JVM conserva el mismo cliente y la misma clave.
        if (!datos.isEmpty() || raiz.isEmpty()) {
            return datos;
        }
        try (InputStream archivo = Files.newInputStream(Paths.get(raiz, "config", "nutrivida-calendar.properties"))) {
            datos.load(archivo);
            return datos;
        } catch (IOException | IllegalArgumentException | SecurityException e) {
            return new Properties();
        }
    }

    /**
     * Cifra un token con AES-GCM. El resultado en Base64 contiene el IV seguido del texto cifrado, para
     * poder descifrarlo después.
     */
    public String cifrar(String token, long consultorio) {
        byte[] iv = new byte[LONGITUD_IV];
        ALEATORIO.nextBytes(iv);
        try {
            byte[] cifrado = cifrador(Cipher.ENCRYPT_MODE, iv, consultorio)
                    .doFinal(token.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + cifrado.length)
                    .put(iv).put(cifrado).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo guardar la autorización de Calendar.");
        }
    }

    /**
     * Proceso inverso: separa el IV del contenido y descifra. Si el dato fue alterado o pertenece a otro
     * consultorio, GCM lo detecta y lanza un error.
     */
    public String descifrar(String tokenCifrado, long consultorio) {
        ByteBuffer buffer = ByteBuffer.wrap(Base64.getDecoder().decode(tokenCifrado));
        byte[] iv = new byte[LONGITUD_IV];
        buffer.get(iv);
        byte[] cifrado = new byte[buffer.remaining()];
        buffer.get(cifrado);
        try {
            return new String(cifrador(Cipher.DECRYPT_MODE, iv, consultorio).doFinal(cifrado),
                    StandardCharsets.UTF_8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo leer la autorización de Calendar.");
        }
    }

    /**
     * Prepara el cifrador AES/GCM con etiqueta de autenticación de 128 bits. El id del consultorio se usa
     * como dato asociado (AAD): un token cifrado para un consultorio no puede descifrarse como si fuera de
     * otro.
     */
    private Cipher cifrador(int modo, byte[] iv, long consultorio) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(modo, clave, new GCMParameterSpec(128, iv));
        cipher.updateAAD(ByteBuffer.allocate(Long.BYTES).putLong(consultorio).array());
        return cipher;
    }

    // Getters de la configuración leída.
    public String getCliente() { return cliente; }
    public String getSecreto() { return secreto; }
    public URI getRetorno() { return retorno; }
}
