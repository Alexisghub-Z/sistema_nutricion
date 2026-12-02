package com.nutricion.servicios;

import com.nutricion.asistente.IaNoDisponibleException;
import com.nutricion.asistente.ProveedorJson;
import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.entidades.PlanTratamiento;
import com.nutricion.entidades.PlatilloPlan;
import com.nutricion.entidades.TiempoComida;
import com.nutricion.servicios.CatalogoSmae.Alimento;
import com.nutricion.util.ReglaNegocioException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import javax.json.Json;
import javax.json.JsonArrayBuilder;
import javax.json.JsonObjectBuilder;

/** Pruebas de los platillos con IA: la IA propone y Java valida. Sin red ni base de datos. */
public class PlatillosIaTest {

    private static int total;

    public static void main(String[] args) {
        PlanAlimenticio plan = GeneradorPlanes.generar(tratamiento(1800, 20, 30, 50), EnumSet.allOf(Alimento.class));
        Set<String> sinRestricciones = Platillos.bloqueados(new ArrayList<String>());

        // ---- respuesta válida
        List<PlatilloPlan> platillos = PlatillosIa.interpretarPlatillos(respuesta(plan, null), plan, sinRestricciones);
        comprobar(platillos.size() == 5, "Una respuesta válida da un platillo por tiempo de comida");
        boolean ordenados = true;
        for (int i = 0; i < 5; i++) {
            ordenados &= platillos.get(i).getTiempo() == TiempoComida.values()[i];
        }
        comprobar(ordenados, "Los platillos salen en el orden de los tiempos de comida");
        PlatilloPlan desayuno = platillos.get(1 - 1);
        comprobar(new java.util.HashSet<>(desayuno.getCodigos()).equals(Platillos.codigosDe(plan, TiempoComida.DESAYUNO)),
                "Los ingredientes son exactamente los alimentos asignados al tiempo");
        comprobar(desayuno.getIngredientes().contains(Alimento.valueOf(desayuno.getCodigos().get(0)).etiqueta),
                "Los nombres de los ingredientes salen del catálogo, no de la IA");

        // ---- respuestas inválidas: nada de esto llega al borrador
        rechaza(() -> PlatillosIa.interpretarPlatillos("Claro, aquí tienes tus platillos", plan, sinRestricciones), "formato esperado");
        rechaza(() -> PlatillosIa.interpretarPlatillos("{\"platillos\": \"no es lista\"}", plan, sinRestricciones), "lista de platillos");
        rechaza(() -> PlatillosIa.interpretarPlatillos("{}", plan, sinRestricciones), "lista de platillos");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "sinCena"), plan, sinRestricciones), "Falta el platillo de Cena");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "duplicado"), plan, sinRestricciones), "más de un platillo");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "tiempoInventado"), plan, sinRestricciones), "desconocido");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "ingredienteDeMas"), plan, sinRestricciones), "deben ser exactamente");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "ingredienteDeMenos"), plan, sinRestricciones), "deben ser exactamente");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "codigoInventado"), plan, sinRestricciones), "deben ser exactamente");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "nombreLargo"), plan, sinRestricciones), "demasiado largo");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "sinDescripcion"), plan, sinRestricciones), "nombre o descripción");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "ingredienteNoTexto"), plan, sinRestricciones), "no es un código");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "sinIngredientes"), plan, sinRestricciones), "no lista sus ingredientes");
        String larga = new String(new char[600]).replace('\0', 'b');
        List<PlatilloPlan> truncados = PlatillosIa.interpretarPlatillos(respuesta(plan, "descripcion:" + larga), plan, sinRestricciones);
        comprobar(truncados.get(0).getDescripcion().length() <= Platillos.MAXIMO_DESCRIPCION
                && truncados.get(0).getDescripcion().endsWith("…"), "Una descripción larga se recorta");
        comprobar(!PlatillosIa.limpiar("a\u0000b\n\n  c\t").contains("\u0000") && PlatillosIa.limpiar("a\u0000b\n\n  c\t").equals("a b c"),
                "Se quitan los caracteres de control y los espacios repetidos");

        // ---- alergias y alimentos que no corresponden
        Set<String> alergiaCacahuate = Platillos.bloqueados(Arrays.asList("cacahuate"));
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "texto:Con salsa de cacahuates"), plan, alergiaCacahuate),
                "restringido");
        Set<String> sinLacteos = Platillos.bloqueados(Platillos.terminosDe(EnumSet.of(Alimento.LECHE)));
        comprobar(sinLacteos.containsAll(Arrays.asList("leche", "queso", "yogur", "crema", "mantequilla")),
                "Quitar la leche bloquea sus equivalentes (queso, yogur, crema...)");
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "texto:Gratinado con queso"), plan, sinLacteos), "restringido");
        Set<String> gluten = Platillos.bloqueados(Arrays.asList("Gluten / trigo"));
        comprobar(gluten.contains("pan") && gluten.contains("pasta") && gluten.contains("trigo"), "Gluten bloquea pan, pasta y trigo");
        comprobar(Platillos.menciona(" sopa de frijoles ", "frijol") && !Platillos.menciona(" sopa de frijolitos ", "frijol")
                && !Platillos.menciona(" crema de calabaza ", "crema de calabacita"), "La mención es por palabra completa, en singular o plural");
        // un alimento del catálogo que no es de ese tiempo no se puede nombrar
        Set<Alimento> delDesayuno = Platillos.alimentosDe(plan, TiempoComida.DESAYUNO);
        Alimento ajeno = null;
        for (Alimento a : Alimento.values()) {
            if (!delDesayuno.contains(a) && a != Alimento.LECHE) {
                ajeno = a;
                break;
            }
        }
        final String nombreAjeno = CatalogoSmae.terminosDe(ajeno).iterator().next();
        rechaza(() -> PlatillosIa.interpretarPlatillos(respuesta(plan, "texto:Con " + nombreAjeno + " fresco"), plan, sinRestricciones),
                "no está en las porciones");
        comprobar(PlatillosIa.interpretarPlatillos(respuesta(plan, "texto:Con sal, limón y chile"), plan, sinRestricciones).size() == 5,
                "Sal, limón y chile están permitidos");

        // ---- petición a la IA
        String peticion = PlatillosIa.peticionPlatillos(plan, null);
        comprobar(peticion.contains("DESAYUNO:") && peticion.contains("CENA:") && peticion.contains(plan.getPorciones().get(0).getCodigoAlimento())
                && peticion.contains(plan.getPorciones().get(0).getMedida()), "La petición lleva alimentos, códigos y medidas por tiempo");
        AjustesPlan ajustes = new AjustesPlan();
        ajustes.agregar("más variedad en la cena", new java.util.HashSet<String>(), "más variedad en la cena");
        comprobar(PlatillosIa.peticionPlatillos(plan, ajustes).contains("más variedad en la cena"), "Los ajustes de estilo viajan a la IA");
        comprobar(PlatillosIa.sistemaPlatillos().contains("EXACTAMENTE") && PlatillosIa.sistemaPlatillos().contains("No des consejos médicos"),
                "Las instrucciones exigen los alimentos exactos y prohíben consejos médicos");

        // ---- reintento y fallas del proveedor
        final AtomicInteger llamadas = new AtomicInteger();
        final List<String> peticiones = new ArrayList<>();
        ProveedorJson primeroMalo = (sistema, usuario, max, seg) -> {
            peticiones.add(usuario);
            return llamadas.incrementAndGet() == 1 ? "no es json" : respuesta(plan, null);
        };
        comprobar(PlatillosIa.proponer(primeroMalo, plan, sinRestricciones, new AjustesPlan()).size() == 5 && llamadas.get() == 2,
                "Si la primera respuesta no sirve, se reintenta una vez");
        comprobar(peticiones.get(1).contains("rechazada"), "El reintento le dice a la IA por qué se rechazó");
        llamadas.set(0);
        ProveedorJson siempreMalo = (sistema, usuario, max, seg) -> {
            llamadas.incrementAndGet();
            return respuesta(plan, "ingredienteDeMas");
        };
        rechaza(() -> PlatillosIa.proponer(siempreMalo, plan, sinRestricciones, new AjustesPlan()), "no pudo proponer platillos válidos");
        comprobar(llamadas.get() == 2, "Solo se reintenta una vez");
        ProveedorJson caido = (sistema, usuario, max, seg) -> {
            throw new IaNoDisponibleException("caída");
        };
        rechaza(() -> PlatillosIa.proponer(caido, plan, sinRestricciones, new AjustesPlan()), "La IA no respondió");

        // ---- ajustes en lenguaje natural
        PlatillosIa.Ajuste sinLacteosAjuste = PlatillosIa.leerAjuste("{\"excluirAlimentos\":[\"LECHE\"],\"estilo\":\"\",\"rechazar\":false}");
        comprobar(sinLacteosAjuste.rechazo == null && sinLacteosAjuste.excluir.equals(new java.util.HashSet<>(Arrays.asList("LECHE"))),
                "«Sin lácteos» se entiende como quitar la leche");
        PlatillosIa.Ajuste variedad = PlatillosIa.leerAjuste("{\"excluirAlimentos\":[],\"estilo\":\"  más variedad en la cena \"}");
        comprobar(variedad.excluir.isEmpty() && variedad.estilo.equals("más variedad en la cena"), "«Más variedad en la cena» es solo de estilo");
        PlatillosIa.Ajuste rechazado = PlatillosIa.leerAjuste("{\"rechazar\":true,\"motivo\":\"Pide cambiar las calorías.\"}");
        comprobar(rechazado.rechazo.equals("Pide cambiar las calorías.") && rechazado.excluir.isEmpty(), "Cambiar calorías se rechaza");
        comprobar(PlatillosIa.leerAjuste("{\"rechazar\":true}").rechazo != null, "Rechazo sin motivo usa uno general");
        rechaza(() -> PlatillosIa.leerAjuste("{\"excluirAlimentos\":[\"QUESO\"]}"), "no está en el catálogo");
        rechaza(() -> PlatillosIa.leerAjuste("sin json"), "formato esperado");
        comprobar(PlatillosIa.leerAjuste("{\"excluirAlimentos\":[\"leche\", 5, null]}").excluir.equals(new java.util.HashSet<>(Arrays.asList("LECHE"))),
                "Los códigos se normalizan y lo que no es texto se ignora");
        String estiloLargo = new String(new char[500]).replace('\0', 'e');
        comprobar(PlatillosIa.leerAjuste("{\"estilo\":\"" + estiloLargo + "\"}").estilo.length() == AjustesPlan.MAXIMO_CARACTERES,
                "El estilo se limita a 200 caracteres");
        comprobar(PlatillosIa.sistemaAjuste().contains("LECHE: Leche descremada") && PlatillosIa.sistemaAjuste().contains("No puedes cambiar las calorías"),
                "Las instrucciones del ajuste listan el catálogo y prohíben cambiar la meta");

        // ---- acumulación de ajustes
        AjustesPlan acumulados = new AjustesPlan();
        comprobar(acumulados.isVacio() && acumulados.getResumen().isEmpty(), "Sin ajustes el resumen está vacío");
        AjustesPlan copia = acumulados.copia();
        copia.agregar("sin lácteos", new java.util.HashSet<>(Arrays.asList("LECHE")), "");
        comprobar(acumulados.isVacio() && !copia.isVacio(), "Una copia no altera el original");
        acumulados.reemplazarCon(copia);
        acumulados.reemplazarCon(copia.copia());
        AjustesPlan sucesivos = copia.copia();
        sucesivos.agregar("más variedad en la cena", new java.util.HashSet<String>(), "más variedad en la cena");
        comprobar(sucesivos.getResumen().equals("sin lácteos; más variedad en la cena") && sucesivos.getExcluidos().contains("LECHE")
                && sucesivos.getEstilos().size() == 1 && sucesivos.getTotal() == 2, "Los ajustes sucesivos se acumulan");

        // ---- validación del plan con platillos (estructura)
        PlanAlimenticio sin = GeneradorPlanes.generar(tratamiento(1800, 20, 30, 50), EnumSet.allOf(Alimento.class));
        Platillos.validarEstructura(sin);
        comprobar(!sin.isConPlatillos(), "Un plan sin platillos sigue siendo válido");
        sin.asignarPlatillos(PlatillosIa.interpretarPlatillos(respuesta(sin, null), sin, sinRestricciones), "sin lácteos");
        Platillos.validarEstructura(sin);
        comprobar(sin.isConPlatillos() && "sin lácteos".equals(sin.getAjustesSolicitados()) && sin.platillosDe(TiempoComida.CENA).size() == 1,
                "Un plan con platillos completos es válido y guarda los ajustes");
        GeneradorPlanes.validar(sin, EnumSet.allOf(Alimento.class));
        List<PlatilloPlan> incompletos = new ArrayList<>(sin.getPlatillos());
        incompletos.remove(0);
        PlanAlimenticio roto = GeneradorPlanes.generar(tratamiento(1800, 20, 30, 50), EnumSet.allOf(Alimento.class));
        roto.asignarPlatillos(incompletos, null);
        rechaza(() -> Platillos.validarEstructura(roto), "no coinciden con sus tiempos");
        comprobar(roto.getAjustesSolicitados() == null, "Sin ajustes no se guarda texto");
        String ajusteLargo = new String(new char[900]).replace('\0', 'x');
        roto.asignarPlatillos(sin.getPlatillos(), ajusteLargo);
        comprobar(roto.getAjustesSolicitados().length() == 500, "El texto de ajustes se limita a 500 caracteres");

        // ---- servicio: validaciones previas a cualquier llamada
        PlatillosService servicio = new PlatillosService();
        ProveedorJson noDebeLlamarse = (sistema, usuario, max, seg) -> {
            throw new AssertionError("No debía consultarse a la IA");
        };
        rechaza(() -> servicio.ajustar(1L, 1L, "   ", plan, new AjustesPlan(), noDebeLlamarse), "Escribe el ajuste");
        rechaza(() -> servicio.ajustar(1L, 1L, larga, plan, new AjustesPlan(), noDebeLlamarse), "hasta 200 caracteres");
        rechaza(() -> servicio.ajustar(1L, 1L, "sin lácteos", null, new AjustesPlan(), noDebeLlamarse), "Genera primero el borrador");
        AjustesPlan llenos = new AjustesPlan();
        for (int i = 0; i < AjustesPlan.MAXIMO_AJUSTES; i++) {
            llenos.agregar("ajuste " + i, new java.util.HashSet<String>(), "");
        }
        rechaza(() -> servicio.ajustar(1L, 1L, "otro más", plan, llenos, noDebeLlamarse), "máximo de 10 ajustes");
        // sin IA configurada el servicio se niega antes de tocar la base o la red (segunda defensa tras el botón deshabilitado)
        for (String propiedad : new String[]{"endpoint", "apiKey", "modelo"}) {
            System.clearProperty("nutricion.ia." + propiedad);
        }
        rechaza(() -> servicio.proponer(1L, 1L, plan, new AjustesPlan()), "La IA no está configurada");
        rechaza(() -> servicio.ajustar(1L, 1L, "sin lácteos", plan, new AjustesPlan()), "La IA no está configurada");
        comprobar(!servicio.iaConfigurada(), "Sin propiedades la IA figura como no configurada");
        System.setProperty("nutricion.ia.endpoint", "https://ia.example.invalid/v1/chat/completions");
        System.setProperty("nutricion.ia.apiKey", "llave-qa");
        System.setProperty("nutricion.ia.modelo", "modelo-qa");
        comprobar(servicio.iaConfigurada(), "Con endpoint, llave y modelo la IA figura como configurada");
        for (String propiedad : new String[]{"endpoint", "apiKey", "modelo"}) {
            System.clearProperty("nutricion.ia." + propiedad);
        }
        ProveedorJson rechazaCalorias = (sistema, usuario, max, seg) ->
                "{\"rechazar\":true,\"motivo\":\"Pide cambiar las calorías.\"}";
        try {
            servicio.ajustar(1L, 1L, "baja las calorías a 1200", plan, new AjustesPlan(), rechazaCalorias);
            throw new AssertionError("Se esperaba el rechazo del ajuste de calorías");
        } catch (ReglaNegocioException esperado) {
            comprobar(esperado.getMessage().contains("Cálculo dietético") && esperado.getMessage().contains("calorías"),
                    "Un ajuste que cambia la meta se rechaza y remite a Cálculo dietético");
        }

        System.out.println("RESULTADO " + total + " comprobaciones de platillos con IA correctas");
    }

    /**
     * Respuesta de la IA para el plan. {@code defecto} cambia un detalle para probar una respuesta mala:
     * sinCena, duplicado, tiempoInventado, ingredienteDeMas, ingredienteDeMenos, codigoInventado, nombreLargo,
     * sinDescripcion, ingredienteNoTexto, sinIngredientes, texto:..., descripcion:...
     */
    private static String respuesta(PlanAlimenticio plan, String defecto) {
        JsonArrayBuilder lista = Json.createArrayBuilder();
        for (TiempoComida tiempo : TiempoComida.values()) {
            if ("sinCena".equals(defecto) && tiempo == TiempoComida.CENA) {
                continue;
            }
            List<String> codigos = new ArrayList<>(new java.util.TreeSet<>(Platillos.codigosDe(plan, tiempo)));
            String nombre = "Plato del " + tiempo.name().toLowerCase().replace('_', ' ');
            String descripcion = "Se prepara al gusto y se sirve caliente.";
            String claveTiempo = tiempo.name();
            JsonObjectBuilder o = Json.createObjectBuilder();
            if (tiempo == TiempoComida.DESAYUNO) {
                if ("tiempoInventado".equals(defecto)) {
                    claveTiempo = "MERIENDA";
                } else if ("ingredienteDeMas".equals(defecto)) {
                    codigos.add(masAjeno(plan, tiempo));
                } else if ("ingredienteDeMenos".equals(defecto) && codigos.size() > 1) {
                    codigos.remove(0);
                } else if ("ingredienteDeMenos".equals(defecto)) {
                    codigos.clear();
                } else if ("codigoInventado".equals(defecto)) {
                    codigos.set(0, "QUESO");
                } else if ("nombreLargo".equals(defecto)) {
                    nombre = new String(new char[100]).replace('\0', 'n');
                } else if ("sinDescripcion".equals(defecto)) {
                    descripcion = "";
                } else if (defecto != null && defecto.startsWith("texto:")) {
                    descripcion = defecto.substring(6);
                } else if (defecto != null && defecto.startsWith("descripcion:")) {
                    descripcion = defecto.substring(12);
                }
            }
            o.add("tiempo", claveTiempo).add("nombre", nombre).add("descripcion", descripcion);
            if ("ingredienteNoTexto".equals(defecto) && tiempo == TiempoComida.DESAYUNO) {
                o.add("ingredientes", Json.createArrayBuilder().add(7));
            } else if (!("sinIngredientes".equals(defecto) && tiempo == TiempoComida.DESAYUNO)) {
                JsonArrayBuilder ing = Json.createArrayBuilder();
                for (String c : codigos) {
                    ing.add(c);
                }
                o.add("ingredientes", ing);
            }
            javax.json.JsonObject objeto = o.build();
            lista.add(objeto);
            if ("duplicado".equals(defecto) && tiempo == TiempoComida.DESAYUNO) {
                lista.add(objeto);
            }
        }
        return Json.createObjectBuilder().add("platillos", lista).build().toString();
    }

    private static String masAjeno(PlanAlimenticio plan, TiempoComida tiempo) {
        Set<String> propios = Platillos.codigosDe(plan, tiempo);
        for (Alimento a : Alimento.values()) {
            if (!propios.contains(a.name())) {
                return a.name();
            }
        }
        throw new IllegalStateException();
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
