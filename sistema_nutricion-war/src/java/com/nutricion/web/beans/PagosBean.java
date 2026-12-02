package com.nutricion.web.beans;

import com.nutricion.entidades.MetodoPago;
import com.nutricion.servicios.ConsultaFacade;
import com.nutricion.servicios.PagoFacade;
import com.nutricion.servicios.PagoPendiente;
import com.nutricion.servicios.PagoRegistrado;
import com.nutricion.util.ReglaNegocioException;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.context.FacesContext;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Pantalla de pagos: lista pagos pendientes (consultas sin cobrar) y pagos ya registrados, con filtros
 * por paciente y rango de fechas, y permite liquidar un pago eligiendo el método. Todo acotado al consultorio activo.
 */
@Named
@ViewScoped
public class PagosBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private ConsultaFacade consultaFacade;
    @EJB
    private PagoFacade pagoFacade;
    @Inject
    private LoginBean loginBean;

    private String paciente;
    private Date desde;
    private Date hasta;
    // Método de pago por defecto en el selector.
    private MetodoPago metodo = MetodoPago.EFECTIVO;
    private List<PagoPendiente> pendientes = Collections.emptyList();
    private List<PagoRegistrado> registrados = Collections.emptyList();

    /** Máximo de pagos registrados que se listan a la vez. */
    private static final int MAXIMO_REGISTRADOS = 50;

    /**
     * Aplica los filtros (también se ejecuta al abrir la vista). Si el EJB rechaza algo, se vacían las listas y se muestra el motivo.
     */
    @PostConstruct
    public void filtrar() {
        try {
            pendientes = consultaFacade.pagosPendientes(loginBean.getConsultorioActivo(), paciente, desde, hasta);
            registrados = pagoFacade.registrados(loginBean.getConsultorioActivo(), paciente, desde, hasta, MAXIMO_REGISTRADOS);
        } catch (ReglaNegocioException e) {
            pendientes = Collections.emptyList();
            registrados = Collections.emptyList();
            Mensajes.error(e);
        }
    }

    /**
     * Quita todos los filtros y vuelve a consultar.
     */
    public void limpiar() {
        paciente = null;
        desde = null;
        hasta = null;
        filtrar();
    }

    /**
     * Marca como pagada una consulta. El id llega como parámetro de la petición (consultaCobro) desde el botón de la fila.
     */
    public void liquidar() {
        String consultaId = FacesContext.getCurrentInstance().getExternalContext()
                .getRequestParameterMap().get("consultaCobro");
        try {
            // El EJB devuelve false si el pago ya existía (idempotente: no duplica cobros si se pulsa dos veces).
            boolean registrado = consultaFacade.liquidarPago(Long.valueOf(consultaId), loginBean.getConsultorioActivo(), metodo);
            filtrar();
            Mensajes.info(registrado ? "Pago registrado." : "El pago ya estaba registrado.");
        } catch (NumberFormatException e) {
            // Si no llegó id o no es numérico, no se seleccionó ningún pago pendiente.
            Mensajes.error("Selecciona un pago pendiente.");
        } catch (ReglaNegocioException e) {
            Mensajes.error(e);
        }
    }

    // Getters y setters para los filtros y listas de la vista.
    public String getPaciente() { return paciente; }
    public void setPaciente(String paciente) { this.paciente = paciente; }
    public Date getDesde() { return desde; }
    public void setDesde(Date desde) { this.desde = desde; }
    public Date getHasta() { return hasta; }
    public void setHasta(Date hasta) { this.hasta = hasta; }
    public MetodoPago getMetodo() { return metodo; }
    public void setMetodo(MetodoPago metodo) { this.metodo = metodo; }
    public List<PagoPendiente> getPendientes() { return pendientes; }
    public List<PagoRegistrado> getRegistrados() { return registrados; }
    public int getMaximoRegistrados() { return MAXIMO_REGISTRADOS; }
}
