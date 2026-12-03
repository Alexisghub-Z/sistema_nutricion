package com.nutricion.asistente;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Reglas por palabras clave que deciden si un mensaje debe atenderlo una persona.
 * Se comparan sin acentos y por palabra completa. Es deliberadamente conservador:
 * ante la duda, se deriva (HU-35).
 */
public final class DetectorTemasClinicos {

    // Las tres listas son frases ya normalizadas (minúsculas, sin acentos). Si el mensaje contiene
    // cualquiera de ellas como palabra(s) completa(s), se activa la regla. Se amplían editando la lista.
    /** Consejo nutricional concreto, temas médicos y suplementos: el asistente NUNCA responde esto. */
    private static final List<String> CLINICAS = Arrays.asList(
            "que puedo comer", "que debo comer", "que como", "que ceno", "que desayuno", "cuantas calorias",
            "cuantos gramos", "cuanta proteina", "cambiar mi plan", "cambiar el plan", "ajustar mi plan",
            "modificar mi plan", "cambiar mi dieta", "mi dieta", "mi plan alimenticio",
            "diagnostico", "enfermedad", "sintoma", "sintomas", "me duele", "dolor", "mareo", "mareos",
            "nauseas", "vomito", "diarrea", "estrenimiento", "embarazo", "embarazada", "lactancia",
            "diabetes", "diabetica", "diabetico", "hipertension", "presion alta", "tiroides",
            "medicamento", "medicamentos", "medicina", "receta medica", "tratamiento medico", "interpreta",
            "mis analisis", "mis estudios", "mis resultados", "examen de sangre", "glucosa", "colesterol",
            "trigliceridos", "alergia", "alergico", "alergica", "intolerancia",
            // Señales de urgencia y condiciones que el nutriólogo pidió derivar siempre a una persona.
            "dolor de pecho", "no puedo respirar", "desmayo", "desmayarme", "sangrado", "fiebre", "celiaco",
            "celiaca", "celiaquia", "gastritis", "reflujo", "acidez", "anemia", "insulina", "hipoglucemia",
            "azucar en la sangre", "ayuno", "adelgazar rapido", "bajar de peso rapido",
            "suplemento", "suplementos", "creatina", "quemador", "pastilla", "pastillas", "proteina en polvo");

    /** Frases con las que el paciente pide hablar con un humano. */
    private static final List<String> PIDE_PERSONA = Arrays.asList(
            "hablar con una persona", "hablar con alguien", "hablar con un humano", "hablar con el nutriologo",
            "hablar con la nutriologa", "hablar con el doctor", "hablar con la doctora", "persona real",
            "un humano", "un asesor", "asesor", "agente", "operador", "quiero que me llamen",
            "llamenme", "pasame con", "comunicame con");

    /** Señales de urgencia: el asistente indica llamar al 911 o acudir a urgencias antes de cualquier otra respuesta. */
    private static final List<String> URGENCIAS = Arrays.asList(
            "dolor de pecho", "no puedo respirar", "me falta el aire", "desmayo", "desmayarme", "sangrado",
            "sangra mucho", "fiebre alta", "convulsion", "convulsiones");

    /** true si el mensaje describe una posible urgencia médica. */
    public static boolean esUrgencia(String mensaje) {
        return contiene(mensaje, URGENCIAS);
    }

    /** Frases de agendar/cambiar/cancelar cita: aún no se automatizan, las atiende una persona. */
    private static final List<String> GESTION_CITA = Arrays.asList(
            "cancelar", "cancela", "cancelacion", "reagendar", "reprogramar", "cambiar mi cita", "cambiar la cita",
            "mover mi cita", "mover la cita", "cambiar de dia", "cambiar de hora", "no puedo asistir", "no voy a poder ir",
            "adelantar mi cita", "adelantar la cita", "posponer", "posponer mi cita");

    // Solo métodos estáticos: no se instancia.
    private DetectorTemasClinicos() {
    }

    /** ¿El mensaje habla de salud o de un consejo de alimentación concreto? */
    public static boolean esClinico(String mensaje) {
        return contiene(mensaje, CLINICAS);
    }

    /** ¿El paciente pide expresamente a una persona? */
    public static boolean pidePersona(String mensaje) {
        return contiene(mensaje, PIDE_PERSONA);
    }

    /** ¿Quiere cancelar, reagendar o mover una cita? */
    public static boolean pideGestionarCita(String mensaje) {
        return contiene(mensaje, GESTION_CITA);
    }

    /** Minúsculas y sin acentos ni signos, con palabras separadas por un espacio. */
    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        // NFD separa la letra de su acento ("é" = "e" + marca) y luego se borran las marcas: "dolór" = "dolor".
        String s = Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        // Todo lo que no sea letra, número o espacio se vuelve espacio (quita signos); luego se colapsan espacios.
        s = s.replaceAll("[^a-z0-9ñ ]", " ").replaceAll("\\s+", " ").trim();
        return s;
    }

    /** Busca cada frase rodeada de espacios, para que sea palabra completa ("pan" no coincide con "panela"). */
    private static boolean contiene(String mensaje, List<String> frases) {
        String m = " " + normalizar(mensaje) + " ";
        for (String frase : frases) {
            if (m.contains(" " + frase + " ")) {
                return true;
            }
        }
        return false;
    }
}
