package com.nutricion.servicios;

import com.nutricion.entidades.Alergia;
import com.nutricion.entidades.Paciente;
import com.nutricion.entidades.PorcionPlan;
import com.nutricion.entidades.TiempoComida;
import static com.nutricion.entidades.TiempoComida.*;
import com.nutricion.util.ReglaNegocioException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Catálogo SMAE inicial (Sistema Mexicano de Alimentos Equivalentes) y reglas de restricciones. Contiene los 8 grupos con su aporte por equivalente
 * (kcal y gramos de proteína, lípidos y carbohidratos), un conjunto pequeño de alimentos concretos con su medida casera y el motor que decide
 * qué alimentos quedan excluidos por las alergias o intolerancias del paciente. Es la fuente de verdad que Java usa para calcular; la IA solo elige alimentos.
 */
final class CatalogoSmae {

    // IMSS: 225GRR, tabla 1 (aportes), y Cartera de Alimentación 2024, pp. 9–11 (medidas).
    /**
     * Grupo SMAE. Parámetros: etiqueta, kcal, proteínas, lípidos y carbohidratos por equivalente, límite de la búsqueda base (máximo de medios),
     * cantidad preferida y tiempos de comida donde suele colocarse. Los aportes siguen la tabla de equivalentes del IMSS.
     */
    enum Grupo {
        VERDURA("Verduras", 25, 2, 0, 4, 8, 6, COMIDA, CENA, DESAYUNO),
        FRUTA("Frutas", 60, 0, 0, 15, 8, 4, COLACION_MATUTINA, COLACION_VESPERTINA, DESAYUNO, COMIDA, CENA),
        LEGUMINOSA("Leguminosas", 120, 8, 1, 20, 4, 2, COMIDA, CENA),
        LECHE("Leche descremada", 95, 9, 2, 12, 4, 2, COLACION_MATUTINA, DESAYUNO, COLACION_VESPERTINA),
        ANIMAL_MODERADO("Origen animal · grasa moderada", 75, 7, 5, 0, 4, 2, DESAYUNO, CENA),
        CEREAL("Cereales sin grasa", 70, 2, 0, 15, 0, 0, DESAYUNO, COMIDA, CENA),
        ANIMAL_MAGRO("Origen animal · muy bajo en grasa", 40, 7, 1, 0, 0, 0, COMIDA, CENA, DESAYUNO),
        GRASA("Grasas sin proteína", 45, 0, 5, 0, 0, 0, DESAYUNO, COMIDA, CENA);

        final String etiqueta;
        final int kcal, proteinas, lipidos, carbohidratos;
        final int limiteBase, preferenciaBase;
        final TiempoComida[] tiempos;

        Grupo(String etiqueta, int kcal, int proteinas, int lipidos, int carbohidratos,
                int limiteBase, int preferenciaBase, TiempoComida... tiempos) {
            this.etiqueta = etiqueta;
            this.kcal = kcal;
            this.proteinas = proteinas;
            this.lipidos = lipidos;
            this.carbohidratos = carbohidratos;
            this.limiteBase = limiteBase;
            this.preferenciaBase = preferenciaBase;
            this.tiempos = tiempos;
        }
    }

    /**
     * Alimento concreto del catálogo. numerador/denominador definen la cantidad de la medida por equivalente (p. ej. 1/2 taza); unidad es la medida casera;
     * alias son palabras con las que un texto o una alergia puede nombrarlo.
     */
    enum Alimento {
        NOPAL(Grupo.VERDURA, "Nopal cocido", 1, 1, "taza", "nopal", "nopales"),
        BROCOLI(Grupo.VERDURA, "Brócoli cocido", 1, 2, "taza", "brócoli"),
        CALABACITA(Grupo.VERDURA, "Calabacita", 1, 1, "pieza", "calabaza"),
        MANZANA(Grupo.FRUTA, "Manzana", 1, 1, "pieza"),
        PAPAYA(Grupo.FRUTA, "Papaya", 1, 1, "taza"),
        MELON(Grupo.FRUTA, "Melón", 1, 1, "taza"),
        FRIJOL(Grupo.LEGUMINOSA, "Frijol entero cocido", 1, 2, "taza", "frijol", "frijoles"),
        LENTEJA(Grupo.LEGUMINOSA, "Lenteja cocida", 1, 2, "taza", "lenteja", "lentejas"),
        LECHE(Grupo.LECHE, "Leche descremada", 1, 1, "taza"),
        HUEVO(Grupo.ANIMAL_MODERADO, "Huevo", 1, 1, "pieza"),
        TORTILLA(Grupo.CEREAL, "Tortilla de maíz", 1, 1, "pieza", "tortilla", "maíz"),
        ARROZ(Grupo.CEREAL, "Arroz cocido", 1, 4, "taza", "arroz"),
        POLLO(Grupo.ANIMAL_MAGRO, "Pechuga de pollo sin piel", 30, 1, "g", "pollo", "pechuga de pollo"),
        ATUN(Grupo.ANIMAL_MAGRO, "Atún fresco", 30, 1, "g", "atún"),
        OLIVA(Grupo.GRASA, "Aceite de oliva", 1, 1, "cucharadita", "oliva", "aceituna"),
        AGUACATE(Grupo.GRASA, "Aguacate", 1, 3, "pieza"),
        // HU-29: ingredientes representativos de la cocina oaxaqueña. Las medidas son provisionales y deben validarse con el nutriólogo (ver README).
        QUELITES(Grupo.VERDURA, "Quelites cocidos", 1, 1, "taza", "quelite", "quelites"),
        // 1/2 taza cocida: medida de referencia de verdura que propuso el nutriólogo (1 taza duplicaría los hidratos).
        CHAYOTE(Grupo.VERDURA, "Chayote cocido", 1, 2, "taza", "chayote"),
        FLOR_CALABAZA(Grupo.VERDURA, "Flor de calabaza", 1, 2, "taza", "flor de calabaza", "flor de calabacita"),
        MANGO(Grupo.FRUTA, "Mango", 1, 2, "taza", "mango"),
        QUESO_OAXACA(Grupo.ANIMAL_MODERADO, "Queso Oaxaca", 30, 1, "g", "queso oaxaca", "quesillo", "queso"),
        CHAPULINES(Grupo.ANIMAL_MAGRO, "Chapulines secos", 10, 1, "g", "chapulín", "chapulines");

        /** Alimentos de la cocina regional oaxaqueña (HU-29): la IA los prefiere cuando el nutriólogo activa la preferencia regional. */
        private static final Set<Alimento> REGIONALES = EnumSet.of(QUELITES, CHAYOTE, FLOR_CALABAZA, MANGO, QUESO_OAXACA, CHAPULINES);

        final Grupo grupo;
        final String etiqueta;
        private final int numerador, denominador;
        private final String unidad;
        private final String[] alias;

        Alimento(Grupo grupo, String etiqueta, int numerador, int denominador, String unidad, String... alias) {
            this.grupo = grupo;
            this.etiqueta = etiqueta;
            this.numerador = numerador;
            this.denominador = denominador;
            this.unidad = unidad;
            this.alias = alias;
        }

        /**
         * Crea la porción del plan para este alimento en un tiempo de comida con la cantidad en medios de equivalente.
         */
        /** Indica si el alimento pertenece a la cocina regional oaxaqueña (HU-29). */
        boolean regional() {
            return REGIONALES.contains(this);
        }

        PorcionPlan porcion(TiempoComida tiempo, int medios) {
            return new PorcionPlan(tiempo, name(), etiqueta, grupo.etiqueta, medios, medida(medios));
        }

        /**
         * Convierte medios de equivalente en una medida casera legible ("1 1/2 tazas", "60 g"): fracción simplificada con el mcd y plural si hay más de una unidad entera.
         */
        String medida(int medios) {
            int cantidad = numerador * medios;
            int divisor = denominador * 2;
            int enteros = cantidad / divisor;
            int resto = cantidad % divisor;
            String medida = Integer.toString(enteros);
            if (resto != 0) {
                int comun = mcd(resto, divisor);
                medida = (enteros == 0 ? "" : enteros + " ") + resto / comun + "/" + divisor / comun;
            }
            String unidades = enteros > 0 && cantidad > divisor && !"g".equals(unidad) ? unidad + "s" : unidad;
            return medida + " " + unidades;
        }
    }

    // Marcas diacríticas Unicode; sirve para quitar acentos al comparar textos ("Atún" = "atun").
    private static final Pattern TILDES = Pattern.compile("\\p{M}+");
    private static final Map<String, Set<Alimento>> RESTRICCIONES = restricciones();

    private CatalogoSmae() { }

    /**
     * Alimentos permitidos para el paciente = todo el catálogo menos lo que choca con sus alergias, intolerancias y otras restricciones.
     * Si una restricción no se puede verificar contra el catálogo, se lanza ReglaNegocioException en vez de arriesgar una dieta insegura (falla cerrada).
     */
    static Set<Alimento> permitidos(Paciente paciente, List<Alergia> alergias) {
        Set<Alimento> permitidos = EnumSet.allOf(Alimento.class);
        for (Map.Entry<String, Set<Alimento>> restriccion : evaluar(paciente, alergias).entrySet()) {
            // Valor nulo = el catálogo no tiene regla para esa restricción: no se puede garantizar seguridad, se detiene el proceso.
            if (restriccion.getValue() == null) {
                throw new ReglaNegocioException("El catálogo SMAE no reconoce la restricción «" + restriccion.getKey()
                        + "», así que no puede garantizar una dieta segura. En Alergias e intolerancias escríbela como un "
                        + "alimento (por ejemplo «fresa» o «mariscos») separada por comas, o quítala si no es de comida.");
            }
            permitidos.removeAll(restriccion.getValue());
        }
        return permitidos;
    }

    /**
     * Palabras extra que la IA no puede usar con ciertas restricciones, porque el alimento problemático no se llama
     * igual que la restricción (por ejemplo, los sulfitos están en el vino o la fruta deshidratada). Java las revisa
     * en cada alimento que proponga la IA, igual que los nombres de las alergias.
     */
    private static final Map<String, List<String>> TERMINOS_EXTRA = terminosExtra();

    private static Map<String, List<String>> terminosExtra() {
        Map<String, List<String>> mapa = new HashMap<>();
        List<String> sulfitos = Arrays.asList("vino", "vinagre", "pasa", "orejon", "deshidratada", "deshidratado", "fruta seca",
                "embutido", "salchicha", "jamon", "tocino", "chorizo", "mostaza", "encurtido", "encurtida");
        List<String> fructosa = Arrays.asList("manzana", "mango", "pera", "sandia", "uva", "miel", "agave", "jarabe", "jugo",
                "refresco", "datil", "higo");
        for (String clave : Arrays.asList("sulfitos", "sulfito", "metabisulfito")) {
            mapa.put(clave, sulfitos);
        }
        for (String clave : Arrays.asList("fructosa", "fructuosa", "intolerancia a la fructosa")) {
            mapa.put(clave, fructosa);
        }
        return mapa;
    }

    /** Nombres normalizados de las restricciones del paciente, partidos en frases ("frutos secos", "nuez"...). */
    static Set<String> nombresRestringidos(Paciente paciente, List<Alergia> alergias) {
        Set<String> nombres = new java.util.LinkedHashSet<>();
        for (String nombre : evaluar(paciente, alergias).keySet()) {
            List<String> extra = TERMINOS_EXTRA.get(normalizar(nombre));
            if (extra != null) {
                nombres.addAll(extra);
            }
            for (String parte : normalizar(nombre).split("[(),/;]| y ")) {
                if (parte.trim().length() >= 3) {
                    nombres.add(parte.trim());
                }
            }
        }
        return nombres;
    }

    /** Palabras con las que un texto puede nombrar el alimento: su etiqueta, su primera palabra y sus alias. */
    static Set<String> terminosDe(Alimento alimento) {
        Set<String> terminos = new java.util.LinkedHashSet<>();
        String etiqueta = normalizar(alimento.etiqueta);
        terminos.add(etiqueta);
        String primera = etiqueta.split(" ")[0];
        if (primera.length() >= 4) {
            terminos.add(primera);
        }
        for (String alias : alimento.alias) {
            terminos.add(normalizar(alias));
        }
        return terminos;
    }

    /**
     * Arma la revisión para mostrar en pantalla qué alimentos se excluyen y por qué, y qué restricciones no coinciden con el catálogo o no se pudieron verificar.
     */
    static RevisionCatalogoSmae revisar(Paciente paciente, List<Alergia> alergias) {
        Map<String, Set<Alimento>> restricciones = evaluar(paciente, alergias);
        List<String> sinVerificar = new ArrayList<>();
        List<String> sinCoincidencia = new ArrayList<>();
        restricciones.forEach((nombre, alimentos) -> {
            if (alimentos == null) {
                sinVerificar.add(nombre);
            } else if (alimentos.isEmpty()) {
                sinCoincidencia.add(nombre);
            }
        });
        List<RevisionCatalogoSmae.Ficha> fichas = new ArrayList<>();
        for (Alimento alimento : Alimento.values()) {
            List<String> motivos = new ArrayList<>();
            restricciones.forEach((nombre, excluidos) -> {
                if (excluidos != null && excluidos.contains(alimento)) {
                    motivos.add(nombre);
                }
            });
            fichas.add(new RevisionCatalogoSmae.Ficha(alimento.etiqueta, alimento.grupo.etiqueta,
                    alimento.medida(2), String.join(" · ", motivos)));
        }
        return new RevisionCatalogoSmae(fichas, sinCoincidencia, sinVerificar);
    }

    // Una restricción sin regla conserva un valor nulo. Un conjunto vacío indica que el ingrediente no está en el catálogo.
    // Reúne las restricciones del catálogo de alergias y de los campos de texto libre del paciente (alergias, intolerancias, otras) y las cruza con el mapa de reglas.
    private static Map<String, Set<Alimento>> evaluar(Paciente paciente, List<Alergia> alergias) {
        Map<String, Set<Alimento>> restricciones = new LinkedHashMap<>();
        for (Alergia alergia : alergias) {
            evaluarNombre(restricciones, alergia.getNombre());
        }
        for (String campo : Arrays.asList(paciente.getAlergias(), paciente.getIntolerancias(), paciente.getAlergiasOtras())) {
            if (campo == null || campo.trim().isEmpty()) {
                continue;
            }
            String valor = normalizar(campo);
            if (Arrays.asList("ninguna", "ninguno", "sin alergias", "sin intolerancias",
                    "sin alergias ni intolerancias").contains(valor)) {
                continue;
            }
            // Si todo el campo coincide con una regla conocida se usa completo; si no, se parte por comas, punto y coma o saltos de línea (sin cortar dentro de paréntesis).
            if (buscarRegla(valor) != null) {
                evaluarNombre(restricciones, campo);
            } else {
                for (String parte : campo.split("[,;\\r\\n]+(?![^()]*\\))")) {
                    if (!parte.trim().isEmpty()) {
                        evaluarNombre(restricciones, parte);
                    }
                }
                if (valor.matches("[,; ]+")) {
                    evaluarNombre(restricciones, campo);
                }
            }
        }
        return restricciones;
    }

    private static void evaluarNombre(Map<String, Set<Alimento>> restricciones, String nombre) {
        restricciones.put(nombre.trim(), buscarRegla(normalizar(nombre)));
    }

    /**
     * Busca la regla de una restricción tolerando plurales escritos a mano: «huevos» → «huevo»,
     * «nueces» → «nuez», «fresas» → «fresa». Devuelve null si ninguna forma tiene regla.
     */
    private static Set<Alimento> buscarRegla(String valor) {
        Set<Alimento> regla = RESTRICCIONES.get(valor);
        if (regla == null && valor.endsWith("ces")) {
            regla = RESTRICCIONES.get(valor.substring(0, valor.length() - 3) + "z");
        }
        if (regla == null && valor.endsWith("es")) {
            regla = RESTRICCIONES.get(valor.substring(0, valor.length() - 2));
        }
        if (regla == null && valor.endsWith("s")) {
            regla = RESTRICCIONES.get(valor.substring(0, valor.length() - 1));
        }
        return regla;
    }

    /**
     * Construye el mapa texto normalizado -> alimentos excluidos. Conjunto vacío = ingrediente reconocido pero ausente del catálogo (no hay nada que excluir).
     */
    private static Map<String, Set<Alimento>> restricciones() {
        Map<String, Set<Alimento>> mapa = new HashMap<>();
        for (Alimento alimento : Alimento.values()) {
            registrar(mapa, EnumSet.of(alimento), alimento.alias);
            registrar(mapa, EnumSet.of(alimento), alimento.etiqueta);
        }
        // El queso Oaxaca es lácteo: una restricción de lácteos o de leche también lo excluye.
        registrar(mapa, EnumSet.of(Alimento.LECHE, Alimento.QUESO_OAXACA), "lácteos", "leche", "lactosa", "proteína de leche de vaca", "queso");
        registrar(mapa, EnumSet.of(Alimento.ATUN), "pescado", "pescados");
        // Alergia a calabaza: excluye las cucurbitáceas del catálogo (calabacita, chayote y flor de calabaza).
        registrar(mapa, EnumSet.of(Alimento.CALABACITA, Alimento.CHAYOTE, Alimento.FLOR_CALABAZA), "calabaza", "calabazas");
        registrar(mapa, EnumSet.of(Alimento.NOPAL, Alimento.BROCOLI, Alimento.CALABACITA, Alimento.QUELITES,
                Alimento.CHAYOTE, Alimento.FLOR_CALABAZA), "verduras");
        registrar(mapa, EnumSet.of(Alimento.MANZANA, Alimento.PAPAYA, Alimento.MELON, Alimento.MANGO), "frutas");
        registrar(mapa, EnumSet.of(Alimento.FRIJOL, Alimento.LENTEJA), "leguminosas");
        registrar(mapa, EnumSet.of(Alimento.TORTILLA, Alimento.ARROZ), "cereales");
        registrar(mapa, Collections.emptySet(), "cacahuate", "frutos secos (nuez, almendra)", "frutos secos", "nuez",
                "almendra", "mariscos y crustáceos", "mariscos", "crustáceos", "soya", "soja", "gluten / trigo", "gluten", "trigo");
        // Opciones del catálogo de alergias que antes no tenían regla y detenían cualquier dieta del paciente.
        // Fructosa: se quitan las frutas del catálogo con más fructosa (manzana y mango); papaya y melón tienen menos.
        registrar(mapa, EnumSet.of(Alimento.MANZANA, Alimento.MANGO), "fructosa", "fructuosa", "intolerancia a la fructosa");
        // Sulfitos: ningún alimento fresco del catálogo los contiene; el riesgo está en procesados, que la IA debe evitar
        // (ver TERMINOS_EXTRA) y que el nutriólogo confirma en la revisión obligatoria.
        registrar(mapa, Collections.emptySet(), "sulfitos", "sulfito", "metabisulfito");
        // Sinónimos frecuentes de restricciones que ya existen.
        registrar(mapa, Collections.emptySet(), "mani", "camaron", "langosta", "langostino", "pulpo", "calamar", "ostion",
                "ostiones", "jaiba", "cangrejo", "almejas", "almeja", "mejillon", "nueces");
        // Alimentos comunes que NO están en el catálogo fijo: no hay nada que quitar del catálogo, y la IA no puede
        // usarlos porque su nombre queda prohibido en el texto de cada alimento que propone.
        registrar(mapa, Collections.emptySet(), "fresa", "kiwi", "platano", "pina", "naranja", "mandarina", "toronja",
                "limon", "durazno", "uva", "sandia", "pera", "chocolate", "cacao", "cafe", "cerdo", "puerco", "res",
                "carne roja", "carne de res", "chile", "picante", "jitomate", "tomate", "cebolla", "ajo", "canela",
                "avena", "cebada", "centeno", "linaza", "chia", "ajonjoli", "sesamo", "mostaza", "apio", "pimiento",
                "colorantes", "colorante", "conservadores", "glutamato", "aspartame", "edulcorantes");
        // Alergias que no son de comida (medicamentos, ambiente): se reconocen y no cambian la dieta.
        registrar(mapa, Collections.emptySet(), "penicilina", "amoxicilina", "aspirina", "ibuprofeno", "naproxeno",
                "sulfas", "sulfonamidas", "medicamentos", "polen", "acaros", "polvo", "latex", "picadura de abeja",
                "abejas", "gatos", "perros", "pelo de gato", "niquel", "yodo");
        return mapa;
    }

    private static void registrar(Map<String, Set<Alimento>> mapa, Set<Alimento> alimentos, String... nombres) {
        for (String nombre : nombres) {
            mapa.put(normalizar(nombre), alimentos);
        }
    }

    /**
     * Normaliza para comparar: minúsculas, sin acentos (NFD + quitar marcas), espacios simples y barras con espacios uniformes.
     */
    private static String normalizar(String texto) {
        String descompuesto = Normalizer.normalize(texto.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return TILDES.matcher(descompuesto).replaceAll("").replaceAll("\\s+", " ").replaceAll(" ?/ ?", " / ");
    }

    /**
     * Máximo común divisor (algoritmo de Euclides), para simplificar fracciones de las medidas.
     */
    private static int mcd(int a, int b) {
        while (b != 0) {
            int resto = a % b;
            a = b;
            b = resto;
        }
        return a;
    }
}
