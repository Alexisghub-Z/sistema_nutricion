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

    /** Consejo nutricional concreto, temas médicos y suplementos. */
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
            "suplemento", "suplementos", "creatina", "quemador", "pastilla", "pastillas", "proteina en polvo");

    private static final List<String> PIDE_PERSONA = Arrays.asList(
            "hablar con una persona", "hablar con alguien", "hablar con un humano", "hablar con el nutriologo",
            "hablar con la nutriologa", "hablar con el doctor", "hablar con la doctora", "persona real",
            "un humano", "un asesor", "asesor", "agente", "operador", "quiero que me llamen",
            "llamenme", "pasame con", "comunicame con");

    private static final List<String> GESTION_CITA = Arrays.asList(
            "cancelar", "cancela", "cancelacion", "reagendar", "reprogramar", "cambiar mi cita", "cambiar la cita",
            "mover mi cita", "mover la cita", "cambiar de dia", "cambiar de hora", "no puedo asistir", "no voy a poder ir");

    private DetectorTemasClinicos() {
    }

    public static boolean esClinico(String mensaje) {
        return contiene(mensaje, CLINICAS);
    }

    public static boolean pidePersona(String mensaje) {
        return contiene(mensaje, PIDE_PERSONA);
    }

    public static boolean pideGestionarCita(String mensaje) {
        return contiene(mensaje, GESTION_CITA);
    }

    /** Minúsculas y sin acentos ni signos, con palabras separadas por un espacio. */
    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String s = Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        s = s.replaceAll("[^a-z0-9ñ ]", " ").replaceAll("\\s+", " ").trim();
        return s;
    }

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
