package com.nutricion.util;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Locale;
import java.util.logging.Logger;

/** Archivos clínicos bajo un directorio privado de Payara. */
// Clase de utilidad: final y con constructor privado para que nadie la instancie; todos sus métodos
// son estáticos.
public final class AlmacenArchivos {

    // Tamaño máximo permitido por archivo: 10 MB.
    public static final long TAMANO_MAXIMO = 10 * 1024 * 1024;
    private static final Logger LOG = Logger.getLogger(AlmacenArchivos.class.getName());
    // Primeros 8 bytes que tiene todo archivo PNG válido (su firma o número mágico).
    private static final byte[] FIRMA_PNG = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};

    private AlmacenArchivos() {
    }

    /**
     * Calcula la ruta en disco de un archivo a partir de su clave UUID. Solo acepta claves con formato
     * UUID: así es imposible escapar del directorio con rutas como ../ (path traversal).
     */
    public static Path ubicacion(String clave) {
        if (!clave.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")) {
            throw new IllegalArgumentException("Identificador de archivo inválido.");
        }
        // El directorio se puede configurar con la propiedad nutricion.adjuntos.dir; si no, se usa una carpeta
        // privada dentro del dominio de Payara (fuera de la aplicación web, para que no sea descargable
        // directamente).
        String configurada = System.getProperty("nutricion.adjuntos.dir");
        Path raiz = configurada == null || configurada.trim().isEmpty()
                ? Paths.get(System.getProperty("com.sun.aas.instanceRoot"), "data", "nutricion-adjuntos")
                : Paths.get(configurada);
        // Se normaliza la ruta y se le añade la clave como nombre de archivo.
        return raiz.toAbsolutePath().normalize().resolve(clave);
    }

    /**
     * Limpia el nombre que envió el navegador: quita cualquier ruta de carpeta (algunos navegadores envían
     * la ruta completa) y rechaza nombres vacíos, demasiado largos o con caracteres de control.
     */
    public static String nombreValido(String enviado) {
        if (enviado == null) {
            throw new ReglaNegocioException("Selecciona un archivo.");
        }
        String nombre = enviado.substring(Math.max(enviado.lastIndexOf('/'), enviado.lastIndexOf('\\')) + 1).trim();
        if (nombre.isEmpty() || nombre.length() > 255 || nombre.chars().anyMatch(Character::isISOControl)) {
            throw new ReglaNegocioException("Escribe un nombre de archivo válido de hasta 255 caracteres.");
        }
        return nombre;
    }

    /**
     * Valida y guarda un archivo subido. Comprueba tamaño, verifica el tipo real leyendo los primeros
     * bytes (no confía en la extensión) y copia el contenido al destino. Devuelve el tipo MIME detectado.
     */
    public static String guardar(Path destino, String nombre, InputStream origen, long tamano, boolean soloImagen)
            throws IOException {
        if (origen == null || tamano <= 0) {
            throw new ReglaNegocioException("Selecciona un archivo con contenido.");
        }
        if (tamano > TAMANO_MAXIMO) {
            throw new ReglaNegocioException("El archivo supera el límite de 10 MB.");
        }
        // mark/reset: se leen los primeros 8 bytes para identificar el tipo y luego se regresa al inicio para
        // copiar el archivo completo.
        BufferedInputStream entrada = new BufferedInputStream(origen);
        entrada.mark(8);
        String tipo = tipoValido(nombre, entrada.readNBytes(8));
        entrada.reset();
        // Las fotografías de progreso solo pueden ser imágenes.
        if (soloImagen && "application/pdf".equals(tipo)) {
            throw new ReglaNegocioException("Las fotografías de progreso deben ser JPG o PNG.");
        }

        Files.createDirectories(destino.getParent());
        // CREATE_NEW falla si el archivo ya existe: nunca se sobrescribe un adjunto.
        OutputStream nuevo = Files.newOutputStream(destino, StandardOpenOption.CREATE_NEW);
        try (OutputStream salida = nuevo) {
            // Copia en bloques de 8 KB contando los bytes: si llegan más o menos de los declarados, la carga se
            // considera inválida.
            byte[] bloque = new byte[8192];
            long total = 0;
            int leidos;
            while ((leidos = entrada.read(bloque)) != -1) {
                total += leidos;
                if (total > tamano) {
                    throw new IOException("Tamaño del adjunto inconsistente.");
                }
                salida.write(bloque, 0, leidos);
            }
            if (total != tamano) {
                throw new IOException("Carga de adjunto incompleta.");
            }
        // Ante cualquier error se borra el archivo parcial para no dejar basura en disco y se relanza la
        // excepción.
        } catch (IOException | RuntimeException e) {
            borrar(destino);
            throw e;
        }
        return tipo;
    }

    /**
     * Determina el tipo MIME exigiendo que la extensión y el contenido coincidan: PDF empieza con %PDF-,
     * PNG con su firma de 8 bytes y JPEG con FF D8 FF. Así se evita subir, por ejemplo, un ejecutable
     * renombrado como .pdf.
     */
    private static String tipoValido(String nombre, byte[] firma) {
        String minusculas = nombre.toLowerCase(Locale.ROOT);
        if (minusculas.endsWith(".pdf") && new String(firma, StandardCharsets.US_ASCII).startsWith("%PDF-")) {
            return "application/pdf";
        }
        if (minusculas.endsWith(".png") && Arrays.equals(firma, FIRMA_PNG)) {
            return "image/png";
        }
        if ((minusculas.endsWith(".jpg") || minusculas.endsWith(".jpeg")) && firma.length >= 3
                && firma[0] == (byte) 0xff && firma[1] == (byte) 0xd8 && firma[2] == (byte) 0xff) {
            return "image/jpeg";
        }
        throw new ReglaNegocioException("Adjunta un PDF, JPG o PNG cuyo contenido coincida con la extensión.");
    }

    /**
     * Borra un archivo si existe. Si falla, solo se registra una advertencia (sin datos del paciente) para
     * no interrumpir la operación.
     */
    public static void borrar(Path destino) {
        try {
            Files.deleteIfExists(destino);
        } catch (IOException e) {
            LOG.warning("No se pudo borrar un archivo de adjuntos sin referencia.");
        }
    }
}
