package com.nutricion.web.beans;

import com.nutricion.entidades.Cita;
import com.nutricion.entidades.Consulta;
import com.nutricion.entidades.EstadoCita;
import com.nutricion.entidades.Paciente;
import com.nutricion.entidades.PlanAlimenticio;
import com.nutricion.entidades.TiempoComida;
import com.nutricion.servicios.CitaFacade;
import com.nutricion.servicios.ConsultaFacade;
import com.nutricion.servicios.PacienteFacade;
import com.nutricion.servicios.PlanAlimenticioFacade;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.ejb.EJB;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Named;
import org.primefaces.model.chart.AxisType;
import org.primefaces.model.chart.CategoryAxis;
import org.primefaces.model.chart.LineChartModel;
import org.primefaces.model.chart.LineChartSeries;

/** Próxima cita y mediciones propias mediante código único. */
// Portal público del paciente: sin usuario ni contraseña, entra con el código de acceso único que le da
// su nutriólogo. ViewScoped: la información solo vive mientras la pestaña está en esta vista; al salir
// o recargar hay que volver a escribir el código (no se crea una sesión de paciente).
@Named
@ViewScoped
public class PortalPacienteBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private PacienteFacade pacienteFacade;

    @EJB
    private ConsultaFacade consultaFacade;

    @EJB
    private CitaFacade citaFacade;

    @EJB
    private PlanAlimenticioFacade planAlimenticioFacade;

    // Datos que se muestran al paciente: sus mediciones, próxima cita, plan alimenticio entregado y gráficas.
    private String codigoAcceso;
    private Paciente paciente;
    private List<Consulta> consultas = new ArrayList<>();
    private Cita siguienteCita;
    private PlanAlimenticio planAlimenticio;
    private LineChartModel graficaPeso;
    private LineChartModel graficaImc;

    /**
     * Entrada al portal con el código de acceso. Si es válido carga los datos del paciente; si no, muestra
     * un mensaje que no revela información de nadie.
     */
    public void ingresar() {
        // no-store: la página contiene datos de salud y no debe quedar en la caché del navegador.
        FacesContext.getCurrentInstance().getExternalContext().setResponseHeader("Cache-Control", "no-store");
        if (codigoAcceso == null || codigoAcceso.trim().isEmpty()) {
            Mensajes.error("Escribe tu código de acceso.");
            return;
        }
        Paciente p = pacienteFacade.porCodigoAcceso(codigoAcceso);
        if (p == null) {
            // Ayuda al usuario: si escribió por error el código de una cita, se le indica dónde consultarla.
            if (citaFacade.porCodigo(codigoAcceso) != null) {
                Mensajes.error("Ese es un código de cita. Consúltalo en «Mi cita», en el menú superior.");
            } else {
                Mensajes.error("Código no válido. Verifica con tu nutriólogo.");
            }
            return;
        }
        // Se borra el código del campo para que no quede visible en el formulario.
        codigoAcceso = null;
        cargar(p);
    }

    /**
     * Refresca los datos (botón actualizar o después de confirmar/cancelar la cita). Se vuelve a validar el
     * código: si el consultorio lo revocó o regeneró, se cierra el acceso de inmediato.
     */
    public void actualizar() {
        FacesContext.getCurrentInstance().getExternalContext().setResponseHeader("Cache-Control", "no-store");
        if (paciente == null) {
            return;
        }
        Paciente actual = pacienteFacade.porCodigoAcceso(paciente.getCodigoAcceso());
        if (actual == null) {
            salir();
            Mensajes.error("El acceso al portal ya no está disponible. Verifica tu código con el consultorio.");
            return;
        }
        cargar(actual);
    }

    /**
     * Consulta en los EJB todo lo que verá el paciente y arma las gráficas.
     */
    private void cargar(Paciente actual) {
        paciente = actual;
        consultas = consultaFacade.medicionesParaPortal(paciente);
        siguienteCita = citaFacade.siguienteDePaciente(paciente);
        // Solo se muestra el plan alimenticio que el nutriólogo marcó como entregado.
        planAlimenticio = planAlimenticioFacade.entregadoParaCodigo(paciente.getCodigoAcceso());
        construirGraficas();
    }

    /**
     * Cierra el portal limpiando todos los datos del paciente de la vista.
     */
    public void salir() {
        paciente = null;
        codigoAcceso = null;
        consultas.clear();
        siguienteCita = null;
        planAlimenticio = null;
        graficaPeso = null;
        graficaImc = null;
    }

    /**
     * El paciente confirma o cancela su próxima cita desde el portal. El EJB comprueba que la cita sea
     * realmente de este paciente y que el cambio de estado esté permitido.
     */
    public void actualizarCita(EstadoCita estado) {
        if (paciente == null || siguienteCita == null) {
            return;
        }
        try {
            citaFacade.actualizarDesdePortal(siguienteCita.getId(), paciente, estado);
            Mensajes.info(estado == EstadoCita.CONFIRMADA ? "Tu cita quedó confirmada." : "Tu cita quedó cancelada.");
        } catch (Exception e) {
            Mensajes.error(e);
        }
        actualizar();
    }

    /**
     * Construye las gráficas de evolución de peso e IMC (PrimeFaces LineChartModel) a partir de las consultas.
     */
    private void construirGraficas() {
        SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yy", new Locale("es", "MX"));
        graficaPeso = crearModeloBase("Evolución de peso (kg)");
        graficaPeso.setSeriesColors("2f855a");
        graficaImc = crearModeloBase("Evolución de IMC");
        graficaImc.setSeriesColors("2b6cb0");

        LineChartSeries sPeso = new LineChartSeries();
        sPeso.setLabel("Peso (kg)");
        LineChartSeries sImc = new LineChartSeries();
        sImc.setLabel("IMC");

        // Si hay dos consultas el mismo día, la etiqueta se numera ("dd/MM/yy (2)") para que no se encimen en el eje X.
        Map<String, Integer> consultasPorFecha = new HashMap<>();
        for (Consulta c : consultas) {
            String et = fmt.format(c.getFecha());
            int numero = consultasPorFecha.merge(et, 1, Integer::sum);
            if (numero > 1) {
                et += " (" + numero + ")";
            }
            // Solo se grafican los valores que existen; una consulta sin peso no rompe la serie.
            if (c.getPeso() != null) {
                sPeso.set(et, c.getPeso());
            }
            if (c.getImc() != null) {
                sImc.set(et, c.getImc());
            }
        }
        // Una serie vacía no se agrega: así la vista puede mostrar "sin datos" en vez de una gráfica vacía.
        if (!sPeso.getData().isEmpty()) {
            graficaPeso.addSeries(sPeso);
        }
        if (!sImc.getData().isEmpty()) {
            graficaImc.addSeries(sImc);
        }
    }

    /**
     * Configuración común de ambas gráficas: título, leyenda, etiquetas en los puntos, eje X por categorías (fechas)
     * y la función JavaScript graficaNutriVida que ajusta el estilo (extender de jqPlot).
     */
    private LineChartModel crearModeloBase(String titulo) {
        LineChartModel m = new LineChartModel();
        m.setTitle(titulo);
        m.setLegendPosition("ne");
        m.setShowPointLabels(true);
        m.setExtender("graficaNutriVida");
        m.getAxes().put(AxisType.X, new CategoryAxis("Fecha"));
        return m;
    }

    /**
     * Última consulta registrada (la lista viene en orden cronológico), para mostrar el resumen actual.
     */
    public Consulta getUltimaConsulta() {
        return consultas.isEmpty() ? null : consultas.get(consultas.size() - 1);
    }

    // Getters y setters para la vista.
    public String getCodigoAcceso() { return codigoAcceso; }
    public void setCodigoAcceso(String codigoAcceso) { this.codigoAcceso = codigoAcceso; }
    public Paciente getPaciente() { return paciente; }
    public List<Consulta> getConsultas() { return consultas; }
    public Cita getSiguienteCita() { return siguienteCita; }
    public PlanAlimenticio getPlanAlimenticio() { return planAlimenticio; }
    public TiempoComida[] getTiemposComida() { return TiempoComida.values(); }
    public LineChartModel getGraficaPeso() { return graficaPeso; }
    public LineChartModel getGraficaImc() { return graficaImc; }
}
