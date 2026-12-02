package com.nutricion.servicios;

import com.nutricion.asistente.DetectorTemasClinicos;
import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.entidades.PlatilloPlan;
import com.nutricion.entidades.PorcionPlan;
import com.nutricion.entidades.TiempoComida;
import com.nutricion.servicios.CatalogoSmae.Alimento;
import com.nutricion.util.ReglaNegocioException;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * FILTRO DE SEGURIDAD de lo que escribe la IA (alérgenos y ingredientes).
 *
 * Es la defensa principal contra una alergia: la IA es texto libre y puede olvidar una restricción, así que
 * Java comprueba cada palabra. Funciona con una lista de "familias" de sinónimos: si el paciente evita
 * "leche", también se bloquean queso, yogur, crema, lactosa... (y sus plurales). Se compara sin acentos
 * y por palabra completa, para que "pan" no bloquee "panela".
 *
 * Reglas que Java aplica a los platillos que propone la IA. La IA solo redacta: los ingredientes
 * deben ser exactamente los alimentos que el sistema asignó a ese tiempo, y el texto no puede nombrar
 * alimentos restringidos ni alimentos del catálogo que no corresponden.
 */
final class Platillos {

    // Longitudes máximas aceptadas para el nombre y la descripción de un platillo (las columnas de la base tienen límite).
    static final int MAXIMO_NOMBRE = 80;
    static final int MAXIMO_DESCRIPCION = 300;

    // Limitación conocida (decirlo si preguntan): la lista es manual y conservadora; debe revisarla el nutriólogo.
    /** Palabras que significan lo mismo para una restricción: quien evita una, evita todas. */
    private static final List<List<String>> FAMILIAS = Arrays.asList(
            Arrays.asList("leche", "lacteo", "lacteos", "lactosa", "queso", "quesos", "yogur", "yogurt", "crema", "mantequilla",
                    "leche descremada", "proteina de leche de vaca"),
            Arrays.asList("huevo", "huevos"),
            Arrays.asList("atun", "pescado", "pescados"),
            Arrays.asList("pollo", "pechuga", "pechuga de pollo"),
            Arrays.asList("gluten", "trigo", "pan", "pasta", "harina", "galleta", "galletas"),
            Arrays.asList("cacahuate", "cacahuates", "mani"),
            Arrays.asList("nuez", "nueces", "almendra", "almendras", "pistache", "pistaches", "avellana", "frutos secos"),
            Arrays.asList("marisco", "mariscos", "camaron", "camarones", "pulpo", "calamar", "crustaceos"),
            Arrays.asList("soya", "soja", "tofu"),
            Arrays.asList("tortilla", "tortillas", "maiz"),
            Arrays.asList("oliva", "aceituna", "aceitunas", "aceite de oliva"));

    private Platillos() { }

    /** Todas las palabras que un texto no puede contener: las dadas, sus equivalentes y sus plurales. */
    static Set<String> bloqueados(Collection<String> terminos) {
        // Paso 1: separar términos compuestos y normalizarlos. Paso 2 (abajo): ampliar con toda su familia.
        Set<String> base = new LinkedHashSet<>();
        for (String t : terminos) {
            // "Gluten / trigo" o "Frutos secos (nuez, almendra)" son varias palabras que se evitan por separado.
            for (String parte : t.split("[(),/;]| y ")) {
                String n = DetectorTemasClinicos.normalizar(parte);
                if (n.length() >= 3) {
                    base.add(n);
                }
            }
        }
        // Si algún término (o su singular) pertenece a una familia, se bloquea la familia completa.
        Set<String> todos = new LinkedHashSet<>(base);
        for (List<String> familia : FAMILIAS) {
            for (String t : base) {
                // Se prueba también el singular aproximado quitando la terminación "s" o "es" (huevos -> huevo).
                if (familia.contains(t) || familia.contains(t.replaceAll("e?s$", ""))) {
                    todos.addAll(familia);
                    break;
                }
            }
        }
        return todos;
    }

    /** Términos bloqueados por los alimentos excluidos del catálogo (alergias del paciente o ajustes). */
    static Set<String> terminosDe(Collection<Alimento> alimentos) {
        Set<String> terminos = new LinkedHashSet<>();
        for (Alimento a : alimentos) {
            terminos.addAll(CatalogoSmae.terminosDe(a));
        }
        return terminos;
    }

    /** Si el plan trae platillos, debe haber uno por tiempo y con exactamente los alimentos de ese tiempo. */
    static void validarEstructura(PlanAlimenticio plan) {
        // Un plan sin platillos (solo porciones) es válido: no hay nada que revisar aquí.
        if (!plan.isConPlatillos()) {
            return;
        }
        for (TiempoComida tiempo : TiempoComida.values()) {
            List<PlatilloPlan> platillos = plan.platillosDe(tiempo);
            if (platillos.size() != 1) {
                throw new ReglaNegocioException("Los platillos del plan no coinciden con sus tiempos de comida. Genera otro borrador.");
            }
            if (!codigosDe(plan, tiempo).equals(new HashSet<>(platillos.get(0).getCodigos()))) {
                throw new ReglaNegocioException("Un platillo no usa los alimentos que el plan asignó a " + tiempo.getEtiqueta()
                        + ". Genera otro borrador.");
            }
        }
    }

    /** Comprueba el texto de cada platillo contra las restricciones y contra los alimentos de su tiempo. */
    static void validarTextos(PlanAlimenticio plan, List<PlatilloPlan> platillos, Set<String> bloqueados) {
        for (PlatilloPlan platillo : platillos) {
            // Primera comprobación: nombre + descripción normalizados contra los términos prohibidos del paciente.
            String texto = " " + DetectorTemasClinicos.normalizar(platillo.getNombre() + " " + platillo.getDescripcion()) + " ";
            for (String termino : bloqueados) {
                if (menciona(texto, termino)) {
                    throw new ReglaNegocioException("El platillo «" + platillo.getNombre() + "» menciona «" + termino
                            + "», que está restringido para este paciente.");
                }
            }
            // Segunda comprobación: el platillo tampoco puede nombrar alimentos del catálogo que NO están en su
            // tiempo (si el plan no trae aguacate, la IA no puede escribir "con aguacate").
            Set<String> propios = codigosDe(plan, platillo.getTiempo());
            for (Alimento alimento : Alimento.values()) {
                if (propios.contains(alimento.name())) {
                    continue;
                }
                for (String termino : CatalogoSmae.terminosDe(alimento)) {
                    if (menciona(texto, DetectorTemasClinicos.normalizar(termino))) {
                        throw new ReglaNegocioException("El platillo «" + platillo.getNombre() + "» menciona «" + termino
                                + "», que no está en las porciones de " + platillo.getTiempo().getEtiqueta() + ".");
                    }
                }
            }
        }
    }

    /** El alimento y la medida que eligió la IA no pueden nombrar nada restringido para el paciente. */
    static void validarTextosPorciones(PlanAlimenticio plan, Set<String> bloqueados) {
        for (PorcionPlan porcion : plan.getPorciones()) {
            if (!porcion.isLibre()) {
                continue;
            }
            String termino = primeroBloqueado(porcion.getAlimento() + " " + porcion.getMedida(), bloqueados);
            if (termino != null) {
                throw new ReglaNegocioException("«" + porcion.getAlimento() + "» menciona «" + termino
                        + "», que está restringido para este paciente. Genera otra dieta.");
            }
        }
    }

    /** El primer término bloqueado que el texto menciona, o null. */
    static String primeroBloqueado(String texto, Set<String> bloqueados) {
        // Se rodea de espacios para poder buscar palabras completas con " termino ".
        String normalizado = " " + DetectorTemasClinicos.normalizar(texto) + " ";
        for (String termino : bloqueados) {
            if (menciona(normalizado, termino)) {
                return termino;
            }
        }
        return null;
    }

    /** Códigos de alimento (p. ej. "ARROZ") asignados a un tiempo de comida del plan. */
    static Set<String> codigosDe(PlanAlimenticio plan, TiempoComida tiempo) {
        Set<String> codigos = new HashSet<>();
        for (PorcionPlan porcion : plan.porcionesDe(tiempo)) {
            codigos.add(porcion.getCodigoAlimento());
        }
        return codigos;
    }

    /** Lo mismo que codigosDe pero como enum Alimento. */
    static Set<Alimento> alimentosDe(PlanAlimenticio plan, TiempoComida tiempo) {
        Set<Alimento> alimentos = EnumSet.noneOf(Alimento.class);
        for (String codigo : codigosDe(plan, tiempo)) {
            alimentos.add(Alimento.valueOf(codigo));
        }
        return alimentos;
    }

    /** ¿El texto (ya normalizado y rodeado de espacios) nombra el término, en singular o plural? */
    static boolean menciona(String textoConEspacios, String termino) {
        // Términos de menos de 3 letras se ignoran para evitar falsos positivos.
        if (termino == null || termino.length() < 3) {
            return false;
        }
        return textoConEspacios.contains(" " + termino + " ") || textoConEspacios.contains(" " + termino + "s ")
                || textoConEspacios.contains(" " + termino + "es ");
    }
}
