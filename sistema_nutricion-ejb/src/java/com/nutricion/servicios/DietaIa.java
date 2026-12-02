package com.nutricion.servicios;

import com.nutricion.asistente.DetectorTemasClinicos;
import com.nutricion.asistente.ProveedorJson;
import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.entidades.PorcionPlan;
import com.nutricion.entidades.TiempoComida;
import com.nutricion.servicios.CatalogoSmae.Alimento;
import com.nutricion.servicios.CatalogoSmae.Grupo;
import com.nutricion.util.ReglaNegocioException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.json.JsonArray;
import javax.json.JsonNumber;
import javax.json.JsonObject;
import javax.json.JsonString;
import javax.json.JsonValue;

/**
 * DIETA ELEGIDA POR LA IA (HU-25 y HU-27), "como en paulnutriologo".
 *
 * Reparto de trabajo (la idea central para explicar en la defensa):
 *   - JAVA calcula CUÁNTO: la meta de kcal/macros y los equivalentes SMAE por grupo y tiempo de comida
 *     (eso lo hace GeneradorPlanes, determinista y auditable).
 *   - LA IA decide CON QUÉ: qué alimentos concretos y qué medidas caseras cubren esos equivalentes.
 *   - JAVA VUELVE A VALIDAR: la suma de lo que propuso la IA debe cuadrar exacto, y ningún alimento puede
 *     contradecir las alergias/restricciones del paciente. Si no cuadra, se reintenta UNA vez diciéndole
 *     a la IA qué falló; si aun así no cuadra, se muestra al nutriólogo con alertas y NO se puede aprobar.
 *
 * Así la IA nunca decide la parte clínica (calorías y reparto), y un error suyo no llega al paciente.
 * Flujo: {@link #generar} -> sistema()/peticion() (prompts) -> IA -> interpretar() (valida) -> armar() (borrador).
 *
 * La IA elige los alimentos concretos de la dieta. Java ya calculó cuántos equivalentes de cada grupo
 * van en cada tiempo de comida; la IA solo decide con qué alimentos y medidas caseras se cumplen. Todo
 * lo que devuelve se valida aquí: la suma por grupo y tiempo debe cuadrar exacta y ningún alimento puede
 * nombrar algo restringido para el paciente.
 */
final class DietaIa {

    // Tope de tokens de la respuesta y tiempo máximo de espera (segundos) de cada llamada a la IA.
    static final int MAX_TOKENS = 2500;
    static final int SEGUNDOS = 60;
    private static final int MAXIMO_ALIMENTOS_POR_TIEMPO = 12;
    // Máximo de alimentos por tiempo que se aceptan y de términos prohibidos que se listan en el prompt (para no exceder el tamaño del mensaje).
    // Aunque el prompt se recorte, Java revisa TODOS los términos bloqueados al validar la respuesta.
    private static final int MAXIMO_TERMINOS_EN_PROMPT = 60;

    // Constantes de seguridad: topes para que una respuesta absurda (o un ataque por prompt) no inunde la pantalla.
    /** Más equivalencias verificadas para los grupos donde la IA suele confundir peso crudo y cocido. */
    private static final Map<Grupo, String[]> REFERENCIAS_EXTRA = new EnumMap<>(Grupo.class);

    static {
        REFERENCIAS_EXTRA.put(Grupo.CEREAL, new String[]{"Pan de caja: 1 rebanada", "Pasta cocida: 1/2 taza",
            "Avena cocida: 1/2 taza", "Papa cocida: 1/2 pieza chica", "Bolillo sin migajón: 1/3 de pieza",
            "Galletas saladas: 4 piezas"});
        REFERENCIAS_EXTRA.put(Grupo.LEGUMINOSA, new String[]{"Garbanzo cocido: 1/2 taza", "Haba cocida: 1/2 taza"});
    }

    /**
     * Un alimento cuya medida por equivalente es conocida y verificada. Si la IA lo nombra, Java calcula la
     * medida que corresponde a los equivalentes en lugar de fiarse de la que escribió la IA.
     */
    private static final class Conocida {
        final Grupo grupo;          // grupo SMAE al que pertenece (CEREAL, FRUTA...)
        final Alimento alimento;    // alimento del catálogo, o null si es una equivalencia extra
        final int numerador;        // medida de 1 equivalente = numerador/denominador de "unidad"
        final int denominador;      // (p. ej. pasta cocida: 1/2 taza)
        final String unidad;

        Conocida(Grupo grupo, Alimento alimento, int numerador, int denominador, String unidad) {
            this.grupo = grupo;
            this.alimento = alimento;
            this.numerador = numerador;
            this.denominador = denominador;
            this.unidad = unidad;
        }

        /** Medida casera para N medios de equivalente (p. ej. 3 medios de tortilla = "1 1/2 piezas"), calculada por Java. */
        String medida(int medios) {
            if (alimento != null) {
                return alimento.medida(medios);
            }
            int cantidad = numerador * medios;
            int divisor = denominador * 2;
            int enteros = cantidad / divisor;
            int resto = cantidad % divisor;
            String medida = Integer.toString(enteros);
            if (resto != 0) {
                int comun = mcd(resto, divisor);
                medida = (enteros == 0 ? "" : enteros + " ") + resto / comun + "/" + divisor / comun;
            }
            return medida + " " + (enteros > 0 && cantidad > divisor ? unidad + "s" : unidad);
        }

        /** Máximo común divisor, para simplificar fracciones (2/4 pasa a 1/2). */
        private static int mcd(int a, int b) {
            return b == 0 ? a : mcd(b, a % b);
        }
    }

    /**
     * Por qué existe: gpt-4o-mini acierta los alimentos pero se equivoca en las medidas (mezcla peso crudo y
     * cocido). Si el alimento está aquí, Java ignora la medida de la IA y calcula la correcta desde la tabla SMAE.
     * Se indexa por nombre sin acentos ni mayúsculas para tolerar "Tortilla de maíz" / "tortilla de maiz".
     */
    /** Por nombre normalizado: los 16 alimentos del catálogo y las equivalencias extra de la tabla de referencia. */
    private static final Map<String, Conocida> CONOCIDAS = new HashMap<>();

    static {
        for (Alimento a : Alimento.values()) {
            for (String termino : CatalogoSmae.terminosDe(a)) {
                CONOCIDAS.put(DetectorTemasClinicos.normalizar(termino), new Conocida(a.grupo, a, 0, 0, ""));
            }
        }
        extra(Grupo.CEREAL, 1, 1, "rebanada", "Pan de caja");
        extra(Grupo.CEREAL, 1, 2, "taza", "Pasta cocida", "Pasta");
        extra(Grupo.CEREAL, 1, 2, "taza", "Avena cocida");
        extra(Grupo.CEREAL, 1, 2, "pieza", "Papa cocida", "Papa");
        extra(Grupo.CEREAL, 1, 3, "pieza", "Bolillo sin migajón");
        extra(Grupo.CEREAL, 4, 1, "pieza", "Galletas saladas");
        extra(Grupo.LEGUMINOSA, 1, 2, "taza", "Garbanzo cocido", "Garbanzos");
        extra(Grupo.LEGUMINOSA, 1, 2, "taza", "Haba cocida", "Habas");
    }

    /** Registra una equivalencia extra con varios nombres posibles (p. ej. "Pasta cocida" y "Pasta"). */
    private static void extra(Grupo grupo, int numerador, int denominador, String unidad, String... nombres) {
        for (String nombre : nombres) {
            CONOCIDAS.put(DetectorTemasClinicos.normalizar(nombre), new Conocida(grupo, null, numerador, denominador, unidad));
        }
    }

    private DietaIa() { }

    /**
     * Lo que la IA propuso, ya validado: porciones listas para el plan, discrepancias (equivalentes que no
     * cuadran, corregibles) y violaciones (alimentos restringidos, nunca aceptables).
     */
    static final class Resultado {
        final List<PorcionPlan> porciones;
        final List<String> discrepancias;
        final List<String> violaciones;

        Resultado(List<PorcionPlan> porciones, List<String> discrepancias, List<String> violaciones) {
            this.porciones = porciones;
            this.discrepancias = discrepancias;
            this.violaciones = violaciones;
        }

        boolean limpio() { return discrepancias.isEmpty() && violaciones.isEmpty(); }
    }

    /** Un renglón tal como lo escribió la IA (todavía sin confiar): grupo, medios de equivalente, alimento y medida. */
    private static final class Propuesta {
        final Grupo grupo;
        final int medios;
        final String alimento;
        final String medida;

        Propuesta(Grupo grupo, int medios, String alimento, String medida) {
            this.grupo = grupo;
            this.medios = medios;
            this.alimento = alimento;
            this.medida = medida;
        }
    }

    // ------------------------------------------------------------------ lo que Java pide

    // Se trabaja en "medios" (enteros) en vez de decimales: 1.5 equivalentes = 3 medios. Evita errores de redondeo al sumar.
    /** Equivalentes (en medios) que Java calculó por tiempo de comida y grupo. */
    static Map<TiempoComida, Map<Grupo, Integer>> distribucionDe(PlanAlimenticio base) {
        Map<TiempoComida, Map<Grupo, Integer>> distribucion = new EnumMap<>(TiempoComida.class);
        for (TiempoComida tiempo : TiempoComida.values()) {
            distribucion.put(tiempo, new EnumMap<Grupo, Integer>(Grupo.class));
        }
        for (PorcionPlan porcion : base.getPorciones()) {
            distribucion.get(porcion.getTiempo()).merge(grupoDe(porcion), porcion.getMediosEquivalentes(), Integer::sum);
        }
        return distribucion;
    }

    /** Grupo SMAE de una porción: de su código LIBRE_x si la eligió la IA, o del catálogo si no. */
    static Grupo grupoDe(PorcionPlan porcion) {
        if (porcion.isLibre()) {
            return Grupo.valueOf(porcion.getCodigoAlimento().substring(PorcionPlan.PREFIJO_LIBRE.length()));
        }
        return Alimento.valueOf(porcion.getCodigoAlimento()).grupo;
    }

    // ------------------------------------------------------------------ prompts

    /**
     * Mensaje de SISTEMA: las reglas fijas que la IA debe obedecer (restricciones del paciente primero, luego
     * la regla de que la suma cuadre, las medidas de referencia SMAE y el estilo de cocina mexicana casera).
     * Las restricciones van con "prioridad máxima" porque son seguridad del paciente (alergias).
     */
    static String sistema(Set<String> bloqueados) {
        StringBuilder sb = new StringBuilder();
        sb.append("Eres el asistente de un nutriólogo en México. Propones los ALIMENTOS CONCRETOS de una dieta, "
                + "respetando EXACTAMENTE el número de equivalentes del Sistema Mexicano de Alimentos Equivalentes (SMAE) "
                + "que se indica para cada grupo en cada tiempo de comida. NO cambias el número de equivalentes: "
                + "solo eliges con qué alimentos se cumplen.\n");
        if (!bloqueados.isEmpty()) {
            sb.append("\nRESTRICCIONES DEL PACIENTE (prioridad máxima, sin excepciones). Alimentos PROHIBIDOS: ");
            int n = 0;
            for (String termino : bloqueados) {
                if (n++ >= MAXIMO_TERMINOS_EN_PROMPT) {
                    break;
                }
                sb.append(n > 1 ? ", " : "").append(termino);
            }
            sb.append(". No uses esos alimentos ni nada que los contenga, por poco que sea. Ante la duda, no lo uses.\n");
        }
        sb.append("\nREGLAS OBLIGATORIAS:\n"
                + "1. En cada tiempo, la suma de \"equivalentes\" de cada grupo debe ser IGUAL a lo pedido. Ni más ni menos.\n"
                + "2. No agregues grupos que no se pidieron ni omitas los que sí.\n"
                + "3. Varios alimentos pueden cubrir un grupo (3 de cereal = 1 pan + 2 tortillas), pero la suma debe cuadrar.\n"
                + "4. Los equivalentes son múltiplos de 0.5. La medida debe corresponder a esos equivalentes "
                + "(2 de cereales ≈ 2 tortillas, no 1).\n"
                + "5. Prefiere medidas caseras (piezas, tazas, cucharadas). Para arroz, pasta, avena, frijol y lenteja usa "
                + "siempre tazas COCIDAS, nunca gramos crudos.\n");
        sb.append("\nPORCIONES: 1 equivalente de cada grupo equivale a una de estas medidas:\n");
        for (Grupo grupo : Grupo.values()) {
            List<String> medidas = new ArrayList<>();
            for (Alimento alimento : Alimento.values()) {
                if (alimento.grupo == grupo) {
                    medidas.add(alimento.etiqueta + ": " + alimento.medida(2));
                }
            }
            String[] extra = REFERENCIAS_EXTRA.get(grupo);
            if (extra != null) {
                for (String e : extra) {
                    medidas.add(e);
                }
            }
            sb.append("- ").append(grupo.name()).append(" (").append(grupo.etiqueta).append("): ")
              .append(medidas.isEmpty() ? "usa la medida casera del SMAE" : String.join("; ", medidas)).append('\n');
        }
        sb.append("\nCOHERENCIA: cada tiempo debe ser un platillo real y apetitoso que combine entre sí; no metas un "
                + "alimento solo para cumplir un equivalente. Los platillos dulces llevan fruta, lácteo y cereal, no verduras "
                + "saladas. Cantidades realistas (nada de \"5 tazas de lechuga\"): si hace falta mucho, repártelo entre dos "
                + "alimentos del mismo grupo. Platillos SENCILLOS, caseros y del día a día de la cocina mexicana, con pocos "
                + "ingredientes. No des consejos médicos.\n"
                + "\nResponde ÚNICAMENTE con un objeto JSON válido con la forma que indica el usuario.");
        return sb.toString();
    }

    /**
     * Mensaje de USUARIO: los datos de ESTE paciente (meta, equivalentes por tiempo, indicaciones del
     * nutriólogo) y la forma exacta del JSON que esperamos de vuelta.
     */
    static String peticion(PlanAlimenticio base, Map<TiempoComida, Map<Grupo, Integer>> pedido, List<String> estilos) {
        StringBuilder sb = new StringBuilder();
        sb.append("Meta diaria: ").append(cifra(base.getMetaKcal())).append(" kcal · proteína ")
          .append(cifra(base.getMetaProteinas())).append(" g · grasa ").append(cifra(base.getMetaLipidos()))
          .append(" g · carbohidratos ").append(cifra(base.getMetaCarbohidratos())).append(" g.\n\n")
          .append("Tiempos de comida y equivalentes que DEBES cumplir en cada uno (grupo: equivalentes):\n");
        for (TiempoComida tiempo : TiempoComida.values()) {
            sb.append("- ").append(tiempo.name()).append(": ");
            List<String> partes = new ArrayList<>();
            for (Map.Entry<Grupo, Integer> e : pedido.get(tiempo).entrySet()) {
                if (e.getValue() > 0) {
                    partes.add(e.getKey().name() + " " + equivalentes(e.getValue()));
                }
            }
            sb.append(partes.isEmpty() ? "sin equivalentes" : String.join(", ", partes)).append('\n');
        }
        if (estilos != null && !estilos.isEmpty()) {
            sb.append("\nIndicaciones del nutriólogo para esta dieta (cúmplelas sin cambiar los equivalentes):\n");
            for (String estilo : estilos) {
                sb.append("- ").append(estilo).append('\n');
            }
        }
        sb.append("\nAporte de 1 equivalente por grupo: ");
        List<String> aportes = new ArrayList<>();
        for (Grupo g : Grupo.values()) {
            aportes.add(g.name() + " = " + g.kcal + " kcal, " + g.carbohidratos + " g HCO, " + g.proteinas + " g prot, "
                    + g.lipidos + " g lípidos");
        }
        sb.append(String.join("; ", aportes)).append(".\n\n")
          .append("Devuelve un JSON con esta forma exacta:\n")
          .append("{\"mensaje\": \"breve comentario para el nutriólogo\", \"tiempos\": [{\"tiempo\": \"DESAYUNO\", \"alimentos\": "
                  + "[{\"grupo\": \"CEREAL\", \"equivalentes\": 2, \"alimento\": \"Tortilla de maíz\", \"medida\": \"2 piezas\"}]}]}\n")
          .append("Un elemento en \"tiempos\" por cada tiempo de arriba, con \"tiempo\" y \"grupo\" exactamente como están escritos. ")
          .append("Grupos válidos: ");
        List<String> ids = new ArrayList<>();
        for (Grupo g : Grupo.values()) {
            ids.add(g.name());
        }
        sb.append(String.join(", ", ids)).append('.');
        return sb.toString();
    }

    // ------------------------------------------------------------------ lo que Java valida

    /**
     * Lee la respuesta de la IA. Un formato inválido lanza {@link ReglaNegocioException}; si el formato
     * sirve, las desviaciones (equivalentes que no cuadran, alimentos restringidos) vuelven en el resultado.
     */
    // Validación en dos niveles: FORMATO inválido => excepción (se reintenta); DESVIACIÓN (no cuadra o
    // restringido) => se guarda en el Resultado para corregir o mostrar. Nunca se confía en el JSON tal cual.
    static Resultado interpretar(String contenido, Map<TiempoComida, Map<Grupo, Integer>> pedido, Set<String> bloqueados) {
        // Primer nivel: la respuesta debe ser un objeto JSON con la lista "tiempos"; cada tiempo con su lista "alimentos".
        JsonObject json = PlatillosIa.objeto(contenido);
        JsonValue lista = json.get("tiempos");
        if (lista == null || lista.getValueType() != JsonValue.ValueType.ARRAY) {
            throw new ReglaNegocioException("La respuesta no trae la lista de tiempos de comida.");
        }
        Map<TiempoComida, List<Propuesta>> porTiempo = new EnumMap<>(TiempoComida.class);
        for (JsonValue v : (JsonArray) lista) {
            if (v.getValueType() != JsonValue.ValueType.OBJECT) {
                throw new ReglaNegocioException("Un tiempo de comida no tiene el formato esperado.");
            }
            JsonObject o = v.asJsonObject();
            TiempoComida tiempo = tiempoDe(texto(o, "tiempo", "un tiempo de comida"));
            JsonValue alimentos = o.get("alimentos");
            if (alimentos == null || alimentos.getValueType() != JsonValue.ValueType.ARRAY) {
                throw new ReglaNegocioException("El tiempo " + tiempo.getEtiqueta() + " no trae la lista de alimentos.");
            }
            List<Propuesta> propuestas = porTiempo.get(tiempo);
            if (propuestas == null) {
                propuestas = new ArrayList<>();
                porTiempo.put(tiempo, propuestas);
            }
            for (JsonValue a : (JsonArray) alimentos) {
                propuestas.add(propuesta(a, tiempo));
            }
            if (propuestas.size() > MAXIMO_ALIMENTOS_POR_TIEMPO) {
                throw new ReglaNegocioException("Hay demasiados alimentos en " + tiempo.getEtiqueta()
                        + " (máximo " + MAXIMO_ALIMENTOS_POR_TIEMPO + ").");
            }
        }
        // Segundo nivel: se recorren TODOS los tiempos y grupos (aunque la IA omita alguno) para detectar faltantes y sobrantes.
        List<PorcionPlan> porciones = new ArrayList<>();
        List<String> discrepancias = new ArrayList<>();
        List<String> violaciones = new ArrayList<>();
        for (TiempoComida tiempo : TiempoComida.values()) {
            List<Propuesta> propuestas = porTiempo.containsKey(tiempo) ? porTiempo.get(tiempo) : new ArrayList<Propuesta>();
            for (Grupo grupo : Grupo.values()) {
                // Para cada (tiempo, grupo) se suman los medios que propuso la IA y se compara con lo pedido.
                int propuesto = 0;
                for (Propuesta p : propuestas) {
                    if (p.grupo == grupo) {
                        propuesto += p.medios;
                        String medida = p.medida;
                        Conocida conocida = CONOCIDAS.get(DetectorTemasClinicos.normalizar(p.alimento));
                        if (conocida != null) {
                            if (conocida.grupo != grupo) {
                                discrepancias.add(tiempo.getEtiqueta() + " · «" + p.alimento + "» es del grupo «"
                                        + conocida.grupo.etiqueta + "», no de «" + grupo.etiqueta + "».");
                            } else {
                                // La medida de un alimento conocido la calcula Java: la de la IA puede no corresponder.
                                medida = conocida.medida(p.medios);
                            }
                        }
                        porciones.add(new PorcionPlan(tiempo, PorcionPlan.PREFIJO_LIBRE + grupo.name(), p.alimento,
                                grupo.etiqueta, p.medios, medida));
                        // Seguridad: si el alimento o la medida nombra algo restringido (alérgeno), es violación.
                        String termino = Platillos.primeroBloqueado(p.alimento + " " + p.medida, bloqueados);
                        if (termino != null) {
                            violaciones.add("«" + p.alimento + "» (" + tiempo.getEtiqueta() + ") menciona «" + termino
                                    + "», restringido para este paciente.");
                        }
                    }
                }
                Integer p = pedido.get(tiempo).get(grupo);
                int pedidos = p == null ? 0 : p;
                // La comprobación clave: equivalentes propuestos == equivalentes pedidos, por grupo y tiempo.
                if (pedidos != propuesto) {
                    discrepancias.add(tiempo.getEtiqueta() + " · " + grupo.etiqueta + ": se pidieron " + equivalentes(pedidos)
                            + " equivalentes y la IA propuso " + equivalentes(propuesto) + ".");
                }
            }
        }
        return new Resultado(porciones, discrepancias, violaciones);
    }

    /** Valida UN alimento del JSON: grupo conocido, equivalentes múltiplos de 0.5, nombre y medida con longitud razonable. */
    private static Propuesta propuesta(JsonValue valor, TiempoComida tiempo) {
        if (valor.getValueType() != JsonValue.ValueType.OBJECT) {
            throw new ReglaNegocioException("Un alimento de " + tiempo.getEtiqueta() + " no tiene el formato esperado.");
        }
        JsonObject o = valor.asJsonObject();
        Grupo grupo;
        try {
            grupo = Grupo.valueOf(texto(o, "grupo", "un alimento").trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("La IA usó un grupo SMAE desconocido en " + tiempo.getEtiqueta() + ".");
        }
        JsonValue eq = o.get("equivalentes");
        if (eq == null || eq.getValueType() != JsonValue.ValueType.NUMBER) {
            throw new ReglaNegocioException("Un alimento de " + tiempo.getEtiqueta() + " no trae sus equivalentes como número.");
        }
        // Se convierte a medios (x2) y se exige que sea entero: así se rechazan valores como 0.3; de 1 a 40 medios = 0.5 a 20 equivalentes.
        double doble = ((JsonNumber) eq).doubleValue() * 2;
        long medios = Math.round(doble);
        if (Math.abs(doble - medios) > 1e-9 || medios < 1 || medios > 40) {
            throw new ReglaNegocioException("Los equivalentes de un alimento de " + tiempo.getEtiqueta()
                    + " deben ser múltiplos de 0.5 entre 0.5 y 20.");
        }
        // Se limpia el texto de la IA (caracteres de control, espacios) antes de mostrarlo o guardarlo.
        String alimento = PlatillosIa.limpiar(texto(o, "alimento", "un alimento"));
        String medida = PlatillosIa.limpiar(texto(o, "medida", "un alimento"));
        if (alimento.isEmpty() || alimento.length() > 80) {
            throw new ReglaNegocioException("El nombre de un alimento de " + tiempo.getEtiqueta() + " está vacío o es demasiado largo.");
        }
        if (medida.isEmpty() || medida.length() > 50) {
            throw new ReglaNegocioException("La medida de «" + alimento + "» está vacía o es demasiado larga.");
        }
        return new Propuesta(grupo, (int) medios, alimento, medida);
    }

    // ------------------------------------------------------------------ orquestación

    /**
     * Pide la dieta a la IA, la valida y, si hay desviaciones, la reintenta una vez diciendo cuáles. Un
     * alimento restringido nunca se acepta. Si tras el reintento solo quedan equivalentes que no cuadran,
     * se devuelve la propuesta con sus discrepancias para que el nutriólogo la vea (no se podrá aprobar).
     */
    static Resultado generar(ProveedorJson ia, PlanAlimenticio base, Set<String> bloqueados, List<String> estilos) {
        Map<TiempoComida, Map<Grupo, Integer>> pedido = distribucionDe(base);
        String sistema = sistema(bloqueados);
        String peticion = peticion(base, pedido, estilos);
        String retro = "";
        ReglaNegocioException ultimoFormato = null;
        Resultado ultimo = null;
        // Máximo 2 intentos (1 + 1 reintento): acota el gasto de tokens. En el segundo, 'retro' le explica a la IA qué falló.
        for (int intento = 0; intento < 2; intento++) {
            String contenido = PlatillosIa.llamar(ia, sistema, peticion + retro, MAX_TOKENS, SEGUNDOS);
            Resultado r;
            // Formato inválido: se guarda el error y se reintenta mandando a la IA el motivo del rechazo.
            try {
                r = interpretar(contenido, pedido, bloqueados);
            } catch (ReglaNegocioException e) {
                ultimoFormato = e;
                retro = "\n\nTu respuesta anterior fue rechazada: " + e.getMessage()
                        + "\nCorrígela y responde de nuevo solo con el JSON.";
                continue;
            }
            // Sin discrepancias ni violaciones: se acepta de inmediato. Si no, se prepara la retroalimentación para el reintento.
            if (r.limpio()) {
                return r;
            }
            ultimo = r;
            retro = correccion(r);
        }
        if (ultimo == null) {
            throw new ReglaNegocioException("La IA no devolvió una dieta con el formato esperado. " + ultimoFormato.getMessage()
                    + " Inténtalo de nuevo.");
        }
        // Un alimento restringido NUNCA se acepta (error duro). En cambio, equivalentes que no cuadran se
        // devuelven como borrador con alertas: el nutriólogo decide, pero no podrá aprobarlo (ver PlanAlimenticioFacade.aprobar).
        if (!ultimo.violaciones.isEmpty()) {
            throw new ReglaNegocioException("La IA propuso un alimento restringido para este paciente: " + ultimo.violaciones.get(0)
                    + " Inténtalo de nuevo o cambia la indicación.");
        }
        return ultimo;
    }

    /** Texto para el reintento: lista exacta de lo que estuvo mal, para que la IA lo corrija. */
    static String correccion(Resultado r) {
        StringBuilder sb = new StringBuilder("\n\nTu propuesta anterior NO es válida. Corrige esto:\n");
        for (String v : r.violaciones) {
            sb.append("- ").append(v).append('\n');
        }
        for (String d : r.discrepancias) {
            sb.append("- ").append(d).append('\n');
        }
        return sb.append("Vuelve a generar TODA la dieta respetando exactamente los equivalentes de cada grupo y tiempo.").toString();
    }

    // Los totales (kcal y macros) se recalculan desde las porciones reales, no se toman de la IA.
    /** El borrador que se muestra: las porciones de la IA con sus totales reales y sus discrepancias. */
    static PlanAlimenticio armar(PlanAlimenticio base, Resultado r) {
        double kcal = 0;
        double proteinas = 0;
        double lipidos = 0;
        double carbohidratos = 0;
        for (PorcionPlan porcion : r.porciones) {
            Grupo grupo = grupoDe(porcion);
            double eq = porcion.getEquivalentes();
            kcal += eq * grupo.kcal;
            proteinas += eq * grupo.proteinas;
            lipidos += eq * grupo.lipidos;
            carbohidratos += eq * grupo.carbohidratos;
        }
        PlanAlimenticio plan = base.conPorciones(r.porciones, kcal, proteinas, lipidos, carbohidratos);
        // Las discrepancias quedan en el borrador: se muestran como alertas y bloquean la aprobación.
        plan.registrarDiscrepancias(r.discrepancias);
        return plan;
    }

    // ------------------------------------------------------------------ utilidades

    /** Convierte el texto de la IA a TiempoComida; uno desconocido invalida la respuesta. */
    private static TiempoComida tiempoDe(String texto) {
        try {
            return TiempoComida.valueOf(texto.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("La IA usó un tiempo de comida desconocido: «" + texto + "».");
        }
    }

    /** Lee un campo de texto obligatorio del JSON. */
    private static String texto(JsonObject o, String clave, String donde) {
        JsonValue v = o.get(clave);
        if (v == null || v.getValueType() != JsonValue.ValueType.STRING) {
            throw new ReglaNegocioException("Falta el campo «" + clave + "» en " + donde + ".");
        }
        return ((JsonString) v).getString();
    }

    /** 3 medios = "1.5". */
    static String equivalentes(int medios) {
        return medios % 2 == 0 ? Integer.toString(medios / 2) : (medios / 2) + ".5";
    }

    /** Número sin ".0" si es entero (1800 y no 1800.0). */
    private static String cifra(double valor) {
        return valor == Math.rint(valor) ? Long.toString((long) valor) : String.format(Locale.ROOT, "%.1f", valor);
    }

    /** Solo para pruebas y trazas: el pedido en texto legible. */
    static Map<String, String> resumen(Map<TiempoComida, Map<Grupo, Integer>> pedido) {
        Map<String, String> r = new LinkedHashMap<>();
        for (TiempoComida t : TiempoComida.values()) {
            List<String> partes = new ArrayList<>();
            for (Map.Entry<Grupo, Integer> e : pedido.get(t).entrySet()) {
                if (e.getValue() > 0) {
                    partes.add(e.getKey().name() + " " + equivalentes(e.getValue()));
                }
            }
            r.put(t.name(), String.join(", ", partes));
        }
        return r;
    }
}
