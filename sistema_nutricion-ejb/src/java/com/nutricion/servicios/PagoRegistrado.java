package com.nutricion.servicios;

import com.nutricion.entidades.MetodoPago;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/** Datos de un pago registrado que puede consultar recepción, sin información clínica. */
/*
 * DTO inmutable que PagoFacade.registrados arma a partir de una consulta JPQL. Si el paciente fue eliminado,
 * el nombre llega como "Paciente eliminado" y la fecha de consulta sale de la copia guardada en el pago.
 * Es Serializable para poder vivir en beans JSF con alcance de vista o sesión.
 */
public final class PagoRegistrado implements Serializable {

    private static final long serialVersionUID = 1L;
    private final Long id;
    private final String nombrePaciente;
    private final Date fechaConsulta;
    private final Date fechaPago;
    private final BigDecimal monto;
    private final MetodoPago metodo;

    public PagoRegistrado(Long id, String nombrePaciente, Date fechaConsulta, Date fechaPago,
            BigDecimal monto, MetodoPago metodo) {
        this.id = id;
        this.nombrePaciente = nombrePaciente;
        this.fechaConsulta = fechaConsulta;
        this.fechaPago = fechaPago;
        this.monto = monto;
        this.metodo = metodo;
    }

    public Long getId() { return id; }
    public String getNombrePaciente() { return nombrePaciente; }
    public Date getFechaConsulta() { return fechaConsulta; }
    public Date getFechaPago() { return fechaPago; }
    public BigDecimal getMonto() { return monto; }
    public MetodoPago getMetodo() { return metodo; }
}
