package com.nutricion.web.beans;

import com.nutricion.entidades.Alergia;
import com.nutricion.entidades.Cita;
import com.nutricion.entidades.ArchivoAdjunto;
import com.nutricion.entidades.CategoriaArchivo;
import com.nutricion.entidades.Consulta;
import com.nutricion.entidades.EstadoCita;
import com.nutricion.entidades.FactorActividad;
import com.nutricion.entidades.FormulaEnergetica;
import com.nutricion.entidades.ObjetivoTratamiento;
import com.nutricion.entidades.Paciente;
import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.entidades.PlanTratamiento;
import com.nutricion.entidades.Sexo;
import com.nutricion.entidades.TiempoComida;
import com.nutricion.servicios.AlergiaFacade;
import com.nutricion.servicios.ArchivoFacade;
import com.nutricion.servicios.ConsultaFacade;
import com.nutricion.servicios.PacienteFacade;
import com.nutricion.servicios.AjustesPlan;
import com.nutricion.servicios.DietaIaService;
import com.nutricion.servicios.PlanAlimenticioFacade;
import com.nutricion.servicios.PlatillosService;
import com.nutricion.servicios.PlanTratamientoFacade;
import com.nutricion.servicios.RevisionCatalogoSmae;
import com.nutricion.util.CalculosNutricion;
import com.nutricion.util.ReglaNegocioException;
import com.nutricion.web.util.Mensajes;
import java.io.InputStream;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import javax.ejb.EJB;
import javax.faces.component.UIComponent;
import javax.faces.context.FacesContext;
import javax.faces.event.ComponentSystemEvent;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.Part;
import org.primefaces.component.tabview.Tab;
import org.primefaces.component.tabview.TabView;
import org.primefaces.model.chart.AxisType;
import org.primefaces.model.chart.CategoryAxis;
import org.primefaces.model.chart.LineChartModel;
import org.primefaces.model.chart.LineChartSeries;

/**
 * Bean del expediente clínico de un paciente (vistas/pacientes/expediente.xhtml). Es el más grande del
 * sistema porque concentra todas las pestañas del expediente:
 * <ul>
 * <li>Historial y nueva consulta (mediciones antropométricas, IMC, cerrar consulta).</li>
 * <li>Evolución: gráficas de peso, IMC, grasa y músculo, y comparativo con la consulta anterior.</li>
 * <li>Antecedentes y alergias.</li>
 * <li>Cálculo dietético (plan de tratamiento: GEB, GET, meta calórica y macronutrientes).</li>
 * <li>Plan alimenticio en 4 pasos (equivalentes SMAE, reparto por tiempos y dieta con IA), aprobación y entrega al portal.</li>
 * <li>Archivos adjuntos y comparación de fotos de progreso.</li>
 * </ul>
 * Es ViewScoped: mientras el nutriólogo permanece en la página se conserva el estado (pestaña activa,
 * borradores, filtros) entre peticiones AJAX. Solo ADMIN y NUTRIOLOGO pueden ver expedientes; recepción no.
 * Toda consulta al EJB pasa el consultorio activo para impedir ver pacientes de otro consultorio.
 */
@Named
@ViewScoped
public class ExpedienteBean implements Serializable {

    private static final long serialVersionUID = 1L;
    // Índice de la pestaña "Archivos" dentro del p:tabView (se usa para volver a ella tras subir un archivo).
    private static final int PESTANA_ARCHIVOS = 6;

    // EJB (lógica de negocio y acceso a datos) que usa el expediente; el bean web solo coordina la pantalla.
    @EJB
    private PacienteFacade pacienteFacade;

    @EJB
    private ConsultaFacade consultaFacade;

    @EJB
    private com.nutricion.servicios.CitaFacade citaFacade;

    @EJB
    private AlergiaFacade alergiaFacade;

    @EJB
    private PlanTratamientoFacade planTratamientoFacade;

    @EJB
    private PlanAlimenticioFacade planAlimenticioFacade;

    @EJB
    private PlatillosService platillosService;

    @EJB
    private DietaIaService dietaIaService;

    @EJB
    private ArchivoFacade archivoFacade;

    @Inject
    private LoginBean loginBean;

    // Datos principales: id recibido por URL, paciente cargado, historial de consultas (la más reciente primero).
    private Long pacienteId;
    private Paciente paciente;
    private List<Consulta> historial = new ArrayList<>();
    /** Próxima cita pendiente o confirmada del paciente, para la cabecera del expediente. */
    private Cita proximaCita;
    // Catálogo de alergias para los checkboxes e ids marcados para este paciente.
    private List<Alergia> catalogoAlergias = new ArrayList<>();
    private List<Long> alergiasSeleccionadas = new ArrayList<>();
    // Consulta que se captura o se consulta en la pestaña de consulta, y pestaña visible del p:tabView.
    private Consulta consultaActual = new Consulta();
    private List<Cita> citasParaConsulta = Collections.emptyList();
    private Long citaConsultaId;
    private int tabActivo = 0;

    // Evolución (HU-09, HU-11)
    private Date evolucionDesde;
    private Date evolucionHasta;
    private LineChartModel graficaPeso;
    private LineChartModel graficaImc;
    private LineChartModel graficaGrasa;
    private LineChartModel graficaMusculo;
    private LineChartModel graficaTalla;
    private LineChartModel graficaGrasaVisceral;
    private LineChartModel graficaAgua;
    private Consulta consultaAnterior;
    private boolean hayComparativo;

    // Cálculo dietético (HU-22, HU-23, HU-24)
    private PlanTratamiento planActual = new PlanTratamiento();
    private List<PlanTratamiento> planesGuardados = new ArrayList<>();
    private PlanAlimenticio borradorAlimenticio;
    private AjustesPlan ajustesPlan = new AjustesPlan();
    // HU-29: el nutriólogo pide que la IA prefiera platillos de la cocina oaxaqueña al generar la dieta.
    private boolean preferirRegional;
    private String instruccionAjuste;
    private PlanAlimenticio planAlimenticioAprobado;
    private RevisionCatalogoSmae revisionCatalogoSmae;
    private boolean revisionAlimenticiaConfirmada;

    // Archivos adjuntos (HU de archivos): lista, categoría al subir, filtro de la tabla, fecha de la foto
    // de progreso y las dos fotos elegidas para compararlas lado a lado.
    private List<ArchivoAdjunto> adjuntos = Collections.emptyList();
    private CategoriaArchivo categoriaAdjunto;
    private CategoriaArchivo filtroAdjuntos;
    private Date fechaFoto;
    private Long primeraFotoId;
    private Long segundaFotoId;
    private List<ArchivoAdjunto> fotosComparadas = Collections.emptyList();

    /**
     * Punto de entrada de la vista: se invoca con f:event preRenderView antes de dibujar la página.
     * Lee ?id= de la URL, carga el expediente y prepara una consulta nueva. Solo actúa en la primera carga
     * (no en postbacks AJAX), porque el bean ViewScoped ya conserva los datos entre peticiones.
     */
    public void inicializar() {
        FacesContext contexto = FacesContext.getCurrentInstance();
        // En un postback (envío de formulario o AJAX) no se recarga nada para no perder lo que se está editando.
        if (contexto.isPostback()) {
            return;
        }
        String id = contexto.getExternalContext().getRequestParameterMap().get("id");
        if (id == null) {
            return;
        }
        try {
            // Un id no numérico en la URL simplemente deja el expediente vacío.
            pacienteId = Long.valueOf(id);
        } catch (NumberFormatException e) {
            return;
        }
        catalogoAlergias = alergiaFacade.todas();
        recargarExpediente();
        // Solo si no hay ya una consulta en curso se prepara una nueva.
        if (paciente != null && consultaActual.getPaciente() == null) {
            prepararNuevaConsulta();
            abrirCita(contexto.getExternalContext().getRequestParameterMap().get("cita"));
        }
        if (paciente != null) {
            // Los adjuntos se filtran en el EJB por consultorio y rol.
            adjuntos = archivoFacade.porExpediente(pacienteId, loginBean.getConsultorioActivo().getId(),
                    loginBean.getUsuario().getRol());
            // ?archivos=1 abre directamente la pestaña de archivos (se usa al regresar de una subida).
            if ("1".equals(contexto.getExternalContext().getRequestParameterMap().get("archivos"))) {
                tabActivo = PESTANA_ARCHIVOS;
            }
        }
    }

    /**
     * Recarga todo lo del expediente: paciente, historial, alergias, planes, comparativo, gráficas y cálculo dietético.
     * Se llama al abrir y después de guardar una consulta.
     */
    private void recargarExpediente() {
        revisionCatalogoSmae = null;
        // Control de rol también en el servidor: aunque alguien llegue a la URL, sin permiso no se carga el paciente.
        if (!loginBean.isPuedeVerExpedientes()) {
            paciente = null;
            return;
        }
        cargarDatosPaciente();
        historial = paciente == null ? new ArrayList<>() : consultaFacade.historial(paciente);
        alergiasSeleccionadas.clear();
        if (paciente != null) {
            if (paciente.getAlergiasCatalogo() != null) {
                for (Alergia a : paciente.getAlergiasCatalogo()) {
                    alergiasSeleccionadas.add(a.getId());
                }
            }
            planesGuardados = planTratamientoFacade.porPaciente(paciente);
            // Último plan alimenticio aprobado (para entregarlo al portal o mostrarlo).
            planAlimenticioAprobado = planAlimenticioFacade.ultimoAprobado(pacienteId, usuarioClinicoId());
            prepararComparativo();
            actualizarGraficas();
            prepararCalculoDietetico();
        }
    }

    /**
     * Carga el paciente validando que pertenezca al consultorio activo (si no, queda null) y su próxima cita.
     * Si el paciente aún no tiene código de acceso al portal, se le genera uno.
     */
    private void cargarDatosPaciente() {
        paciente = pacienteFacade.expediente(pacienteId, loginBean.getConsultorioActivo());
        if (paciente != null && (paciente.getCodigoAcceso() == null || paciente.getCodigoAcceso().trim().isEmpty())) {
            paciente.setCodigoAcceso(pacienteFacade.asegurarCodigoAcceso(paciente.getId()));
        }
        proximaCita = paciente == null ? null : citaFacade.siguienteDePaciente(paciente);
    }

    /**
     * Botón para refrescar los datos del paciente. Si ya no existe (por ejemplo, otra persona lo eliminó)
     * regresa a la lista de pacientes; si existe, recalcula el plan con los datos actuales.
     */
    public String actualizarDatos() {
        cargarDatosPaciente();
        if (paciente == null) {
            return "/vistas/pacientes/lista?faces-redirect=true";
        }
        recalcularPlan();
        planesGuardados = planTratamientoFacade.porPaciente(paciente);
        planAlimenticioAprobado = planAlimenticioFacade.ultimoAprobado(pacienteId, usuarioClinicoId());
        return null;
    }

    /**
     * Crea una consulta vacía con la fecha de hoy. Copia la talla de la última consulta porque en adultos casi
     * no cambia y así el nutriólogo no la vuelve a escribir.
     */
    private void prepararNuevaConsulta() {
        consultaActual = new Consulta();
        consultaActual.setPaciente(paciente);
        consultaActual.setFecha(new Date());
        Consulta ultima = getUltimaConsulta();
        if (ultima != null && ultima.getTalla() != null) {
            consultaActual.setTalla(ultima.getTalla());
        }
        prepararCitasParaConsulta();
    }

    /**
     * Abre la cita que llega en la URL (?cita=): si ya tiene consulta la muestra; si está pendiente o confirmada,
     * prepara su consulta en la pestaña de captura. Valida que la cita sea de este paciente y consultorio.
     */
    private void abrirCita(String parametro) {
        if (parametro == null) {
            return;
        }
        try {
            Cita cita = citaFacade.delConsultorio(Long.valueOf(parametro), loginBean.getConsultorioActivo());
            if (cita == null || !pacienteId.equals(cita.getPaciente().getId())) {
                Mensajes.error("La cita no pertenece a este expediente.");
                return;
            }
            if (cita.getConsulta() != null) {
                verConsulta(cita.getConsulta());
            } else if (cita.getEstado() == EstadoCita.PENDIENTE || cita.getEstado() == EstadoCita.CONFIRMADA) {
                consultaActual.setCita(cita);
                prepararCitasParaConsulta();
                tabActivo = 1;
            } else {
                Mensajes.error("La cita ya no está disponible para atenderse.");
            }
        } catch (NumberFormatException e) {
            Mensajes.error("El identificador de la cita no es válido.");
        }
    }

    /** Carga las citas del día de la consulta que aún no tienen consulta asociada y sugiere una si es la única. */
    private void prepararCitasParaConsulta() {
        citaConsultaId = null;
        citasParaConsulta = Collections.emptyList();
        if (paciente == null || consultaActual.getCita() != null || consultaActual.isCerrada()) {
            return;
        }
        citasParaConsulta = consultaFacade.citasParaConsulta(paciente, consultaActual.getFecha());
        // Una cita que ya empezó puede sugerirse si es la única de ese día. El formulario permite cambiarla.
        if (citasParaConsulta.size() == 1 && !citasParaConsulta.get(0).getFechaHora().after(new Date())) {
            citaConsultaId = citasParaConsulta.get(0).getId();
        }
    }

    /**
     * Hay comparativo si existen al menos dos consultas; la anterior es la segunda del historial (orden descendente).
     */
    private void prepararComparativo() {
        hayComparativo = historial.size() >= 2;
        consultaAnterior = hayComparativo ? historial.get(1) : null;
    }

    /**
     * Construye las gráficas de evolución (PrimeFaces LineChartModel / jqPlot) con las consultas
     * dentro del rango de fechas elegido (si no hay rango, todas).
     */
    public void actualizarGraficas() {
        if (paciente == null) {
            return;
        }
        List<Consulta> serie = consultaFacade.evolucion(paciente, evolucionDesde, evolucionHasta);
        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yy", new Locale("es", "MX"));

        LineChartSeries sPeso = new LineChartSeries("Peso (kg)");
        LineChartSeries sImc = new LineChartSeries("IMC");
        LineChartSeries sGrasa = new LineChartSeries("% Grasa");
        LineChartSeries sMusc = new LineChartSeries("Masa Muscular (kg)");
        LineChartSeries sTalla = new LineChartSeries("Talla (m)");
        LineChartSeries sGrasaVisceral = new LineChartSeries("Grasa visceral");
        LineChartSeries sAgua = new LineChartSeries("Agua corporal (%)");

        // Si hay dos consultas el mismo día, la etiqueta se numera para que no se encimen en el eje X.
        Map<String, Integer> consultasPorFecha = new HashMap<>();
        for (Consulta c : serie) {
            String etiqueta = fmt.format(c.getFecha());
            int numero = consultasPorFecha.merge(etiqueta, 1, Integer::sum);
            if (numero > 1) {
                etiqueta += " (" + numero + ")";
            }
            // Solo se agregan puntos con valor; una medición vacía no rompe la línea.
            if (c.getPeso() != null) sPeso.set(etiqueta, c.getPeso());
            if (c.getImc() != null) sImc.set(etiqueta, c.getImc());
            if (c.getGrasaCorporal() != null) sGrasa.set(etiqueta, c.getGrasaCorporal());
            if (c.getMasaMuscular() != null) sMusc.set(etiqueta, c.getMasaMuscular());
            if (c.getTalla() != null) sTalla.set(etiqueta, c.getTalla());
            if (c.getGrasaVisceral() != null) sGrasaVisceral.set(etiqueta, c.getGrasaVisceral());
            if (c.getPorcentajeAgua() != null) sAgua.set(etiqueta, c.getPorcentajeAgua());
        }
        graficaPeso = crearModeloLinea("Evolución de Peso (kg)", "kg", "#2f855a", sPeso);
        graficaImc = crearModeloLinea("Evolución de IMC", "kg/m²", "#2b6cb0", sImc);
        graficaGrasa = crearModeloLinea("% Grasa Corporal", "%", "#d97706", sGrasa);
        graficaMusculo = crearModeloLinea("Masa Muscular (kg)", "kg", "#6b46c1", sMusc);
        graficaTalla = crearModeloLinea("Talla (m)", "m", "#0f766e", sTalla);
        graficaGrasaVisceral = crearModeloLinea("Grasa visceral", "Nivel", "#9f1239", sGrasaVisceral);
        graficaAgua = crearModeloLinea("Agua corporal (%)", "%", "#0369a1", sAgua);
    }

    /**
     * Configuración común de las gráficas: título, animación, etiquetas de los puntos, color, eje X por fecha
     * (inclinado para que quepan las etiquetas) y la función JavaScript graficaNutriVida que afina el estilo.
     */
    private LineChartModel crearModeloLinea(String titulo, String unidadY, String colorHex, LineChartSeries serie) {
        if (serie.getData().isEmpty()) {
            return null;
        }
        LineChartModel m = new LineChartModel();
        m.setTitle(titulo);
        m.setAnimate(true);
        m.setShowPointLabels(true);
        m.setSeriesColors(colorHex.replace("#", ""));
        m.setExtender("graficaNutriVida");
        CategoryAxis xAxis = new CategoryAxis("Fecha");
        xAxis.setTickAngle(-25);
        m.getAxes().put(AxisType.X, xAxis);
        m.getAxis(AxisType.Y).setLabel(unidadY);
        m.addSeries(serie);
        return m;
    }

    /**
     * Quita el rango de fechas y redibuja con todo el historial.
     */
    public void limpiarFiltroGraficas() {
        evolucionDesde = null;
        evolucionHasta = null;
        actualizarGraficas();
    }

    /**
     * Valores iniciales del cálculo dietético: fórmula Mifflin-St Jeor, actividad moderada, objetivo mantenimiento,
     * y peso, talla y grasa tomados de la última consulta.
     */
    private void prepararCalculoDietetico() {
        planActual = new PlanTratamiento();
        planActual.setPaciente(paciente);
        planActual.setFormula(FormulaEnergetica.MIFFLIN_ST_JEOR);
        planActual.setFactorActividad(FactorActividad.MODERADO);
        planActual.setObjetivo(ObjetivoTratamiento.MANTENIMIENTO);
        Consulta ultima = getUltimaConsulta();
        if (ultima != null) {
            planActual.setPesoUsado(ultima.getPeso());
            planActual.setTallaUsada(ultima.getTalla());
            planActual.setGrasaUsada(ultima.getGrasaCorporal());
        }
        recalcularPlan();
    }

    /**
     * Al cambiar el objetivo (pérdida, mantenimiento, ganancia) se aplican sus valores sugeridos de ajuste
     * calórico y reparto de macronutrientes, y se recalcula.
     */
    public void alCambiarObjetivo() {
        if (planActual.getObjetivo() != null) {
            planActual.setAjusteKcal(planActual.getObjetivo().getAjusteSugerido());
            planActual.setPctProteinas(planActual.getObjetivo().getPctProteinasSugerido());
            planActual.setPctLipidos(planActual.getObjetivo().getPctLipidosSugerido());
            planActual.setPctCarbohidratos(planActual.getObjetivo().getPctCarbohidratosSugerido());
        }
        recalcularPlan();
    }

    /**
     * Recalcula el plan en pantalla (se llama por AJAX al cambiar cualquier dato):
     * GEB = gasto energético basal según la fórmula elegida; GET = GEB x factor de actividad;
     * meta = GET + ajuste del objetivo, nunca menor a 500 kcal; después se reparten los macronutrientes.
     * Los cálculos están en CalculosNutricion (módulo EJB), así se pueden probar de forma aislada.
     */
    public void recalcularPlan() {
        if (paciente == null || planActual == null) {
            return;
        }
        boolean masculino = paciente.getSexo() == Sexo.MASCULINO;
        // Algunas fórmulas (Katch-McArdle y Cunningham) usan el porcentaje de grasa; las demás lo ignoran.
        Double geb = CalculosNutricion.gastoEnergeticoBasal(
                planActual.getFormula(),
                planActual.getPesoUsado(),
                planActual.getTallaUsada(),
                paciente.getEdad(),
                masculino,
                planActual.getGrasaUsada());
        planActual.setGeb(geb);
        if (geb != null && planActual.getFactorActividad() != null) {
            double get = CalculosNutricion.redondear(geb * planActual.getFactorActividad().getFactor(), 0);
            planActual.setGastoTotal(get);
            int ajuste = planActual.getAjusteKcal() == null ? 0 : planActual.getAjusteKcal();
            // Mínimo de 500 kcal como límite de seguridad para no proponer una dieta peligrosa.
            planActual.setMetaKcal(Math.max(500.0, get + ajuste));
        } else {
            planActual.setGastoTotal(null);
            planActual.setMetaKcal(null);
        }
        // Convierte los porcentajes de proteínas, lípidos y carbohidratos en gramos y kcal.
        planActual.recalcularMacros();
    }

    /**
     * Guarda el cálculo dietético actual en el historial de planes del paciente (recalcula antes para guardar valores coherentes).
     */
    public void guardarPlanTratamiento() {
        try {
            recalcularPlan();
            planActual.setPaciente(paciente);
            planActual = planTratamientoFacade.guardar(planActual);
            planesGuardados = planTratamientoFacade.porPaciente(paciente);
            Mensajes.info("Plan de tratamiento guardado en el expediente.");
            // Aviso AMDR (propuesta del nutriólogo): no bloquea el guardado, solo pide revisar el reparto.
            for (String aviso : CalculosNutricion.advertenciasMacros(planActual.getPctProteinas(),
                    planActual.getPctLipidos(), planActual.getPctCarbohidratos())) {
                Mensajes.advertencia(aviso + " Revisa el reparto antes de usarlo.");
            }
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Paso 1 del plan alimenticio: genera un borrador con equivalentes SMAE (Sistema Mexicano de Alimentos
     * Equivalentes) a partir del último plan de tratamiento. El cálculo es determinista, en Java.
     */
    public void generarPlanAlimenticio() {
        descartarBorradorAlimenticio();
        try {
            borradorAlimenticio = planAlimenticioFacade.generar(pacienteId, usuarioClinicoId());
            pasoDieta = "grupos"; // al terminar el cálculo se avanza al siguiente paso, como en paulnutriologo
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Revisa el catálogo SMAE frente a las alergias del paciente y muestra qué alimentos quedan excluidos.
     */
    public void revisarCatalogoSmae() {
        revisionCatalogoSmae = null;
        try {
            revisionCatalogoSmae = planAlimenticioFacade.revisarCatalogo(pacienteId, usuarioClinicoId());
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Descarta el borrador en curso, sus ajustes y la confirmación de revisión (punto de partida limpio).
     */
    public void descartarBorradorAlimenticio() {
        borradorAlimenticio = null;
        alergiasCambiaronTrasBorrador = false;
        revisionAlimenticiaConfirmada = false;
        ajustesPlan = new AjustesPlan();
        instruccionAjuste = null;
    }

    // La IA solo propone; la aprobación final siempre la hace el nutriólogo (requiere revisión confirmada).
    /** La IA elige los alimentos y las medidas de la dieta; Java calcula los equivalentes y valida el resultado. */
    public void generarDietaIa() {
        // Empieza de cero: se descarta cualquier borrador y ajuste previo para no mezclar dietas.
        descartarBorradorAlimenticio();
        // La preferencia regional (HU-29) se fija después de descartar, porque descartar reinicia los ajustes.
        ajustesPlan.fijarPreferenciaRegional(preferirRegional);
        try {
            borradorAlimenticio = dietaIaService.generar(pacienteId, usuarioClinicoId(), ajustesPlan);
            avisarSegunCuadre(false);
            pasoDieta = "dieta";
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /** Mensaje verde si la dieta cuadra; rojo si no (y entonces el botón Aprobar queda deshabilitado en la vista). */
    private void avisarSegunCuadre(boolean esAjuste) {
        if (borradorAlimenticio.isCuadra()) {
            Mensajes.info(esAjuste ? "Cambio aplicado. Revisa los alimentos antes de aprobar."
                    : "Dieta generada con IA. Revisa los alimentos y las porciones antes de aprobar.");
        } else {
            Mensajes.error("La IA no logró cuadrar los equivalentes. Revisa el aviso del borrador: no se podrá aprobar hasta que cuadren.");
        }
    }

    // Si falla la IA o no está configurada, el EJB lanza una regla de negocio y se muestra el mensaje.
    /** La IA propone un platillo por tiempo de comida con las porciones que Java ya calculó. */
    public void proponerPlatillosIa() {
        try {
            borradorAlimenticio = platillosService.proponer(pacienteId, usuarioClinicoId(), borradorAlimenticio, ajustesPlan);
            revisionAlimenticiaConfirmada = false;
            Mensajes.info("Platillos propuestos. Revisa cada uno antes de aprobar el plan.");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /** Ajuste en lenguaje natural sobre el mismo borrador; la meta calórica se conserva. */
    public void aplicarAjusteIa() {
        try {
            // Dos caminos según el tipo de borrador: si la dieta la eligió la IA se regenera completa con el
            // ajuste; si es el borrador SMAE básico (con o sin platillos) solo se ajustan los platillos.
            if (borradorAlimenticio != null && borradorAlimenticio.isGeneradaConIa()) {
                borradorAlimenticio = dietaIaService.ajustar(pacienteId, usuarioClinicoId(), instruccionAjuste,
                        borradorAlimenticio, ajustesPlan);
                // Rehacer la dieta con IA vuelve a leer las alergias vigentes, así que el aviso ya no aplica.
                alergiasCambiaronTrasBorrador = false;
                instruccionAjuste = null;
                revisionAlimenticiaConfirmada = false;
                avisarSegunCuadre(true);
                return;
            }
            borradorAlimenticio = platillosService.ajustar(pacienteId, usuarioClinicoId(), instruccionAjuste,
                    borradorAlimenticio, ajustesPlan);
            instruccionAjuste = null;
            revisionAlimenticiaConfirmada = false;
            Mensajes.info("Ajuste aplicado. Revisa el borrador antes de aprobar.");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Botones de ajuste rápido (por ejemplo «Sin lácteos»): llenan la instrucción y la aplican igual que si
     * el nutriólogo la hubiera escrito. Solo se aceptan los textos de la lista, nunca uno que llegue de fuera.
     */
    public void aplicarAjusteRapido(String texto) {
        if (texto == null || !getAjustesRapidos().contains(texto)) {
            return;
        }
        instruccionAjuste = texto;
        aplicarAjusteIa();
    }

    /** Sugerencias de ajuste que se muestran como botones en el paso Dieta. */
    public List<String> getAjustesRapidos() {
        // Solo cambios que la IA puede cumplir: cambian QUÉ alimentos se usan, no cuántas porciones (eso lo fija Java).
        return java.util.Arrays.asList("Sin lácteos", "Más variedad en la cena", "Desayunos rápidos de preparar",
                "Cambiar la tortilla por otros cereales", "Opciones económicas", "Sin pescado ni mariscos");
    }

    /**
     * Una barra de la tarjeta «¿Cumple la meta?»: cuánto aporta el borrador frente a la meta de un nutriente
     * y si queda dentro del margen que acepta Java (la misma tolerancia con la que se decide si cuadra).
     */
    public static final class FilaCumplimiento implements Serializable {
        private static final long serialVersionUID = 1L;
        private final String nombre;
        private final String unidad;
        private final double meta;
        private final double aporte;
        private final double margen;

        FilaCumplimiento(String nombre, String unidad, double meta, double aporte, double margen) {
            this.nombre = nombre;
            this.unidad = unidad;
            this.meta = meta;
            this.aporte = aporte;
            this.margen = margen;
        }

        public String getNombre() { return nombre; }
        public String getUnidad() { return unidad; }
        public long getMeta() { return Math.round(meta); }
        public long getAporte() { return Math.round(aporte); }
        /** Porcentaje de la meta que cubre el borrador (para el ancho de la barra, tope visual de 100 %). */
        public long getPorcentaje() { return meta <= 0 ? 0 : Math.round(aporte * 100 / meta); }
        public long getAnchoBarra() { return Math.min(100, getPorcentaje()); }
        /** true si la diferencia con la meta está dentro del margen permitido. */
        public boolean isDentro() { return Math.abs(aporte - meta) <= margen + 1e-6; }
        /** Diferencia con signo, redondeada, para el texto «+51 kcal» o «-3 g». */
        public String getDiferencia() {
            long d = Math.round(aporte - meta);
            return (d > 0 ? "+" : "") + d + " " + unidad;
        }
    }

    /** Las cuatro barras de cumplimiento del borrador actual (vacío si no hay borrador). */
    public List<FilaCumplimiento> getCumplimiento() {
        List<FilaCumplimiento> filas = new ArrayList<>();
        PlanAlimenticio b = borradorAlimenticio;
        if (b != null) {
            filas.add(new FilaCumplimiento("Energía", "kcal", b.getMetaKcal(), b.getKcal(), b.getMargenKcal()));
            filas.add(new FilaCumplimiento("Proteína", "g", b.getMetaProteinas(), b.getProteinas(), b.getMargenProteinas()));
            filas.add(new FilaCumplimiento("Grasa", "g", b.getMetaLipidos(), b.getLipidos(), b.getMargenLipidos()));
            filas.add(new FilaCumplimiento("Carbohidratos", "g", b.getMetaCarbohidratos(), b.getCarbohidratos(),
                    b.getMargenCarbohidratos()));
        }
        return filas;
    }

    /**
     * Lo que la IA debe respetar de este paciente, en frases cortas para mostrarlo antes de generar:
     * alergias e intolerancias (Java las bloquea) y preferencias o disgustos (indicaciones para la IA).
     */
    public List<String> getRestriccionesParaIa() {
        List<String> r = new ArrayList<>();
        if (paciente == null) {
            return r;
        }
        List<String> alergias = new ArrayList<>();
        if (paciente.getAlergiasCatalogo() != null) {
            for (com.nutricion.entidades.Alergia a : paciente.getAlergiasCatalogo()) {
                alergias.add(a.getNombre());
            }
        }
        agregarSiHay(alergias, paciente.getAlergias());
        agregarSiHay(alergias, paciente.getAlergiasOtras());
        if (!alergias.isEmpty()) {
            r.add("Alergias (Java las bloquea): " + String.join(", ", alergias));
        }
        List<String> intolerancias = new ArrayList<>();
        agregarSiHay(intolerancias, paciente.getIntolerancias());
        if (!intolerancias.isEmpty()) {
            r.add("Intolerancias: " + String.join(", ", intolerancias));
        }
        if (paciente.getPreferencias() != null && !paciente.getPreferencias().trim().isEmpty()) {
            r.add("Preferencias: " + paciente.getPreferencias().trim());
        }
        if (paciente.getDisgustos() != null && !paciente.getDisgustos().trim().isEmpty()) {
            r.add("No le gusta: " + paciente.getDisgustos().trim());
        }
        return r;
    }

    private static void agregarSiHay(List<String> lista, String texto) {
        if (texto != null && !texto.trim().isEmpty() && !lista.contains(texto.trim())) {
            lista.add(texto.trim());
        }
    }

    /** La vista lo usa para habilitar o no los botones de IA. */
    public boolean isIaConfigurada() {
        return platillosService.iaConfigurada();
    }

    // ------------------------------------------------------------------ asistente de 4 pasos
    // La pestaña "Plan alimenticio" sigue el mismo recorrido que la pantalla Dietas de paulnutriologo:
    //   1 Cuadro (datos y meta calórica) -> 2 Grupos (equivalentes SMAE) -> 3 Tiempos (reparto del día)
    //   -> 4 Dieta (los platillos, con IA). El cálculo sigue siendo de Java; esto solo organiza la pantalla.
    // pasoDieta (más abajo) guarda cuál de los 4 pasos se muestra; las vistas lo leen con getPasoDieta().

    /** true si se guardaron alergias después de generar el borrador actual (la vista muestra un aviso). */
    private boolean alergiasCambiaronTrasBorrador;

    public boolean isAlergiasCambiaronTrasBorrador() { return alergiasCambiaronTrasBorrador; }

    /** Paso visible: cuadro, grupos, tiempos o dieta. */
    private String pasoDieta = "cuadro";

    /** Una fila de la tabla del paso 2: un grupo SMAE y el total de equivalentes del día. */
    // Clase interna de solo lectura (campos final) para la tabla del paso 2; Serializable porque vive en un bean ViewScoped.
    public static final class FilaGrupo implements Serializable {
        private static final long serialVersionUID = 1L;
        private final String grupo;
        private final double equivalentes;

        /** Solo la crea getFilasGrupos. */
        FilaGrupo(String grupo, double equivalentes) {
            this.grupo = grupo;
            this.equivalentes = equivalentes;
        }

        public String getGrupo() { return grupo; }
        public double getEquivalentes() { return equivalentes; }
    }

    /** Una tarjeta del paso 3: un tiempo de comida y sus grupos con equivalentes (p. ej. "Cereales 2"). */
    public static final class FilaTiempo implements Serializable {
        private static final long serialVersionUID = 1L;
        private final String etiqueta;
        private final List<String> grupos;

        /** Solo la crea getFilasTiempos. */
        FilaTiempo(String etiqueta, List<String> grupos) {
            this.etiqueta = etiqueta;
            this.grupos = grupos;
        }

        public String getEtiqueta() { return etiqueta; }
        public List<String> getGrupos() { return grupos; }
    }

    // Paso que la vista debe mostrar.
    public String getPasoDieta() { return pasoDieta; }

    /** Cambia de paso. Grupos y Tiempos necesitan el borrador SMAE; Cuadro y Dieta siempre se pueden abrir. */
    public void irAPaso(String paso) {
        // Lista blanca: el nombre del paso llega desde la vista y se ignora cualquier valor desconocido.
        if (!"cuadro".equals(paso) && !"grupos".equals(paso) && !"tiempos".equals(paso) && !"dieta".equals(paso)) {
            return;
        }
        if (("grupos".equals(paso) || "tiempos".equals(paso)) && borradorAlimenticio == null) {
            Mensajes.error("Primero genera el borrador SMAE en el paso Cuadro.");
            return;
        }
        pasoDieta = paso;
    }

    /** El plan de tratamiento (cálculo dietético) más reciente del paciente, o null si no hay. */
    // La lista de planes viene ordenada del más reciente al más antiguo.
    public PlanTratamiento getPlanGuardadoReciente() {
        return planesGuardados.isEmpty() ? null : planesGuardados.get(0);
    }

    /** ¿El paso tiene ya su trabajo hecho? Se mira lo producido, no si se visitó (palomita en el indicador). */
    public boolean pasoHecho(String paso) {
        switch (paso) {
            case "cuadro":
                return !planesGuardados.isEmpty();
            case "grupos":
            case "tiempos":
                return borradorAlimenticio != null;
            default:
                return borradorAlimenticio != null && (borradorAlimenticio.isGeneradaConIa() || borradorAlimenticio.isConPlatillos());
        }
    }

    /** Texto breve bajo el nombre del paso: lo que produjo, o su pista si aún no hay nada. */
    public String resumenPaso(String paso) {
        PlanTratamiento guardado = getPlanGuardadoReciente();
        switch (paso) {
            case "cuadro":
                return guardado == null ? "Datos y meta calórica" : Math.round(guardado.getMetaKcal()) + " kcal";
            case "grupos":
                return borradorAlimenticio == null ? "Equivalentes SMAE" : getFilasGrupos().size() + " grupos";
            case "tiempos":
                return borradorAlimenticio == null ? "Reparto del día" : "5 tiempos";
            default:
                if (borradorAlimenticio == null) {
                    return "Los platillos";
                }
                return borradorAlimenticio.isGeneradaConIa() ? "Dieta con IA" : "Borrador SMAE";
        }
    }

    /** Total de equivalentes por grupo en el borrador, en el orden en que aparecen. */
    // Las porciones se guardan en "medios equivalentes" (enteros) para evitar decimales; aquí se suman por
    // grupo y se dividen entre 2 para mostrar equivalentes (por ejemplo 3 medios = 1.5 equivalentes).
    // LinkedHashMap conserva el orden en que aparecen los grupos.
    public List<FilaGrupo> getFilasGrupos() {
        java.util.Map<String, Integer> medios = new java.util.LinkedHashMap<>();
        if (borradorAlimenticio != null) {
            for (com.nutricion.entidades.PorcionPlan p : borradorAlimenticio.getPorciones()) {
                Integer actual = medios.get(p.getGrupo());
                medios.put(p.getGrupo(), (actual == null ? 0 : actual) + p.getMediosEquivalentes());
            }
        }
        List<FilaGrupo> filas = new ArrayList<>();
        for (java.util.Map.Entry<String, Integer> e : medios.entrySet()) {
            filas.add(new FilaGrupo(e.getKey(), e.getValue() / 2.0));
        }
        return filas;
    }

    /** Por cada tiempo de comida, sus grupos con equivalentes ("Cereales 2"). */
    // Igual que getFilasGrupos pero separado por tiempo de comida (desayuno, colación, comida...).
    public List<FilaTiempo> getFilasTiempos() {
        List<FilaTiempo> filas = new ArrayList<>();
        for (TiempoComida tiempo : TiempoComida.values()) {
            java.util.Map<String, Integer> medios = new java.util.LinkedHashMap<>();
            if (borradorAlimenticio != null) {
                for (com.nutricion.entidades.PorcionPlan p : borradorAlimenticio.porcionesDe(tiempo)) {
                    Integer actual = medios.get(p.getGrupo());
                    medios.put(p.getGrupo(), (actual == null ? 0 : actual) + p.getMediosEquivalentes());
                }
            }
            List<String> partes = new ArrayList<>();
            for (java.util.Map.Entry<String, Integer> e : medios.entrySet()) {
                double eq = e.getValue() / 2.0;
                // Muestra "2" en lugar de "2.0" cuando el número es entero.
                partes.add(e.getKey() + " · " + (eq == Math.rint(eq) ? Long.toString((long) eq) : Double.toString(eq)));
            }
            filas.add(new FilaTiempo(tiempo.getEtiqueta(), partes));
        }
        return filas;
    }

    // Ajustes del plan (preferencias para la IA) e instrucción libre de ajuste en lenguaje natural.
    public AjustesPlan getAjustesPlan() { return ajustesPlan; }

    /** Casilla «Preferir cocina oaxaqueña» del paso de dieta (HU-29). */
    public boolean isPreferirRegional() { return preferirRegional; }

    public void setPreferirRegional(boolean preferirRegional) { this.preferirRegional = preferirRegional; }
    public String getInstruccionAjuste() { return instruccionAjuste; }
    public void setInstruccionAjuste(String instruccionAjuste) { this.instruccionAjuste = instruccionAjuste; }

    /**
     * Aprueba el borrador. El EJB exige que el nutriólogo haya marcado la casilla de revisión y que los
     * equivalentes cuadren con la meta; si algo falla se desmarca la revisión para obligar a revisarlo de nuevo.
     */
    public void aprobarPlanAlimenticio() {
        try {
            planAlimenticioAprobado = planAlimenticioFacade.aprobar(pacienteId, usuarioClinicoId(),
                    borradorAlimenticio, revisionAlimenticiaConfirmada);
            descartarBorradorAlimenticio();
            Mensajes.info("Plan alimenticio aprobado. Puedes entregarlo al portal.");
        } catch (Exception e) {
            revisionAlimenticiaConfirmada = false;
            Mensajes.error(e);
        }
    }

    /**
     * Publica el plan aprobado en el portal del paciente (lo verá al entrar con su código de acceso).
     */
    public void entregarPlanAlimenticio() {
        try {
            Long planId = planAlimenticioAprobado == null ? null : planAlimenticioAprobado.getId();
            planAlimenticioAprobado = planAlimenticioFacade.entregar(pacienteId, usuarioClinicoId(), planId);
            Mensajes.info("Plan alimenticio entregado en el portal del paciente.");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Id del usuario clínico que realiza la acción; lanza una regla de negocio si el rol no tiene permiso.
     * Lo usan todas las operaciones del plan alimenticio, así el control de rol está en un solo lugar.
     */
    private Long usuarioClinicoId() {
        if (!loginBean.isPuedeVerExpedientes()) {
            throw new ReglaNegocioException("El expediente no está disponible.");
        }
        return loginBean.getUsuario().getId();
    }

    /**
     * true si la fórmula elegida requiere % de grasa y no hay un valor válido; la vista muestra un aviso.
     */
    public boolean isFormulaFaltaGrasa() {
        return planActual != null && planActual.getFormula() != null
                && planActual.getFormula().isRequiereGrasa()
                && (planActual.getGrasaUsada() == null || planActual.getGrasaUsada() <= 0);
    }

    /**
     * Suma de porcentajes de macronutrientes; la vista advierte si no da 100 %.
     */
    public int getSumaMacros() {
        if (planActual == null) return 0;
        return (planActual.getPctProteinas() == null ? 0 : planActual.getPctProteinas())
                + (planActual.getPctLipidos() == null ? 0 : planActual.getPctLipidos())
                + (planActual.getPctCarbohidratos() == null ? 0 : planActual.getPctCarbohidratos());
    }

    /**
     * Texto de diferencia entre dos mediciones, con signo y variación porcentual, por ejemplo "-1.5 kg (-2.1%)".
     * Si falta alguna medición devuelve un guion.
     */
    public String formatDiferencia(Double actual, Double anterior, String unidad) {
        if (actual == null || anterior == null) return "—";
        double diff = CalculosNutricion.redondear(actual - anterior, 2);
        Double pct = CalculosNutricion.variacionPorcentual(actual, anterior);
        String signo = diff > 0 ? "+" : "";
        String pctTxt = pct == null ? "" : " (" + signo + pct + "%)";
        return signo + diff + (unidad.isEmpty() ? "" : " " + unidad) + pctTxt;
    }

    /**
     * Objetivo del plan más reciente; sirve para decidir si un cambio en el comparativo es favorable.
     */
    public ObjetivoTratamiento getObjetivoComparativo() {
        return planesGuardados.isEmpty() ? null : planesGuardados.get(0).getObjetivo();
    }

    /**
     * Tabla comparativa última consulta vs. anterior. Para peso y masa muscular se indica el sentido esperado
     * según el objetivo: -1 debe bajar, 0 mantenerse, 1 subir, null no se evalúa.
     */
    public List<MedicionComparada> getMedicionesComparadas() {
        if (!hayComparativo) return Collections.emptyList();
        Consulta reciente = getUltimaConsulta();
        ObjetivoTratamiento objetivo = getObjetivoComparativo();
        // Sentido esperado del peso según el objetivo: PERDIDA debe bajar (-1) y MANTENIMIENTO no cambiar (0).
        // En GANANCIA el peso no se evalúa aquí (null).
        Integer sentidoPeso = null;
        if (objetivo == ObjetivoTratamiento.PERDIDA) sentidoPeso = -1;
        if (objetivo == ObjetivoTratamiento.MANTENIMIENTO) sentidoPeso = 0;
        return Arrays.asList(
                new MedicionComparada("Peso corporal", "kg", reciente.getPeso(), consultaAnterior.getPeso(), sentidoPeso),
                new MedicionComparada("Masa muscular", "kg", reciente.getMasaMuscular(), consultaAnterior.getMasaMuscular(),
                        objetivo == ObjetivoTratamiento.GANANCIA ? 1 : null),
                new MedicionComparada("IMC", "", reciente.getImc(), consultaAnterior.getImc(), null),
                new MedicionComparada("Grasa corporal", "%", reciente.getGrasaCorporal(), consultaAnterior.getGrasaCorporal(), null),
                new MedicionComparada("Grasa visceral", "", reciente.getGrasaVisceral(), consultaAnterior.getGrasaVisceral(), null),
                new MedicionComparada("Agua corporal", "%", reciente.getPorcentajeAgua(), consultaAnterior.getPorcentajeAgua(), null),
                new MedicionComparada("Talla", "m", reciente.getTalla(), consultaAnterior.getTalla(), null),
                new MedicionComparada("Cintura", "cm", reciente.getCintura(), consultaAnterior.getCintura(), null),
                new MedicionComparada("Cadera", "cm", reciente.getCadera(), consultaAnterior.getCadera(), null));
    }

    /**
     * Fila del comparativo de mediciones: nombre, unidad, valores actual y anterior, y si el cambio va a favor del objetivo.
     */
    public static final class MedicionComparada {
        private final String nombre;
        private final String unidad;
        private final Double actual;
        private final Double anterior;
        private final Integer sentidoObjetivo;

        /** Solo la crea getMedicionesComparadas. */
        MedicionComparada(String nombre, String unidad, Double actual, Double anterior, Integer sentidoObjetivo) {
            this.nombre = nombre;
            this.unidad = unidad;
            this.actual = actual;
            this.anterior = anterior;
            this.sentidoObjetivo = sentidoObjetivo;
        }

        public String getNombre() { return nombre; }
        public String getUnidad() { return unidad; }
        public Double getActual() { return actual; }
        public Double getAnterior() { return anterior; }
        public boolean isEvaluaObjetivo() { return sentidoObjetivo != null; }
        // Clase CSS y texto del resultado: verde si el cambio va en el sentido esperado, alerta si va en contra.
        public String getClaseObjetivo() {
            if (!isEvaluaObjetivo() || actual == null || anterior == null) return "badge-neutro";
            int sentido = sentido();
            if (sentido == sentidoObjetivo) return "badge-exito";
            return sentido == 0 ? "badge-neutro" : "badge-alerta";
        }
        /** Texto del resultado frente al objetivo: a favor, en contra o sin cambio (o faltan mediciones). */
        public String getResultadoObjetivo() {
            if (!isEvaluaObjetivo()) return "";
            if (actual == null || anterior == null) return "Faltan mediciones";
            int sentido = sentido();
            if (sentido == sentidoObjetivo) return "A favor del objetivo";
            return sentido == 0 ? "Sin cambio" : "En contra del objetivo";
        }
        // Sentido del cambio (-1, 0 o 1), redondeando a 2 decimales para que diferencias mínimas cuenten como "sin cambio".
        private int sentido() {
            return (int) Math.signum(CalculosNutricion.redondear(actual - anterior, 2));
        }
    }

    /**
     * Botón "Nueva consulta": prepara una consulta vacía y cambia a la pestaña de consulta (índice 1).
     */
    public void nuevaConsulta() {
        prepararNuevaConsulta();
        tabActivo = 1;
    }

    /**
     * Abre una consulta del historial en la pestaña de consulta. El EJB la busca validando que sea del paciente cargado.
     */
    public void verConsulta(Consulta c) {
        if (c == null || c.getId() == null || paciente == null) {
            return;
        }
        Consulta detalle = consultaFacade.detalle(c.getId(), paciente);
        if (detalle != null) {
            consultaActual = detalle;
            prepararCitasParaConsulta();
            tabActivo = 1;
        }
    }

    /**
     * Recalcula el IMC (peso / talla al cuadrado) por AJAX cuando cambian peso o talla.
     */
    public void recalcularImc() {
        if (consultaActual != null) {
            consultaActual.setImc(CalculosNutricion.imc(consultaActual.getPeso(), consultaActual.getTalla()));
        }
    }

    /**
     * Guarda la consulta. Con cerrar = false queda como borrador editable; con cerrar = true se bloquea en modo
     * solo lectura (no se puede modificar después, como exige un expediente clínico).
     */
    public void guardarConsulta(boolean cerrar) {
        try {
            if (paciente == null) {
                Mensajes.error("No se ha cargado ningún paciente.");
                return;
            }
            consultaActual.setPaciente(paciente);
            Consulta guardada = consultaFacade.guardar(consultaActual, cerrar, loginBean.getConsultorioActivo(), citaConsultaId);
            consultaActual = guardada;
            // Se recarga todo el expediente para que historial, gráficas y comparativo incluyan la consulta guardada.
            recargarExpediente();
            Mensajes.info(cerrar
                    ? "Consulta cerrada y bloqueada en modo solo lectura."
                    : "Consulta guardada como borrador.");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Guarda los antecedentes clínicos del paciente (validando en el EJB que sea del consultorio activo).
     */
    public void guardarAntecedentes() {
        try {
            pacienteFacade.guardarAntecedentes(paciente, loginBean.getConsultorioActivo());
            cargarDatosPaciente();
            Mensajes.info("Antecedentes clínicos actualizados.");
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Guarda las alergias marcadas. Se borra la revisión SMAE porque las exclusiones de alimentos cambian.
     */
    public void guardarAlergias() {
        try {
            pacienteFacade.guardarAlergias(paciente, alergiasSeleccionadas, loginBean.getConsultorioActivo());
            revisionCatalogoSmae = null;
            cargarDatosPaciente();
            if (borradorAlimenticio != null) {
                // El borrador en pantalla se armó con las restricciones anteriores: se avisa y se pide revisar de nuevo.
                alergiasCambiaronTrasBorrador = true;
                revisionAlimenticiaConfirmada = false;
                Mensajes.info("Alergias actualizadas. La dieta en borrador se armó con las anteriores: genera otra antes de aprobarla.");
            } else {
                Mensajes.info("Alergias e intolerancias actualizadas.");
            }
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Clase de insignia según los rangos de IMC de la OMS: bajo peso (menor a 18.5), normal (hasta 25),
     * sobrepeso (hasta 30) y obesidad (30 o más).
     */
    public String getImcBadgeClass(Double imc) {
        if (imc == null) return "badge badge-neutro";
        if (imc < 18.5) return "badge badge-alerta";
        if (imc < 25) return "badge badge-exito";
        if (imc < 30) return "badge badge-alerta";
        return "badge badge-peligro";
    }

    /**
     * Sube un archivo al expediente. Se lee el Part del formulario multipart directamente de la petición
     * (p:fileUpload en modo simple, recibido con la API estándar de Servlet 3). El EJB valida tipo,
     * tamaño, categoría y permisos y guarda el archivo en disco fuera de la carpeta web.
     * Al terminar se redirige (patrón Post/Redirect/Get) para que recargar la página no vuelva a subir el archivo.
     */
    public String subirAdjunto() {
        tabActivo = PESTANA_ARCHIVOS;
        try {
            if (paciente == null || !loginBean.isPuedeVerExpedientes()) {
                throw new ReglaNegocioException("El expediente no está disponible.");
            }
            HttpServletRequest peticion = (HttpServletRequest) FacesContext.getCurrentInstance()
                    .getExternalContext().getRequest();
            // Nombre del campo = id de cliente JSF completo del input de archivo (pestañas:formulario:campo).
            Part archivo = peticion.getPart("tabsExpediente:frmCargaAdjunto:archivoAdjunto");
            if (archivo == null || archivo.getSize() == 0) {
                throw new ReglaNegocioException("Selecciona un archivo con contenido.");
            }
            // try-with-resources: el flujo del archivo se cierra aunque falle el guardado.
            try (InputStream datos = archivo.getInputStream()) {
                archivoFacade.guardar(pacienteId, loginBean.getConsultorioActivo().getId(),
                        loginBean.getUsuario().getRol(), categoriaAdjunto, fechaFoto,
                        archivo.getSubmittedFileName(), archivo.getSize(), datos);
            }
            Mensajes.info("Archivo guardado en el expediente.");
            // El mensaje se conserva tras el redirect con el flash de JSF.
            Mensajes.conservarTrasRedireccion();
            return "/vistas/pacientes/expediente?faces-redirect=true&id=" + pacienteId + "&archivos=1";
        } catch (Exception e) {
            Mensajes.error(e);
            return null;
        }
    }

    /**
     * Adjuntos filtrados por la categoría elegida en la tabla (sin filtro, todos).
     */
    public List<ArchivoAdjunto> getAdjuntosFiltrados() {
        if (filtroAdjuntos == null) {
            return adjuntos;
        }
        return adjuntos.stream().filter(archivo -> archivo.getCategoria() == filtroAdjuntos)
                .collect(Collectors.toList());
    }

    /**
     * Solo las fotos de progreso, ordenadas por fecha de la foto (y por id si coinciden).
     */
    public List<ArchivoAdjunto> getFotosProgreso() {
        return adjuntos.stream().filter(archivo -> archivo.getCategoria() == CategoriaArchivo.FOTO_PROGRESO)
                .sorted(Comparator.comparing(ArchivoAdjunto::getFechaFoto).thenComparing(ArchivoAdjunto::getId))
                .collect(Collectors.toList());
    }

    /**
     * Texto para el selector de fotos: fecha y nombre del archivo.
     */
    public String etiquetaFoto(ArchivoAdjunto foto) {
        return new SimpleDateFormat("dd/MM/yyyy").format(foto.getFechaFoto()) + " · " + foto.getNombreOriginal();
    }

    /**
     * Compara dos fotos de progreso lado a lado. Se buscan dentro de las fotos del propio expediente (no se
     * aceptan ids ajenos) y deben ser de fechas distintas para que la comparación tenga sentido.
     */
    public void compararFotos() {
        List<ArchivoAdjunto> seleccion = getFotosProgreso().stream()
                .filter(foto -> foto.getId().equals(primeraFotoId) || foto.getId().equals(segundaFotoId))
                .collect(Collectors.toList());
        if (seleccion.size() != 2 || seleccion.get(0).getFechaFoto().equals(seleccion.get(1).getFechaFoto())) {
            fotosComparadas = Collections.emptyList();
            Mensajes.error("Selecciona dos fotografías de fechas distintas.");
            return;
        }
        fotosComparadas = seleccion;
    }

    // Getters y setters de adjuntos y fotos.
    public CategoriaArchivo[] getCategoriasAdjunto() { return CategoriaArchivo.values(); }
    public CategoriaArchivo getCategoriaAdjunto() { return categoriaAdjunto; }
    public void setCategoriaAdjunto(CategoriaArchivo categoriaAdjunto) { this.categoriaAdjunto = categoriaAdjunto; }
    public CategoriaArchivo getFiltroAdjuntos() { return filtroAdjuntos; }
    public void setFiltroAdjuntos(CategoriaArchivo filtroAdjuntos) { this.filtroAdjuntos = filtroAdjuntos; }
    public Date getFechaFoto() { return fechaFoto; }
    public void setFechaFoto(Date fechaFoto) { this.fechaFoto = fechaFoto; }
    public Long getPrimeraFotoId() { return primeraFotoId; }
    public void setPrimeraFotoId(Long primeraFotoId) { this.primeraFotoId = primeraFotoId; }
    public Long getSegundaFotoId() { return segundaFotoId; }
    public void setSegundaFotoId(Long segundaFotoId) { this.segundaFotoId = segundaFotoId; }
    public List<ArchivoAdjunto> getFotosComparadas() { return fotosComparadas; }

    // Getters y setters de los datos generales del expediente.
    public Paciente getPaciente() { return paciente; }
    public List<Consulta> getHistorial() { return historial; }
    /** Consulta más reciente del historial (la primera de la lista), o null si el paciente no tiene consultas. */
    public Consulta getUltimaConsulta() { return historial.isEmpty() ? null : historial.get(0); }
    public com.nutricion.entidades.Cita getProximaCita() { return proximaCita; }
    public List<Alergia> getCatalogoAlergias() { return catalogoAlergias; }
    public List<Long> getAlergiasSeleccionadas() { return alergiasSeleccionadas; }
    public void setAlergiasSeleccionadas(List<Long> alergiasSeleccionadas) { this.alergiasSeleccionadas = alergiasSeleccionadas; }
    public Consulta getConsultaActual() { return consultaActual; }
    public void setConsultaActual(Consulta consultaActual) { this.consultaActual = consultaActual; }
    /**
     * Antes de validar un formulario del expediente, recuerda la pestaña que lo contiene. Así, si la
     * validación falla o la acción muestra un aviso, la vista se vuelve a dibujar en esa pestaña con sus
     * mensajes en lugar de regresar a Historial. Las acciones que cambian de pestaña lo hacen después.
     */
    public void recordarPestana(ComponentSystemEvent evento) {
        UIComponent actual = evento.getComponent();
        while (actual != null && !(actual instanceof Tab && actual.getParent() instanceof TabView)) {
            actual = actual.getParent();
        }
        if (actual == null) {
            return;
        }
        int indice = 0;
        for (UIComponent hijo : actual.getParent().getChildren()) {
            if (hijo == actual) {
                tabActivo = indice;
                return;
            }
            if (hijo instanceof Tab && hijo.isRendered()) {
                indice++;
            }
        }
    }

    // Getters y setters de pestaña, filtros de evolución, gráficas y planes usados por la vista.
    public int getTabActivo() { return tabActivo; }
    public void setTabActivo(int tabActivo) { this.tabActivo = tabActivo; }
    public List<Cita> getCitasParaConsulta() { return citasParaConsulta; }
    public Long getCitaConsultaId() { return citaConsultaId; }
    public void setCitaConsultaId(Long citaConsultaId) { this.citaConsultaId = citaConsultaId; }
    /** Texto de una cita para el selector: fecha, hora y estado (por ejemplo «10/12/2026 10:00 · Confirmada»). */
    public String etiquetaCita(Cita cita) {
        return new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm").format(cita.getFechaHora()) + " · " + cita.getEstado().getEtiqueta();
    }
    public Date getEvolucionDesde() { return evolucionDesde; }
    public void setEvolucionDesde(Date evolucionDesde) { this.evolucionDesde = evolucionDesde; }
    public Date getEvolucionHasta() { return evolucionHasta; }
    public void setEvolucionHasta(Date evolucionHasta) { this.evolucionHasta = evolucionHasta; }
    public LineChartModel getGraficaPeso() { return graficaPeso; }
    public LineChartModel getGraficaImc() { return graficaImc; }
    public LineChartModel getGraficaGrasa() { return graficaGrasa; }
    public LineChartModel getGraficaMusculo() { return graficaMusculo; }
    public LineChartModel getGraficaTalla() { return graficaTalla; }
    public LineChartModel getGraficaGrasaVisceral() { return graficaGrasaVisceral; }
    public LineChartModel getGraficaAgua() { return graficaAgua; }
    public Consulta getConsultaAnterior() { return consultaAnterior; }
    public boolean isHayComparativo() { return hayComparativo; }
    public PlanTratamiento getPlanActual() { return planActual; }
    public void setPlanActual(PlanTratamiento planActual) { this.planActual = planActual; }
    public List<PlanTratamiento> getPlanesGuardados() { return planesGuardados; }
    public PlanAlimenticio getBorradorAlimenticio() { return borradorAlimenticio; }
    public PlanAlimenticio getPlanAlimenticioAprobado() { return planAlimenticioAprobado; }
    public RevisionCatalogoSmae getRevisionCatalogoSmae() { return revisionCatalogoSmae; }
    public boolean isRevisionAlimenticiaConfirmada() { return revisionAlimenticiaConfirmada; }
    public void setRevisionAlimenticiaConfirmada(boolean confirmada) { revisionAlimenticiaConfirmada = confirmada; }
    public TiempoComida[] getTiemposComida() { return TiempoComida.values(); }
}
