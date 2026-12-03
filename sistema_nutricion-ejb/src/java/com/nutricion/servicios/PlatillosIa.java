package com.nutricion.servicios;

import com.nutricion.asistente.IaNoDisponibleException;
import com.nutricion.asistente.ProveedorJson;
import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.entidades.PlatilloPlan;
import com.nutricion.entidades.PorcionPlan;
import com.nutricion.entidades.TiempoComida;
import com.nutricion.servicios.CatalogoSmae.Alimento;
import com.nutricion.util.ReglaNegocioException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.json.Json;
import javax.json.JsonArray;
import javax.json.JsonException;
import javax.json.JsonObject;
import javax.json.JsonReader;
import javax.json.JsonValue;

/**
 * PLATILLOS Y AJUSTES CON IA (HU-27).
 *
 * Aquí viven dos usos de la IA, ambos con la misma regla: la IA PROPONE, Java VALIDA.
 *  1) Platillos: dadas las porciones ya calculadas, la IA redacta un platillo por tiempo de comida.
 *     Solo puede usar los alimentos que el sistema asignó (por código); no puede agregar ingredientes.
 *  2) Ajustes en lenguaje natural: "sin lácteos" se convierte en JSON ({excluirAlimentos, estilo, rechazar}).
 *     Si el nutriólogo pide tocar calorías o cantidades, la IA debe rechazar: eso se cambia en Cálculo dietético.
 *
 * Por qué pedimos CÓDIGOS (p. ej. "CEREAL") y no nombres libres: así Java puede comparar el conjunto exacto
 * de ingredientes contra lo esperado, sin interpretar texto.
 *
 * Conversación con la IA para proponer platillos y para entender ajustes en lenguaje natural.
 * La IA solo propone: todo lo que devuelve se valida en Java antes de usarse (HU-27).
 */
final class PlatillosIa {

    // Topes de tokens por tipo de llamada (el ajuste solo devuelve un JSON pequeño) y tiempo máximo de espera de la IA.
    private static final int MAX_TOKENS_PLATILLOS = 1500;
    private static final int MAX_TOKENS_AJUSTE = 300;
    private static final int SEGUNDOS = 30;

    /** Lo que Java entendió de un ajuste: alimentos a quitar y estilo, o el motivo por el que no se acepta. */
    // Si rechazo no es nulo, el ajuste no se aplica (por ejemplo, pidió cambiar calorías).
    static final class Ajuste {
        final Set<String> excluir;
        final String estilo;
        final String rechazo;

        Ajuste(Set<String> excluir, String estilo, String rechazo) {
            this.excluir = excluir;
            this.estilo = estilo;
            this.rechazo = rechazo;
        }
    }

    private PlatillosIa() { }

    // ------------------------------------------------------------------ platillos

    /** Mensaje de sistema de platillos: la IA no calcula nada, solo redacta con los alimentos recibidos. */
    static String sistemaPlatillos() {
        return "Eres un asistente de un nutriólogo en México que redacta platillos de cocina mexicana a partir de "
                + "porciones ya calculadas. No calculas calorías ni cantidades.\n\n"
                + "Para cada tiempo de comida recibes los alimentos con su código. Escribe UN platillo por tiempo que "
                + "use EXACTAMENTE esos alimentos, todos y solo esos, como ingredientes. Puedes mencionar sal, limón, chile, "
                + "ajo, cebolla, hierbas y especias. No agregues ningún otro alimento: ni aceite, azúcar, crema, queso, pan, "
                + "salsas, frutos secos ni otros ingredientes con calorías. Si una instrucción del nutriólogo no se puede "
                + "cumplir con esos alimentos, ignórala en lugar de agregar otros.\n\n"
                + "Nombre breve (máximo 60 caracteres) y descripción de una o dos oraciones (máximo 200 caracteres) con la "
                + "forma de prepararlo. No des consejos médicos ni de salud. No menciones cantidades ni calorías.\n\n"
                + "RESPONDE SOLO con un objeto JSON: {\"platillos\": [{\"tiempo\": \"DESAYUNO\", \"nombre\": \"...\", "
                + "\"descripcion\": \"...\", \"ingredientes\": [\"CODIGO\", ...]}, ...]} con un elemento por cada tiempo "
                + "recibido, y en \"ingredientes\" solo los códigos recibidos.";
    }

    /** Datos de este plan: por cada tiempo, los códigos de alimento con su medida, más el estilo pedido. */
    static String peticionPlatillos(PlanAlimenticio plan, AjustesPlan ajustes) {
        StringBuilder sb = new StringBuilder("Alimentos por tiempo de comida:\n");
        for (TiempoComida tiempo : TiempoComida.values()) {
            sb.append(tiempo.name()).append(':');
            for (PorcionPlan p : plan.porcionesDe(tiempo)) {
                sb.append("\n  - ").append(p.getCodigoAlimento()).append(" (").append(p.getAlimento())
                  .append(", ").append(p.getMedida()).append(')');
            }
            sb.append('\n');
        }
        if (ajustes != null && !ajustes.getEstilos().isEmpty()) {
            sb.append("\nIndicaciones de estilo del nutriólogo, a aplicar solo en cómo se preparan y combinan estos alimentos:\n");
            for (String estilo : ajustes.getEstilos()) {
                sb.append("- ").append(estilo).append('\n');
            }
        }
        return sb.toString();
    }

    /** Pide los platillos a la IA, valida la respuesta y, si no sirve, reintenta una vez diciéndole por qué. */
    static List<PlatilloPlan> proponer(ProveedorJson ia, PlanAlimenticio plan, Set<String> bloqueados, AjustesPlan ajustes) {
        String peticion = peticionPlatillos(plan, ajustes);
        ReglaNegocioException ultimo = null;
        // Hasta 2 intentos: si el primero no pasa la validación, se le dice a la IA el motivo exacto del rechazo.
        for (int intento = 0; intento < 2; intento++) {
            String usuario = ultimo == null ? peticion
                    : peticion + "\nTu respuesta anterior fue rechazada: " + ultimo.getMessage()
                    + "\nCorrígela y responde de nuevo solo con el JSON.";
            String contenido = llamar(ia, sistemaPlatillos(), usuario, MAX_TOKENS_PLATILLOS, SEGUNDOS);
            try {
                return interpretarPlatillos(contenido, plan, bloqueados);
            } catch (ReglaNegocioException e) {
                ultimo = e;
            }
        }
        throw new ReglaNegocioException("La IA no pudo proponer platillos válidos para este borrador. " + ultimo.getMessage()
                + " Inténtalo de nuevo o continúa solo con las porciones.");
    }

    /** Lee y valida la respuesta. Nada de lo que no pase estas reglas llega al borrador. */
    static List<PlatilloPlan> interpretarPlatillos(String contenido, PlanAlimenticio plan, Set<String> bloqueados) {
        JsonObject json = objeto(contenido);
        JsonValue valor = json.get("platillos");
        if (valor == null || valor.getValueType() != JsonValue.ValueType.ARRAY) {
            throw new ReglaNegocioException("La respuesta no trae la lista de platillos.");
        }
        Map<TiempoComida, PlatilloPlan> porTiempo = new EnumMap<>(TiempoComida.class);
        for (JsonValue v : (JsonArray) valor) {
            if (v.getValueType() != JsonValue.ValueType.OBJECT) {
                throw new ReglaNegocioException("Un platillo no tiene el formato esperado.");
            }
            JsonObject o = v.asJsonObject();
            TiempoComida tiempo = tiempoDe(texto(o, "tiempo"));
            if (porTiempo.containsKey(tiempo)) {
                throw new ReglaNegocioException("Hay más de un platillo para " + tiempo.getEtiqueta() + ".");
            }
            String nombre = limpiar(texto(o, "nombre"));
            String descripcion = limpiar(texto(o, "descripcion"));
            if (nombre.isEmpty() || descripcion.isEmpty()) {
                throw new ReglaNegocioException("El platillo de " + tiempo.getEtiqueta() + " no tiene nombre o descripción.");
            }
            if (nombre.length() > Platillos.MAXIMO_NOMBRE) {
                throw new ReglaNegocioException("El nombre del platillo de " + tiempo.getEtiqueta() + " es demasiado largo.");
            }
            // Una descripción demasiado larga no invalida el platillo: se recorta y se marca con puntos suspensivos.
            if (descripcion.length() > Platillos.MAXIMO_DESCRIPCION) {
                descripcion = descripcion.substring(0, Platillos.MAXIMO_DESCRIPCION - 1).trim() + "…";
            }
            Set<String> codigos = new LinkedHashSet<>();
            JsonValue ingredientes = o.get("ingredientes");
            if (ingredientes == null || ingredientes.getValueType() != JsonValue.ValueType.ARRAY) {
                throw new ReglaNegocioException("El platillo de " + tiempo.getEtiqueta() + " no lista sus ingredientes.");
            }
            for (JsonValue i : (JsonArray) ingredientes) {
                if (i.getValueType() != JsonValue.ValueType.STRING) {
                    throw new ReglaNegocioException("Un ingrediente de " + tiempo.getEtiqueta() + " no es un código.");
                }
                codigos.add(((javax.json.JsonString) i).getString().trim().toUpperCase(java.util.Locale.ROOT));
            }
            // Validación estricta: los ingredientes deben ser EXACTAMENTE los alimentos del tiempo (ni uno más ni uno menos).
            Set<String> esperados = Platillos.codigosDe(plan, tiempo);
            if (!codigos.equals(esperados)) {
                throw new ReglaNegocioException("Los ingredientes de " + tiempo.getEtiqueta() + " deben ser exactamente "
                        + esperados + " y llegaron " + codigos + ".");
            }
            List<String> etiquetas = new ArrayList<>();
            for (String c : codigos) {
                etiquetas.add(Alimento.valueOf(c).etiqueta);
            }
            porTiempo.put(tiempo, new PlatilloPlan(tiempo, nombre, descripcion, new ArrayList<>(codigos), etiquetas));
        }
        // Debe haber exactamente un platillo por cada tiempo de comida; si falta uno, la respuesta se rechaza.
        List<PlatilloPlan> resultado = new ArrayList<>();
        for (TiempoComida tiempo : TiempoComida.values()) {
            PlatilloPlan p = porTiempo.get(tiempo);
            if (p == null) {
                throw new ReglaNegocioException("Falta el platillo de " + tiempo.getEtiqueta() + ".");
            }
            resultado.add(p);
        }
        // Último filtro de seguridad: el texto libre (nombre y descripción) no puede nombrar alérgenos ni alimentos fuera del plan.
        Platillos.validarTextos(plan, resultado, bloqueados);
        return resultado;
    }

    // ------------------------------------------------------------------ ajustes

    /**
     * Mensaje de sistema para interpretar un ajuste: lista el catálogo con sus códigos para que la IA responda solo con códigos válidos,
     * y le ordena rechazar cambios de calorías, macros, cantidades o temas médicos.
     */
    static String sistemaAjuste() {
        StringBuilder sb = new StringBuilder("Conviertes una indicación de un nutriólogo sobre un plan de alimentación en JSON. ")
                .append("El nutriólogo puede pedir quitar alimentos o grupos (\"sin lácteos\", \"sin huevo\") o indicar cómo quiere los ")
                .append("platillos (\"más variedad en la cena\", \"platillos ligeros\"). No puedes cambiar las calorías, los ")
                .append("macronutrientes ni las cantidades.\n\nAlimentos del catálogo (código: nombre, grupo):\n");
        for (Alimento a : Alimento.values()) {
            sb.append("- ").append(a.name()).append(": ").append(a.etiqueta).append(", ").append(a.grupo.etiqueta).append('\n');
        }
        sb.append("\nRESPONDE SOLO con un objeto JSON: {\"excluirAlimentos\": [códigos a quitar, solo los que la indicación ")
          .append("pide quitar de forma clara], \"estilo\": \"indicación para los platillos en pocas palabras, o vacío\", ")
          .append("\"rechazar\": true|false, \"motivo\": \"si rechazar es true, por qué\"}. Pon rechazar en true si pide cambiar ")
          .append("calorías, macronutrientes o cantidades, si pide algo médico, o si no tiene relación con la alimentación.");
        return sb.toString();
    }

    /** La IA convierte la frase en datos; esta clase solo acepta códigos que existan en el catálogo SMAE. */
    static Ajuste interpretarAjuste(ProveedorJson ia, String instruccion) {
        return leerAjuste(llamar(ia, sistemaAjuste(), "Indicación del nutriólogo: " + instruccion, MAX_TOKENS_AJUSTE, SEGUNDOS));
    }

    /**
     * Valida el JSON del ajuste: si la IA marcó rechazar, devuelve el motivo; si no, solo acepta códigos que existen en el catálogo
     * y recorta el estilo al máximo permitido.
     */
    static Ajuste leerAjuste(String contenido) {
        JsonObject json = objeto(contenido);
        JsonValue rechazar = json.get("rechazar");
        if (rechazar != null && rechazar.getValueType() == JsonValue.ValueType.TRUE) {
            String motivo = limpiar(json.getString("motivo", ""));
            return new Ajuste(new HashSet<String>(), "", motivo.isEmpty() ? "La indicación no se puede aplicar a este plan." : motivo);
        }
        Set<String> excluir = new LinkedHashSet<>();
        JsonValue lista = json.get("excluirAlimentos");
        if (lista != null && lista.getValueType() == JsonValue.ValueType.ARRAY) {
            for (JsonValue v : (JsonArray) lista) {
                if (v.getValueType() != JsonValue.ValueType.STRING) {
                    continue;
                }
                String codigo = ((javax.json.JsonString) v).getString().trim().toUpperCase(java.util.Locale.ROOT);
                try {
                    Alimento.valueOf(codigo);
                    excluir.add(codigo);
                } catch (IllegalArgumentException e) {
                    // Si la IA "inventa" un alimento (p. ej. QUESO), se rechaza todo el ajuste en lugar de adivinar.
                    throw new ReglaNegocioException("La IA entendió un alimento que no está en el catálogo. Reformula el ajuste.");
                }
            }
        }
        String estilo = "";
        JsonValue e = json.get("estilo");
        if (e != null && e.getValueType() == JsonValue.ValueType.STRING) {
            estilo = limpiar(((javax.json.JsonString) e).getString());
            if (estilo.length() > AjustesPlan.MAXIMO_CARACTERES) {
                estilo = estilo.substring(0, AjustesPlan.MAXIMO_CARACTERES);
            }
        }
        return new Ajuste(excluir, estilo, null);
    }

    // ------------------------------------------------------------------ comunes

    /** Un ajuste que la IA rechazó (por ejemplo, pidió cambiar calorías) no se aplica: se avisa con el motivo. */
    static void exigirAplicable(Ajuste ajuste) {
        if (ajuste.rechazo != null) {
            throw new ReglaNegocioException("No se aplicó el ajuste: " + ajuste.rechazo
                    + " Para cambiar la meta o los macros usa Cálculo dietético.");
        }
    }

    /** Valida la indicación del nutriólogo antes de gastar una llamada a la IA y la devuelve limpia. */
    static String prepararAjuste(String instruccion, AjustesPlan ajustes, PlanAlimenticio actual) {
        String texto = limpiar(instruccion);
        if (texto.isEmpty()) {
            throw new ReglaNegocioException("Escribe el ajuste que quieres, por ejemplo «sin lácteos».");
        }
        if (texto.length() > AjustesPlan.MAXIMO_CARACTERES) {
            throw new ReglaNegocioException("El ajuste admite hasta " + AjustesPlan.MAXIMO_CARACTERES + " caracteres.");
        }
        // Límite de ajustes acumulados por borrador (evita llamadas infinitas a la IA).
        if (ajustes.getTotal() >= AjustesPlan.MAXIMO_AJUSTES) {
            throw new ReglaNegocioException("Llegaste al máximo de " + AjustesPlan.MAXIMO_AJUSTES
                    + " ajustes. Genera un borrador nuevo para empezar de cero.");
        }
        if (actual == null) {
            throw new ReglaNegocioException("Genera primero el borrador SMAE.");
        }
        return texto;
    }

    /** El cliente de IA configurado en Payara, o un error claro si falta. */
    static ProveedorJson proveedorConfigurado() {
        com.nutricion.asistente.IaClient cliente = com.nutricion.asistente.IaClient.configurado();
        if (cliente == null) {
            throw new ReglaNegocioException("La IA no está configurada. Agrega nutricion.ia.endpoint, nutricion.ia.apiKey "
                    + "y nutricion.ia.modelo en Payara (consulta el README).");
        }
        return cliente;
    }

    /**
     * Llama a la IA y traduce su falla técnica (sin conexión, tiempo agotado) a un mensaje claro para el usuario.
     */
    static String llamar(ProveedorJson ia, String sistema, String usuario, int maxTokens, int segundos) {
        try {
            return ia.completar(sistema, usuario, maxTokens, segundos);
        } catch (IaNoDisponibleException e) {
            throw new ReglaNegocioException("La IA no respondió. Inténtalo de nuevo en un momento.");
        }
    }

    /** Extrae el objeto JSON entre la primera '{' y la última '}' (el modelo a veces añade texto alrededor). */
    static JsonObject objeto(String contenido) {
        if (contenido == null) {
            throw new ReglaNegocioException("La IA no devolvió una respuesta.");
        }
        int ini = contenido.indexOf('{');
        int fin = contenido.lastIndexOf('}');
        if (ini < 0 || fin <= ini) {
            throw new ReglaNegocioException("La respuesta de la IA no está en el formato esperado.");
        }
        try (JsonReader lector = Json.createReader(new StringReader(contenido.substring(ini, fin + 1)))) {
            return lector.readObject();
        } catch (JsonException | IllegalStateException e) {
            throw new ReglaNegocioException("La respuesta de la IA no está en el formato esperado.");
        }
    }

    private static String texto(JsonObject o, String clave) {
        JsonValue v = o.get(clave);
        if (v == null || v.getValueType() != JsonValue.ValueType.STRING) {
            throw new ReglaNegocioException("Falta el campo «" + clave + "» en un platillo.");
        }
        return ((javax.json.JsonString) v).getString();
    }

    // Un tiempo de comida que no existe en el enum invalida la respuesta completa. Lo usan platillos y dieta.
    static TiempoComida tiempoDe(String texto) {
        try {
            return TiempoComida.valueOf(texto.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("La IA usó un tiempo de comida desconocido: «" + texto + "».");
        }
    }

    /** Sin caracteres de control ni espacios repetidos. */
    static String limpiar(String texto) {
        return texto == null ? "" : texto.replaceAll("[\\p{Cntrl}]+", " ").replaceAll("\\s+", " ").trim();
    }
}
