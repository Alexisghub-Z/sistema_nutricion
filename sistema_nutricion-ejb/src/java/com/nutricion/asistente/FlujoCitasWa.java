package com.nutricion.asistente;

import java.util.Arrays;
import java.util.List;

/**
 * Reglas puras del flujo de citas por WhatsApp (HU-30 a HU-34): qué quiere decir el paciente y cómo
 * interpreta sus respuestas cortas. No toca base de datos ni red, así que se prueba sin servidor.
 */
public final class FlujoCitasWa {

    /** Lo que el paciente quiere hacer con su cita. */
    public enum Intencion { AGENDAR, CANCELAR, REAGENDAR, NINGUNA }

    // Se revisan en este orden: reagendar antes que cancelar y agendar, porque «cambiar mi cita» no es una cita nueva.
    private static final List<String> REAGENDAR = Arrays.asList(
            "reagendar", "reprogramar", "cambiar mi cita", "cambiar la cita", "mover mi cita", "mover la cita",
            "cambiar de dia", "cambiar de hora", "cambiar fecha", "otro dia", "otra hora");
    // Frases de cancelación (la lista de reagendar se revisa antes, como se indicó arriba).
    private static final List<String> CANCELAR = Arrays.asList(
            "cancelar", "cancela", "cancelacion", "ya no voy", "no puedo asistir", "no voy a poder ir");
    // Frases para pedir una cita nueva.
    private static final List<String> AGENDAR = Arrays.asList(
            "agendar", "agendo", "agenda una", "reservar", "reserva una", "apartar", "quiero una cita",
            "necesito una cita", "pedir cita", "programar una cita", "nueva cita", "sacar cita", "dar cita");
    // Respuestas cortas de sí y no; se comparan con el texto ya normalizado (ver DetectorTemasClinicos.normalizar).
    private static final List<String> SI = Arrays.asList("si", "s", "confirmo", "confirmar", "ok", "claro", "acepto");
    private static final List<String> NO = Arrays.asList("no", "n", "no gracias");

    // Constructor privado: la clase solo tiene métodos estáticos y no se instancia.
    private FlujoCitasWa() { }

    /** Intención de cita del mensaje, o NINGUNA si no pide nada relacionado con citas. */
    public static Intencion intencion(String texto) {
        String n = DetectorTemasClinicos.normalizar(texto);
        if (contieneFrase(n, REAGENDAR)) {
            return Intencion.REAGENDAR;
        }
        if (contieneFrase(n, CANCELAR)) {
            return Intencion.CANCELAR;
        }
        if (contieneFrase(n, AGENDAR)) {
            return Intencion.AGENDAR;
        }
        return Intencion.NINGUNA;
    }

    /** Respuesta afirmativa corta: «sí», «ok», «confirmo»... */
    public static boolean esSi(String texto) {
        return SI.contains(DetectorTemasClinicos.normalizar(texto));
    }

    /** Respuesta negativa corta: «no», «n». */
    public static boolean esNo(String texto) {
        return NO.contains(DetectorTemasClinicos.normalizar(texto));
    }

    /**
     * Número de opción que eligió el paciente (1 a {@code maximo}), o -1 si no es una opción válida.
     */
    public static int opcion(String texto, int maximo) {
        String n = DetectorTemasClinicos.normalizar(texto);
        if (!n.matches("\\d{1,2}")) {
            return -1;
        }
        int valor = Integer.parseInt(n);
        return valor >= 1 && valor <= maximo ? valor : -1;
    }

    // Frase completa dentro del mensaje normalizado: «agendar» no debe activarse dentro de otra palabra.
    private static boolean contieneFrase(String normalizado, List<String> frases) {
        String buscado = " " + normalizado + " ";
        for (String frase : frases) {
            if (buscado.contains(" " + frase + " ")) {
                return true;
            }
        }
        return false;
    }
}
