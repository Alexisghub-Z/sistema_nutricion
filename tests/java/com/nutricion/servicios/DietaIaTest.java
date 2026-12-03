package com.nutricion.servicios;

import com.nutricion.asistente.IaNoDisponibleException;
import com.nutricion.asistente.ProveedorJson;
import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.entidades.Paciente;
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
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import javax.json.Json;
import javax.json.JsonArrayBuilder;
import javax.json.JsonObject;
import javax.json.JsonObjectBuilder;

/** Pruebas de la dieta con alimentos elegidos por la IA: Java pide los equivalentes y valida todo. */
public class DietaIaTest {

    private static int total;

    public static void main(String[] args) {
        PlanAlimenticio base = GeneradorPlanes.generar(tratamiento(1800, 20, 30, 50), EnumSet.allOf(Alimento.class));
        Map<TiempoComida, Map<Grupo, Integer>> pedido = DietaIa.distribucionDe(base);
        Set<String> sinRestricciones = Platillos.bloqueados(new ArrayList<String>());

        // ---- lo que Java pide
        int mediosBase = 0;
        for (PorcionPlan p : base.getPorciones()) {
            mediosBase += p.getMediosEquivalentes();
        }
        int mediosPedidos = 0;
        for (TiempoComida t : TiempoComida.values()) {
            for (int m : pedido.get(t).values()) {
                mediosPedidos += m;
            }
        }
        comprobar(mediosBase == mediosPedidos && mediosPedidos > 0, "Los equivalentes pedidos salen del cálculo de Java (los mismos del borrador SMAE)");
        comprobar("1.5".equals(DietaIa.equivalentes(3)) && "2".equals(DietaIa.equivalentes(4)) && "0.5".equals(DietaIa.equivalentes(1)),
                "Los medios se muestran como equivalentes (1.5, 2, 0.5)");

        // ---- una respuesta correcta
        DietaIa.Resultado bueno = DietaIa.interpretar(respuesta(pedido, null), pedido, sinRestricciones);
        comprobar(bueno.limpio(), "Una dieta que cuadra en cada grupo y tiempo es válida");
        comprobar(bueno.porciones.stream().allMatch(PorcionPlan::isLibre), "Las porciones de la IA se marcan como libres");
        PlanAlimenticio plan = DietaIa.armar(base, bueno);
        comprobar(plan.isCuadra() && plan.isGeneradaConIa() && !base.isGeneradaConIa(), "El borrador de la IA se identifica como tal");
        comprobar(plan.getKcal() == base.getKcal() && plan.getProteinas() == base.getProteinas() && plan.getLipidos() == base.getLipidos()
                && plan.getCarbohidratos() == base.getCarbohidratos(), "Las kcal y los macros no cambian: salen de los equivalentes, no de la IA");
        comprobar(!plan.getFolioBorrador().equals(base.getFolioBorrador()), "Es un borrador nuevo");
        GeneradorPlanes.validar(plan, EnumSet.allOf(Alimento.class));
        comprobar(true, "El plan con alimentos de la IA pasa la validación de Java contra la meta");
        DietaIa.Resultado dividido = DietaIa.interpretar(respuesta(pedido, "dividido"), pedido, sinRestricciones);
        comprobar(dividido.limpio() && dividido.porciones.size() > bueno.porciones.size(),
                "Varios alimentos pueden cubrir un grupo si la suma cuadra");
        Platillos.validarTextosPorciones(plan, sinRestricciones);
        comprobar(true, "Sin restricciones, el texto de los alimentos es válido");

        // ---- equivalentes que no cuadran
        DietaIa.Resultado demas = DietaIa.interpretar(respuesta(pedido, "demas"), pedido, sinRestricciones);
        comprobar(!demas.limpio() && demas.discrepancias.size() == 1 && demas.discrepancias.get(0).contains("se pidieron")
                && demas.violaciones.isEmpty(), "Un equivalente de más se reporta como discrepancia");
        PlanAlimenticio conDiscrepancia = DietaIa.armar(base, demas);
        comprobar(!conDiscrepancia.isCuadra() && conDiscrepancia.getDiscrepancias().size() == 1,
                "El borrador con discrepancias se marca como no aprobable");
        DietaIa.Resultado sinCena = DietaIa.interpretar(respuesta(pedido, "sinCena"), pedido, sinRestricciones);
        comprobar(!sinCena.discrepancias.isEmpty() && sinCena.discrepancias.stream().allMatch(d -> d.startsWith("Cena")),
                "Un tiempo omitido genera una discrepancia por cada grupo que se pidió");
        DietaIa.Resultado ajeno = DietaIa.interpretar(respuesta(pedido, "grupoAjeno"), pedido, sinRestricciones);
        comprobar(ajeno.discrepancias.stream().anyMatch(d -> d.contains("se pidieron 0")), "Un grupo que no se pidió se reporta");

        // ---- las medidas de alimentos conocidos las calcula Java (la IA se equivocó en la prueba real con el modelo ligero)
        Map<TiempoComida, Map<Grupo, Integer>> unSolo = new java.util.EnumMap<>(TiempoComida.class);
        for (TiempoComida t : TiempoComida.values()) {
            unSolo.put(t, new java.util.EnumMap<Grupo, Integer>(Grupo.class));
        }
        unSolo.get(TiempoComida.DESAYUNO).put(Grupo.ANIMAL_MAGRO, 3);
        unSolo.get(TiempoComida.COMIDA).put(Grupo.CEREAL, 7);
        unSolo.get(TiempoComida.CENA).put(Grupo.GRASA, 7);
        String conMedidasMalas = "{\"tiempos\":["
                + "{\"tiempo\":\"DESAYUNO\",\"alimentos\":[{\"grupo\":\"ANIMAL_MAGRO\",\"equivalentes\":1.5,\"alimento\":\"Atún fresco\",\"medida\":\"60 g\"}]},"
                + "{\"tiempo\":\"COMIDA\",\"alimentos\":[{\"grupo\":\"CEREAL\",\"equivalentes\":3.5,\"alimento\":\"Pasta cocida\",\"medida\":\"1.5 tazas\"}]},"
                + "{\"tiempo\":\"CENA\",\"alimentos\":[{\"grupo\":\"GRASA\",\"equivalentes\":3.5,\"alimento\":\"Aguacate\",\"medida\":\"1 pieza\"}]}]}";
        DietaIa.Resultado corregido = DietaIa.interpretar(conMedidasMalas, unSolo, sinRestricciones);
        comprobar(corregido.limpio(), "Las medidas equivocadas no son una discrepancia: Java las corrige");
        Map<String, String> medidas = new java.util.HashMap<>();
        for (PorcionPlan p : corregido.porciones) {
            medidas.put(p.getAlimento(), p.getMedida());
        }
        comprobar("45 g".equals(medidas.get("Atún fresco")), "1.5 equivalentes de atún son 45 g, no los 60 g de la IA");
        comprobar("1 3/4 taza".equals(medidas.get("Pasta cocida")) || "1 3/4 tazas".equals(medidas.get("Pasta cocida")),
                "3.5 equivalentes de pasta cocida son 1 3/4 tazas, no 1.5");
        comprobar("1 1/6 pieza".equals(medidas.get("Aguacate")) || "1 1/6 piezas".equals(medidas.get("Aguacate")),
                "3.5 equivalentes de aguacate son 1 1/6 pieza, no 1 pieza");
        String propio = conMedidasMalas.replace("\"Atún fresco\"", "\"Pescado a la plancha\"");
        comprobar("60 g".equals(medidaDe(DietaIa.interpretar(propio, unSolo, sinRestricciones), "Pescado a la plancha")),
                "La medida de un alimento que Java no conoce se respeta tal cual");
        String grupoEquivocado = conMedidasMalas.replace("\"grupo\":\"CEREAL\"", "\"grupo\":\"LEGUMINOSA\"");
        comprobar(DietaIa.interpretar(grupoEquivocado, unSolo, sinRestricciones).discrepancias.stream().anyMatch(d -> d.contains("es del grupo")),
                "Un alimento conocido en el grupo equivocado es una discrepancia");

        // ---- formato inválido (se rechaza, no se interpreta)
        rechazaInterpretar("Claro, aquí tienes tu dieta", pedido, sinRestricciones, "formato esperado");
        rechazaInterpretar("{\"tiempos\":\"no es lista\"}", pedido, sinRestricciones, "lista de tiempos");
        rechazaInterpretar(respuesta(pedido, "tiempoInventado"), pedido, sinRestricciones, "desconocido");
        rechazaInterpretar(respuesta(pedido, "grupoInventado"), pedido, sinRestricciones, "grupo SMAE desconocido");
        rechazaInterpretar(respuesta(pedido, "eqTexto"), pedido, sinRestricciones, "como número");
        rechazaInterpretar(respuesta(pedido, "eqCuarto"), pedido, sinRestricciones, "múltiplos de 0.5");
        rechazaInterpretar(respuesta(pedido, "eqEnorme"), pedido, sinRestricciones, "múltiplos de 0.5");
        rechazaInterpretar(respuesta(pedido, "alimentoVacio"), pedido, sinRestricciones, "vacío o es demasiado largo");
        rechazaInterpretar(respuesta(pedido, "medidaLarga"), pedido, sinRestricciones, "demasiado larga");
        rechazaInterpretar(respuesta(pedido, "sinAlimentos"), pedido, sinRestricciones, "lista de alimentos");
        rechazaInterpretar(respuesta(pedido, "demasiados"), pedido, sinRestricciones, "demasiados alimentos");

        // ---- alimentos restringidos
        Set<String> cacahuate = Platillos.bloqueados(Arrays.asList("Cacahuate"));
        DietaIa.Resultado alergico = DietaIa.interpretar(respuesta(pedido, "texto:Crema de cacahuate"), pedido, cacahuate);
        comprobar(alergico.violaciones.size() == 1 && alergico.violaciones.get(0).contains("cacahuate"),
                "Un alimento que nombra un alérgeno se reporta (aunque no esté en el catálogo)");
        Set<String> sinLacteos = Platillos.bloqueados(Platillos.terminosDe(EnumSet.of(Alimento.LECHE)));
        comprobar(DietaIa.interpretar(respuesta(pedido, "texto:Queso panela"), pedido, sinLacteos).violaciones.stream()
                .anyMatch(v -> v.contains("«queso»")), "Sin lácteos tampoco se acepta queso");
        PlanAlimenticio contaminado = DietaIa.armar(base, alergico);
        rechaza(() -> Platillos.validarTextosPorciones(contaminado, cacahuate), "restringido");

        // ---- orquestación con la IA: reintento, discrepancias y fallas
        final AtomicInteger llamadas = new AtomicInteger();
        final List<String> peticiones = new ArrayList<>();
        ProveedorJson buena = (sistema, usuario, max, seg) -> {
            llamadas.incrementAndGet();
            peticiones.add(usuario);
            return respuesta(pedido, null);
        };
        comprobar(DietaIa.generar(buena, base, sinRestricciones, new ArrayList<String>()).limpio() && llamadas.get() == 1,
                "Si la primera respuesta cuadra, se usa una sola llamada");
        llamadas.set(0);
        peticiones.clear();
        ProveedorJson primeroMala = (sistema, usuario, max, seg) -> {
            peticiones.add(usuario);
            return respuesta(pedido, llamadas.incrementAndGet() == 1 ? "demas" : null);
        };
        comprobar(DietaIa.generar(primeroMala, base, sinRestricciones, new ArrayList<String>()).limpio() && llamadas.get() == 2,
                "Si no cuadra, se reintenta una vez y se corrige");
        comprobar(peticiones.get(1).contains("NO es válida") && peticiones.get(1).contains("se pidieron"),
                "El reintento le dice a la IA qué grupo no cuadró");
        llamadas.set(0);
        ProveedorJson siempreMala = (sistema, usuario, max, seg) -> {
            llamadas.incrementAndGet();
            return respuesta(pedido, "demas");
        };
        DietaIa.Resultado sinCuadrar = DietaIa.generar(siempreMala, base, sinRestricciones, new ArrayList<String>());
        comprobar(llamadas.get() == 2 && !sinCuadrar.discrepancias.isEmpty(),
                "Si tras el reintento no cuadra, se devuelve con las discrepancias para mostrarlas");
        llamadas.set(0);
        ProveedorJson alergenoSiempre = (sistema, usuario, max, seg) -> {
            llamadas.incrementAndGet();
            return respuesta(pedido, "texto:Crema de cacahuate");
        };
        rechaza(() -> DietaIa.generar(alergenoSiempre, base, cacahuate, new ArrayList<String>()), "alimento restringido");
        comprobar(llamadas.get() == 2, "Un alimento restringido se reintenta una vez y después se rechaza");
        llamadas.set(0);
        ProveedorJson formatoPrimero = (sistema, usuario, max, seg) ->
                llamadas.incrementAndGet() == 1 ? "no es json" : respuesta(pedido, null);
        comprobar(DietaIa.generar(formatoPrimero, base, sinRestricciones, new ArrayList<String>()).limpio() && llamadas.get() == 2,
                "Un formato inválido también se reintenta una vez");
        ProveedorJson formatoSiempre = (sistema, usuario, max, seg) -> "no es json";
        rechaza(() -> DietaIa.generar(formatoSiempre, base, sinRestricciones, new ArrayList<String>()), "formato esperado");
        ProveedorJson caido = (sistema, usuario, max, seg) -> {
            throw new IaNoDisponibleException("caída");
        };
        rechaza(() -> DietaIa.generar(caido, base, sinRestricciones, new ArrayList<String>()), "La IA no respondió");

        // ---- prompts
        String sistema = DietaIa.sistema(cacahuate);
        comprobar(sistema.contains("PROHIBIDOS") && sistema.contains("cacahuate") && sistema.contains("Tortilla de maíz: 1 pieza")
                && sistema.contains("Pasta cocida: 1/2 taza") && sistema.contains("No des consejos médicos"),
                "Las instrucciones llevan los alimentos prohibidos, las porciones verificadas y reglas de seguridad");
        comprobar(!DietaIa.sistema(sinRestricciones).contains("PROHIBIDOS"), "Sin restricciones no se menciona nada prohibido");
        String peticion = DietaIa.peticion(base, pedido, Arrays.asList("más variedad en la cena"));
        comprobar(peticion.contains("DESAYUNO:") && peticion.contains("CENA:") && peticion.contains("más variedad en la cena")
                && peticion.contains("1800 kcal") && peticion.contains("Grupos válidos"), "La petición lleva la meta, los equivalentes por tiempo y las indicaciones");
        comprobar(!peticion.contains("Paciente") && !peticion.contains("@"), "La petición no lleva datos del paciente");

        // ---- validación al aprobar
        PlanAlimenticio sinLeche = DietaIa.armar(base, DietaIa.interpretar(respuesta(pedido, null), pedido, sinRestricciones));
        final String etiquetaDelPrimero = sinLeche.getPorciones().get(0).getGrupo();
        Set<Alimento> permitidosSinGrupo = EnumSet.allOf(Alimento.class);
        permitidosSinGrupo.removeIf(a -> a.grupo.etiqueta.equals(etiquetaDelPrimero));
        rechaza(() -> GeneradorPlanes.validar(sinLeche, permitidosSinGrupo), "ya no está disponible");
        PlanAlimenticio grupoRaro = base.conPorciones(Arrays.asList(new PorcionPlan(TiempoComida.DESAYUNO, "LIBRE_XYZ", "Algo", "Algo", 2, "1 pieza")),
                70, 2, 0, 15);
        rechaza(() -> GeneradorPlanes.validar(grupoRaro, EnumSet.allOf(Alimento.class)), "grupo SMAE desconocido");

        // ---- aprobar: el servidor se niega aunque llegue una petición forzada (la comprobación va antes de tocar la base)
        PlanAlimenticioFacade fachada = new PlanAlimenticioFacade();
        rechaza(() -> fachada.aprobar(1L, 1L, conDiscrepancia, true), "no cuadran con los equivalentes");
        rechaza(() -> fachada.aprobar(1L, 1L, plan, false), "confirma la revisión");

        // ---- servicio: validaciones previas a cualquier llamada
        DietaIaService servicio = new DietaIaService();
        ProveedorJson noDebeLlamarse = (s, u, m, seg) -> {
            throw new AssertionError("No debía consultarse a la IA");
        };
        rechaza(() -> servicio.ajustar(1L, 1L, "  ", plan, new AjustesPlan(), noDebeLlamarse), "Escribe el ajuste");
        rechaza(() -> servicio.ajustar(1L, 1L, "sin lácteos", null, new AjustesPlan(), noDebeLlamarse), "Genera primero el borrador");
        ProveedorJson rechazaCalorias = (s, u, m, seg) -> "{\"rechazar\":true,\"motivo\":\"Pide cambiar las calorías.\"}";
        rechaza(() -> servicio.ajustar(1L, 1L, "baja las calorías", plan, new AjustesPlan(), rechazaCalorias), "Cálculo dietético");
        for (String propiedad : new String[]{"endpoint", "apiKey", "modelo"}) {
            System.clearProperty("nutricion.ia." + propiedad);
        }
        rechaza(() -> servicio.generar(1L, 1L, new AjustesPlan()), "La IA no está configurada");
        comprobar(!servicio.iaConfigurada(), "Sin propiedades la IA figura como no configurada");

        // ---- HU-29: ingredientes de la cocina oaxaqueña, medidas, restricciones y preferencia regional
        comprobar(Alimento.values().length == 22 && Alimento.values().length - 16 == 6, "El catálogo amplía 6 alimentos regionales a los 16 base");
        int regionales = 0;
        for (Alimento a : Alimento.values()) {
            if (a.regional()) {
                regionales++;
            }
        }
        comprobar(regionales == 6 && !Alimento.NOPAL.regional() && Alimento.MANGO.regional(), "Solo los alimentos oaxaqueños se marcan como regionales");
        comprobar("1/2 taza".equals(Alimento.MANGO.medida(2)) && "1 taza".equals(Alimento.MANGO.medida(4)),
                "Mango: 1/2 taza por equivalente y 1 taza por dos");
        comprobar("1 taza".equals(Alimento.QUELITES.medida(2)) && "30 g".equals(Alimento.QUESO_OAXACA.medida(2))
                && "10 g".equals(Alimento.CHAPULINES.medida(2)), "Medidas de quelites, queso Oaxaca y chapulines");
        Paciente intolerante = new Paciente();
        intolerante.setIntolerancias("lactosa");
        comprobar(!CatalogoSmae.permitidos(intolerante, new ArrayList<com.nutricion.entidades.Alergia>()).contains(Alimento.QUESO_OAXACA)
                && CatalogoSmae.permitidos(intolerante, new ArrayList<com.nutricion.entidades.Alergia>()).contains(Alimento.QUELITES),
                "Sin lácteos se excluye el queso Oaxaca y no los quelites");
        AjustesPlan preferencia = new AjustesPlan();
        preferencia.fijarPreferenciaRegional(true);
        comprobar(preferencia.getEstilos().contains(AjustesPlan.ESTILO_REGIONAL) && preferencia.getTotal() == 0,
                "La preferencia regional es un estilo y no cuenta como ajuste del nutriólogo");
        preferencia.fijarPreferenciaRegional(true);
        comprobar(preferencia.getEstilos().size() == 1, "La preferencia regional no se duplica");
        preferencia.fijarPreferenciaRegional(false);
        comprobar(preferencia.getEstilos().isEmpty(), "Desactivar la preferencia regional la retira");
        comprobar(DietaIa.peticion(base, pedido, Arrays.asList(AjustesPlan.ESTILO_REGIONAL)).contains("oaxaqueña"),
                "La petición a la IA lleva la preferencia regional");
        comprobar(DietaIa.sistema(sinRestricciones).contains("Queso Oaxaca") && DietaIa.sistema(sinRestricciones).contains("Chapulines"),
                "La tabla de porciones que recibe la IA incluye los alimentos regionales");
        System.out.println("RESULTADO " + total + " comprobaciones de la dieta con IA correctas");
    }

    // ------------------------------------------------------------------ respuestas de la IA simulada

    /**
     * Respuesta de la IA para lo pedido. {@code defecto} introduce un detalle: dividido, demas, sinCena,
     * grupoAjeno, tiempoInventado, grupoInventado, eqTexto, eqCuarto, eqEnorme, alimentoVacio, medidaLarga,
     * sinAlimentos, demasiados, texto:...
     */
    private static String respuesta(Map<TiempoComida, Map<Grupo, Integer>> pedido, String defecto) {
        JsonArrayBuilder tiempos = Json.createArrayBuilder();
        boolean primero = true;
        for (TiempoComida tiempo : TiempoComida.values()) {
            if ("sinCena".equals(defecto) && tiempo == TiempoComida.CENA) {
                continue;
            }
            JsonArrayBuilder alimentos = Json.createArrayBuilder();
            boolean primeraEnTiempo = true;
            for (Grupo grupo : Grupo.values()) {
                Integer medios = pedido.get(tiempo).get(grupo);
                if (medios == null || medios == 0) {
                    continue;
                }
                Alimento a = alimentoDe(grupo);
                boolean afectar = primero && primeraEnTiempo;
                if (afectar && "demas".equals(defecto)) {
                    alimentos.add(alimento(grupo.name(), (medios + 1) / 2.0, a.etiqueta, a.medida(medios + 1)));
                } else if ("dividido".equals(defecto) && medios >= 2) {
                    alimentos.add(alimento(grupo.name(), (medios - 1) / 2.0, a.etiqueta, a.medida(medios - 1)));
                    alimentos.add(alimento(grupo.name(), 0.5, "Otro de " + a.etiqueta.toLowerCase(), a.medida(1)));
                } else if (afectar && "eqTexto".equals(defecto)) {
                    alimentos.add(Json.createObjectBuilder().add("grupo", grupo.name()).add("equivalentes", "dos")
                            .add("alimento", a.etiqueta).add("medida", a.medida(medios)).build());
                } else if (afectar && "eqCuarto".equals(defecto)) {
                    alimentos.add(alimento(grupo.name(), 0.25, a.etiqueta, a.medida(medios)));
                } else if (afectar && "eqEnorme".equals(defecto)) {
                    alimentos.add(alimento(grupo.name(), 25, a.etiqueta, a.medida(medios)));
                } else if (afectar && "alimentoVacio".equals(defecto)) {
                    alimentos.add(alimento(grupo.name(), medios / 2.0, "  ", a.medida(medios)));
                } else if (afectar && "medidaLarga".equals(defecto)) {
                    alimentos.add(alimento(grupo.name(), medios / 2.0, a.etiqueta, new String(new char[80]).replace('\0', 'm')));
                } else if (afectar && "grupoInventado".equals(defecto)) {
                    alimentos.add(alimento("DULCES", medios / 2.0, a.etiqueta, a.medida(medios)));
                } else if (afectar && defecto != null && defecto.startsWith("texto:")) {
                    alimentos.add(alimento(grupo.name(), medios / 2.0, defecto.substring(6), a.medida(medios)));
                } else {
                    alimentos.add(alimento(grupo.name(), medios / 2.0, a.etiqueta, a.medida(medios)));
                }
                primeraEnTiempo = false;
            }
            if (primero && "grupoAjeno".equals(defecto)) {
                Grupo ajeno = null;
                for (Grupo g : Grupo.values()) {
                    Integer m = pedido.get(tiempo).get(g);
                    if (m == null || m == 0) {
                        ajeno = g;
                        break;
                    }
                }
                if (ajeno != null) {
                    alimentos.add(alimento(ajeno.name(), 1, alimentoDe(ajeno).etiqueta, alimentoDe(ajeno).medida(2)));
                }
            }
            if (primero && "demasiados".equals(defecto)) {
                for (int i = 0; i < 13; i++) {
                    alimentos.add(alimento(Grupo.VERDURA.name(), 0.5, "Verdura " + i, "1 taza"));
                }
            }
            JsonObjectBuilder o = Json.createObjectBuilder().add("tiempo", primero && "tiempoInventado".equals(defecto) ? "MERIENDA" : tiempo.name());
            if (primero && "sinAlimentos".equals(defecto)) {
                o.add("nota", "sin alimentos");
            } else {
                o.add("alimentos", alimentos);
            }
            tiempos.add(o.build());
            primero = false;
        }
        return Json.createObjectBuilder().add("mensaje", "Dieta de prueba").add("tiempos", tiempos).build().toString();
    }

    private static JsonObject alimento(String grupo, double equivalentes, String nombre, String medida) {
        return Json.createObjectBuilder().add("grupo", grupo).add("equivalentes", equivalentes)
                .add("alimento", nombre).add("medida", medida).build();
    }

    private static String medidaDe(DietaIa.Resultado r, String alimento) {
        for (PorcionPlan p : r.porciones) {
            if (p.getAlimento().equals(alimento)) {
                return p.getMedida();
            }
        }
        return null;
    }

    private static Alimento alimentoDe(Grupo grupo) {
        for (Alimento a : Alimento.values()) {
            if (a.grupo == grupo) {
                return a;
            }
        }
        throw new IllegalStateException(grupo.name());
    }

    private static PlanTratamiento tratamiento(double kcal, int proteinas, int lipidos, int carbohidratos) {
        PlanTratamiento t = new PlanTratamiento();
        t.setId(1L);
        t.setMetaKcal(kcal);
        t.setPctProteinas(proteinas);
        t.setPctLipidos(lipidos);
        t.setPctCarbohidratos(carbohidratos);
        t.recalcularMacros();
        return t;
    }

    private static void rechazaInterpretar(String contenido, Map<TiempoComida, Map<Grupo, Integer>> pedido,
            Set<String> bloqueados, String fragmento) {
        rechaza(() -> DietaIa.interpretar(contenido, pedido, bloqueados), fragmento);
    }

    private static void comprobar(boolean correcto, String caso) {
        if (!correcto) {
            throw new AssertionError(caso);
        }
        total++;
    }

    /** La acción debe rechazarse con una regla de negocio cuyo mensaje contenga el fragmento. */
    private static void rechaza(Runnable accion, String fragmento) {
        try {
            accion.run();
        } catch (ReglaNegocioException esperado) {
            if (!esperado.getMessage().toLowerCase().contains(fragmento.toLowerCase())) {
                throw new AssertionError("Se rechazó, pero con otro mensaje. Esperado: «" + fragmento
                        + "». Recibido: «" + esperado.getMessage() + "»");
            }
            total++;
            return;
        }
        throw new AssertionError("Se esperaba el rechazo: " + fragmento);
    }
}
