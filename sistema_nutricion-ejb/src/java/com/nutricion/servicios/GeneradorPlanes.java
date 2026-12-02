package com.nutricion.servicios;

import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.entidades.PlanTratamiento;
import com.nutricion.entidades.PorcionPlan;
import com.nutricion.entidades.TiempoComida;
import com.nutricion.servicios.CatalogoSmae.Alimento;
import com.nutricion.servicios.CatalogoSmae.Grupo;
import com.nutricion.util.ReglaNegocioException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Generador y validador del plan alimenticio por equivalentes SMAE. Todo el cálculo numérico vive aquí, en Java:
 * la IA nunca calcula kcal ni macros. Dos responsabilidades:
 * <ul><li>{@link #generar}: busca cuántos equivalentes de cada grupo cumplen la meta y los macros del paciente.</li>
 * <li>{@link #validar}: revalida un plan (sumas, alimentos permitidos, estructura) al generar, al aprobar y al entregar.</li></ul>
 * Unidad de cantidad: "medios" de equivalente (1 equivalente = 2 medios), así se manejan mitades sin decimales.
 */
final class GeneradorPlanes {

    private static final Grupo[] GRUPOS = Grupo.values();
    // Grupos "base": se recorren todas sus cantidades posibles. Los otros tres (cereal, animal magro, grasa) no se recorren a ciegas: se calculan para completar lo que falta.
    private static final Grupo[] BASE = {Grupo.VERDURA, Grupo.FRUTA, Grupo.LEGUMINOSA, Grupo.LECHE, Grupo.ANIMAL_MODERADO};
    private static final TiempoComida[] TIEMPOS = TiempoComida.values();

    private GeneradorPlanes() { }

    /**
     * Genera la base del borrador: busca la mejor combinación de equivalentes por grupo que cumpla meta y macros dentro del margen,
     * la reparte en los tiempos de comida y revalida el resultado. Falla con ReglaNegocioException si no hay meta guardada o no existe combinación.
     * @param tratamiento plan de tratamiento (meta kcal y gramos de macros)
     * @param permitidos alimentos del catálogo que no chocan con alergias ni exclusiones
     */
    static PlanAlimenticio generar(PlanTratamiento tratamiento, Set<Alimento> permitidos) {
        // Precondición: meta entre 500 y 8000 kcal y los tres macros en gramos ya calculados; sin eso no se genera nada.
        if (tratamiento == null || !valido(tratamiento.getMetaKcal()) || tratamiento.getMetaKcal() < 500
                || tratamiento.getMetaKcal() > 8000
                || !valido(tratamiento.getGramosProteinas()) || !valido(tratamiento.getGramosLipidos())
                || !valido(tratamiento.getGramosCarbohidratos())) {
            throw new ReglaNegocioException("Guarda una meta y los tres macronutrientes en Cálculo dietético para generar el borrador.");
        }
        Busqueda busqueda = new Busqueda(tratamiento, permitidos);
        // Búsqueda exhaustiva (recursiva) del mejor reparto; guarda la combinación con la menor puntuación de desvío.
        busqueda.recorrer(0, 0, 0, 0, 0);
        if (busqueda.mejor == null) {
            throw new ReglaNegocioException("No se encontró una combinación que cumpla la meta y los macros con el catálogo SMAE inicial "
                    + "y las restricciones registradas. Revisa la meta y las alternativas del paciente.");
        }
        List<PorcionPlan> porciones = distribuir(busqueda.mejor, permitidos);
        PlanAlimenticio plan = new PlanAlimenticio(tratamiento, porciones, busqueda.kcal, busqueda.proteinas,
                busqueda.lipidos, busqueda.carbohidratos);
        // Defensa extra: el plan recién generado pasa por el mismo validador que se usa al aprobar.
        validar(plan, permitidos);
        return plan;
    }

    /**
     * Revalida un plan completo desde cero: recalcula kcal y macros sumando equivalentes por el aporte de su grupo SMAE y los compara con
     * lo guardado y con la meta (dentro del margen). Se llama al generar, al aprobar y al entregar: nunca se confía en lo que viene guardado
     * ni en lo que dijo la IA. Si algo no cuadra lanza ReglaNegocioException y la aprobación queda bloqueada.
     */
    static void validar(PlanAlimenticio plan, Set<Alimento> permitidos) {
        double kcal = 0;
        double proteinas = 0;
        double lipidos = 0;
        double carbohidratos = 0;
        // Acumuladores en Java: totales reales y tiempos de comida cubiertos (los cinco deben tener algo).
        Set<TiempoComida> tiempos = EnumSet.noneOf(TiempoComida.class);
        for (PorcionPlan porcion : plan.getPorciones()) {
            Grupo grupo;
            int medios = porcion.getMediosEquivalentes();
            // "Porción libre" = alimento elegido por la IA (código LIBRE_<grupo>) en vez de uno del catálogo fijo.
            // Se vuelve a validar AL APROBAR y AL ENTREGAR, no solo al generar: nunca se confía en lo guardado.
            if (porcion.isLibre()) {
                grupo = grupoLibre(porcion);
                if (medios <= 0 || !grupo.etiqueta.equals(porcion.getGrupo()) || vacio(porcion.getAlimento())
                        || vacio(porcion.getMedida())) {
                    throw new ReglaNegocioException("Una porción elegida por la IA no es válida. Genera otra dieta.");
                }
                // Si las restricciones dejaron sin alimentos a todo un grupo, la dieta ya no puede usarlo.
                if (permitidos.stream().noneMatch(a -> a.grupo == grupo)) {
                    throw new ReglaNegocioException("El grupo «" + grupo.etiqueta + "» ya no está disponible con las alergias "
                            + "vigentes. Genera otra dieta.");
                }
            } else {
                // Porción del catálogo fijo: debe existir en el enum, estar permitida (sin alergias) y coincidir exactamente con la medida, grupo y nombre que el catálogo calcula.
                Alimento alimento;
                try {
                    alimento = Alimento.valueOf(porcion.getCodigoAlimento());
                } catch (IllegalArgumentException e) {
                    throw new ReglaNegocioException("Un alimento del plan ya no está en el catálogo SMAE. Genera otro borrador.");
                }
                if (!permitidos.contains(alimento)) {
                    throw new ReglaNegocioException("El plan incluye un alimento restringido (" + alimento.etiqueta
                            + "). Genera otro borrador con las alergias vigentes.");
                }
                PorcionPlan esperada = alimento.porcion(porcion.getTiempo(), medios);
                if (medios <= 0 || !esperada.getMedida().equals(porcion.getMedida())
                        || !esperada.getGrupo().equals(porcion.getGrupo()) || !esperada.getAlimento().equals(porcion.getAlimento())) {
                    throw new ReglaNegocioException("Una porción ya no coincide con el catálogo SMAE. Genera otro borrador.");
                }
                grupo = alimento.grupo;
            }
            // Aporte = equivalentes x valores del GRUPO (no del alimento ni de lo que diga la IA): así el cálculo es determinista.
            tiempos.add(porcion.getTiempo());
            double equivalentes = porcion.getEquivalentes();
            kcal += equivalentes * grupo.kcal;
            proteinas += equivalentes * grupo.proteinas;
            lipidos += equivalentes * grupo.lipidos;
            carbohidratos += equivalentes * grupo.carbohidratos;
        }
        // Tres comprobaciones: cubre todos los tiempos; los totales guardados son iguales a los recalculados; y cada total está dentro del margen de la meta.
        if (tiempos.size() != TIEMPOS.length || kcal != plan.getKcal() || proteinas != plan.getProteinas()
                || lipidos != plan.getLipidos() || carbohidratos != plan.getCarbohidratos()
                || !enTolerancia(kcal, plan.getMetaKcal(), plan.getMargenKcal())
                || !enTolerancia(proteinas, plan.getMetaProteinas(), plan.getMargenProteinas())
                || !enTolerancia(lipidos, plan.getMetaLipidos(), plan.getMargenLipidos())
                || !enTolerancia(carbohidratos, plan.getMetaCarbohidratos(), plan.getMargenCarbohidratos())) {
            throw new ReglaNegocioException("Las porciones no cumplen la meta guardada. Genera otro borrador.");
        }
        // Por último se valida la estructura de los platillos (uno por tiempo, sin alimentos prohibidos, etc.).
        Platillos.validarEstructura(plan);
    }

    /**
     * Reparte las cantidades por grupo en los tiempos de comida: cada grupo coloca porciones de hasta 1 equivalente (2 medios) en sus tiempos
     * preferidos, rotando; luego asegura que ningún tiempo quede vacío moviendo medios desde el más cargado; por último elige alimentos concretos
     * del grupo (rotando entre los permitidos) para dar variedad.
     */
    private static List<PorcionPlan> distribuir(int[] cantidades, Set<Alimento> permitidos) {
        int[][] distribucion = new int[TIEMPOS.length][GRUPOS.length];
        int[] totales = new int[TIEMPOS.length];
        for (Grupo grupo : GRUPOS) {
            int medios = cantidades[grupo.ordinal()];
            for (int i = 0; i < medios; i += 2) {
                int tiempo = grupo.tiempos[(i / 2) % grupo.tiempos.length].ordinal();
                int cantidad = Math.min(2, medios - i);
                distribucion[tiempo][grupo.ordinal()] += cantidad;
                totales[tiempo] += cantidad;
            }
        }
        // Garantiza que los cinco tiempos tengan al menos medio equivalente: el tiempo vacío toma uno del tiempo con más porciones.
        for (int tiempo = 0; tiempo < TIEMPOS.length; tiempo++) {
            if (totales[tiempo] > 0) {
                continue;
            }
            int donante = 0;
            for (int i = 1; i < TIEMPOS.length; i++) {
                if (totales[i] > totales[donante]) {
                    donante = i;
                }
            }
            int grupo = 0;
            for (int i = 1; i < GRUPOS.length; i++) {
                if (distribucion[donante][i] > distribucion[donante][grupo]) {
                    grupo = i;
                }
            }
            distribucion[donante][grupo]--;
            distribucion[tiempo][grupo]++;
            totales[donante]--;
            totales[tiempo]++;
        }
        List<PorcionPlan> porciones = new ArrayList<>();
        for (Grupo grupo : GRUPOS) {
            List<Alimento> opciones = permitidos.stream().filter(a -> a.grupo == grupo).collect(Collectors.toList());
            int seleccion = 0;
            for (TiempoComida tiempo : TIEMPOS) {
                int medios = distribucion[tiempo.ordinal()][grupo.ordinal()];
                if (medios > 0) {
                    porciones.add(opciones.get(seleccion++ % opciones.size()).porcion(tiempo, medios));
                }
            }
        }
        return porciones;
    }

    /** Grupo SMAE de una porción libre, leído del código "LIBRE_CEREAL" etc.; si es desconocido, se rechaza. */
    private static Grupo grupoLibre(PorcionPlan porcion) {
        try {
            return Grupo.valueOf(porcion.getCodigoAlimento().substring(PorcionPlan.PREFIJO_LIBRE.length()));
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("Una porción elegida por la IA tiene un grupo SMAE desconocido. Genera otra dieta.");
        }
    }

    private static boolean vacio(String texto) { return texto == null || texto.trim().isEmpty(); }

    private static boolean valido(Double valor) { return valor != null && Double.isFinite(valor) && valor >= 0; }

    // Un valor cuadra si está a no más de la tolerancia (margen) de la meta.
    private static boolean enTolerancia(double valor, double meta, double tolerancia) {
        return Math.abs(valor - meta) <= tolerancia;
    }

    /**
     * Búsqueda recursiva del mejor reparto. Primero recorre los grupos base; luego, para cereal, animal magro y grasa, calcula un rango
     * acotado de cantidades que puede caer dentro del margen (así se evita probar combinaciones imposibles) y evalúa cada candidata.
     */
    private static final class Busqueda {
        private final double metaKcal, metaProteinas, metaLipidos, metaCarbohidratos;
        private final double margenKcal, margenProteinas, margenLipidos, margenCarbohidratos;
        private final Set<Grupo> disponibles = EnumSet.noneOf(Grupo.class);
        private final int[] cantidades = new int[GRUPOS.length];
        private double mejorPuntuacion = Double.POSITIVE_INFINITY;
        private int[] mejor;
        private double kcal, proteinas, lipidos, carbohidratos;

        Busqueda(PlanTratamiento tratamiento, Set<Alimento> permitidos) {
            metaKcal = tratamiento.getMetaKcal();
            metaProteinas = tratamiento.getGramosProteinas();
            metaLipidos = tratamiento.getGramosLipidos();
            metaCarbohidratos = tratamiento.getGramosCarbohidratos();
            // Márgenes permitidos de desvío para energía y cada macro (definidos en PlanAlimenticio).
            margenKcal = PlanAlimenticio.margenEnergia(metaKcal);
            margenProteinas = PlanAlimenticio.margenMacro(metaProteinas);
            margenLipidos = PlanAlimenticio.margenMacro(metaLipidos);
            margenCarbohidratos = PlanAlimenticio.margenMacro(metaCarbohidratos);
            permitidos.forEach(alimento -> disponibles.add(alimento.grupo));
        }

        void recorrer(int indice, double energia, double p, double l, double hc) {
            if (indice == BASE.length) {
                completar(energia, p, l, hc);
                return;
            }
            Grupo grupo = BASE[indice];
            // Si el grupo no tiene ningún alimento permitido (por alergias), solo se prueba 0.
            int maximo = disponibles.contains(grupo) ? grupo.limiteBase : 0;
            for (int medios = 0; medios <= maximo; medios++) {
                cantidades[grupo.ordinal()] = medios;
                // medios -> equivalentes (cada 2 medios es 1 equivalente).
                double eq = medios / 2.0;
                recorrer(indice + 1, energia + eq * grupo.kcal, p + eq * grupo.proteinas,
                        l + eq * grupo.lipidos, hc + eq * grupo.carbohidratos);
            }
        }

        // Los tres grupos restantes completan carbohidratos, proteína y grasa, en ese orden.
        // Cada grupo restante se acota con el aporte que aún falta +/- el margen: cereal por carbohidratos, animal magro por proteína y grasa por lípidos y kcal.
        private void completar(double energia, double p, double l, double hc) {
            Grupo cereal = Grupo.CEREAL;
            Grupo animal = Grupo.ANIMAL_MAGRO;
            Grupo grasa = Grupo.GRASA;
            double hcRestantes = metaCarbohidratos - hc;
            int cerealMaximo = maximo(cereal, hcRestantes + margenCarbohidratos, cereal.carbohidratos);
            for (int c = minimo(cereal, hcRestantes - margenCarbohidratos, cereal.carbohidratos); c <= cerealMaximo; c++) {
                cantidades[cereal.ordinal()] = c;
                double nuevosHc = hc + c * cereal.carbohidratos / 2.0;
                double baseProteinas = p + c * cereal.proteinas / 2.0;
                double pRestantes = metaProteinas - baseProteinas;
                int animalMaximo = maximo(animal, pRestantes + margenProteinas, animal.proteinas);
                for (int a = minimo(animal, pRestantes - margenProteinas, animal.proteinas); a <= animalMaximo; a++) {
                    cantidades[animal.ordinal()] = a;
                    double nuevasProteinas = baseProteinas + a * animal.proteinas / 2.0;
                    double baseLipidos = l + a * animal.lipidos / 2.0;
                    double baseKcal = energia + (c * cereal.kcal + a * animal.kcal) / 2.0;
                    double lRestantes = metaLipidos - baseLipidos;
                    double kcalRestantes = metaKcal - baseKcal;
                    int grasaMinima = Math.max(minimo(grasa, lRestantes - margenLipidos, grasa.lipidos),
                            minimo(grasa, kcalRestantes - margenKcal, grasa.kcal));
                    int grasaMaxima = Math.min(maximo(grasa, lRestantes + margenLipidos, grasa.lipidos),
                            maximo(grasa, kcalRestantes + margenKcal, grasa.kcal));
                    for (int g = grasaMinima; g <= grasaMaxima; g++) {
                        cantidades[grasa.ordinal()] = g;
                        double nuevasKcal = baseKcal + g * grasa.kcal / 2.0;
                        evaluar(nuevasKcal, nuevasProteinas, baseLipidos + g * grasa.lipidos / 2.0, nuevosHc);
                    }
                }
            }
        }

        // Cantidad mínima de medios para alcanzar el aporte mínimo (ceil); 2 * aporte / aporte-por-equivalente convierte a medios.
        private int minimo(Grupo grupo, double aporteMinimo, int porEquivalente) {
            return disponibles.contains(grupo) ? Math.max(0, (int) Math.ceil(2 * aporteMinimo / porEquivalente)) : 0;
        }

        // Cantidad máxima de medios sin pasarse del aporte máximo (floor).
        private int maximo(Grupo grupo, double aporteMaximo, int porEquivalente) {
            return disponibles.contains(grupo) ? (int) Math.floor(2 * aporteMaximo / porEquivalente) : 0;
        }

        // Candidata completa: se descarta si algún total queda fuera del margen; si no, se puntúa y se conserva la mejor.
        private void evaluar(double energia, double p, double l, double hc) {
            if (!enTolerancia(energia, metaKcal, margenKcal) || !enTolerancia(p, metaProteinas, margenProteinas)
                    || !enTolerancia(l, metaLipidos, margenLipidos) || !enTolerancia(hc, metaCarbohidratos, margenCarbohidratos)) {
                return;
            }
            // Puntuación = suma de desvíos relativos a la meta (menor es mejor) más una penalización pequeña por alejarse de la cantidad preferida de cada grupo base.
            double puntuacion = Math.abs(energia - metaKcal) / metaKcal
                    + Math.abs(p - metaProteinas) / Math.max(1, metaProteinas)
                    + Math.abs(l - metaLipidos) / Math.max(1, metaLipidos)
                    + Math.abs(hc - metaCarbohidratos) / Math.max(1, metaCarbohidratos);
            int medios = 0;
            for (Grupo grupo : GRUPOS) {
                int cantidad = cantidades[grupo.ordinal()];
                medios += cantidad;
                if (grupo.limiteBase > 0 && disponibles.contains(grupo)) {
                    puntuacion += 0.015 * Math.abs(cantidad - grupo.preferenciaBase);
                }
            }
            // Se exige al menos un medio por tiempo de comida (para poder repartir) y que supere a la mejor puntuación previa.
            if (medios >= TIEMPOS.length && puntuacion < mejorPuntuacion) {
                mejorPuntuacion = puntuacion;
                mejor = Arrays.copyOf(cantidades, cantidades.length);
                kcal = energia;
                proteinas = p;
                lipidos = l;
                carbohidratos = hc;
            }
        }
    }
}
