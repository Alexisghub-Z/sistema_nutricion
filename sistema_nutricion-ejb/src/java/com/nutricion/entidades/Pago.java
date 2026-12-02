package com.nutricion.entidades;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import javax.persistence.*;

/**
 * Cobro registrado de una consulta (HU-38, HU-39). Complementa los campos de pago de {@link Consulta}:
 * la consulta conserva el monto acordado y su estado, y esta tabla guarda el cobro liquidado con su
 * fecha de liquidación, que es la que usan los ingresos del panel.
 */
@Entity
// Restricción única en consulta_id: una consulta solo puede cobrarse una vez. El índice acelera los
// reportes de ingresos por consultorio y fecha.
@Table(name = "pagos", uniqueConstraints = @UniqueConstraint(name = "uq_pagos_consulta", columnNames = "consulta_id"),
        indexes = @Index(name = "ix_pagos_consultorio_fecha", columnList = "consultorio_id, fecha"))
public class Pago implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Consultorio que recibe el pago; obligatorio, para que el ingreso no se pierda aunque se borre el
    // paciente.
    @ManyToOne(optional = false)
    @JoinColumn(name = "consultorio_id", nullable = false)
    private Consultorio consultorio;

    /** Nulo cuando el paciente se eliminó: el cobro se conserva para no alterar los ingresos ya registrados. */
    @ManyToOne
    @JoinColumn(name = "paciente_id")
    private Paciente paciente;

    /** Nula junto con el paciente; mientras exista identifica la consulta cobrada. */
    @ManyToOne
    @JoinColumn(name = "consulta_id")
    private Consulta consulta;

    /** Fecha de la consulta cobrada, para seguir mostrándola cuando el expediente ya no existe. */
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_consulta")
    private Date fechaConsulta;

    // Monto cobrado: BigDecimal con 2 decimales para evitar errores de redondeo con dinero.
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal monto;

    // Forma de pago y estado del cobro, guardados como texto.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MetodoPago metodo = MetodoPago.EFECTIVO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoPago estado = EstadoPago.PAGADO;

    /** Fecha de liquidación del cobro. */
    @Temporal(TemporalType.TIMESTAMP)
    @Column(nullable = false)
    private Date fecha;

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Consultorio getConsultorio() { return consultorio; }
    public void setConsultorio(Consultorio consultorio) { this.consultorio = consultorio; }
    public Paciente getPaciente() { return paciente; }
    public void setPaciente(Paciente paciente) { this.paciente = paciente; }
    public Consulta getConsulta() { return consulta; }
    public void setConsulta(Consulta consulta) { this.consulta = consulta; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public MetodoPago getMetodo() { return metodo; }
    public void setMetodo(MetodoPago metodo) { this.metodo = metodo; }
    public EstadoPago getEstado() { return estado; }
    public void setEstado(EstadoPago estado) { this.estado = estado; }
    public Date getFecha() { return fecha; }
    public Date getFechaConsulta() { return fechaConsulta; }
    public void setFechaConsulta(Date fechaConsulta) { this.fechaConsulta = fechaConsulta; }
    public void setFecha(Date fecha) { this.fecha = fecha; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof Pago && id != null && id.equals(((Pago) o).id);
    }
}
