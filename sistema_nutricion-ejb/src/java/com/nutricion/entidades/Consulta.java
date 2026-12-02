package com.nutricion.entidades;

import com.nutricion.util.CalculosNutricion;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;
import javax.persistence.*;

/**
 * Consulta clínica de un paciente: antropometría, nota clínica en siete apartados (HU-10), datos de
 * pago y cierre. Al cerrarla queda en solo lectura. El IMC se calcula automáticamente.
 */
@Entity
@Table(name = "consultas")
@NamedQueries({
    // Consultas con nombre (JPQL): se validan al arrancar y los servicios las invocan por su nombre.
    @NamedQuery(name = "Consulta.porPaciente", query = "SELECT c FROM Consulta c WHERE c.paciente = :paciente ORDER BY c.fecha DESC, c.id DESC"),
    @NamedQuery(name = "Consulta.porPacienteAsc", query = "SELECT c FROM Consulta c WHERE c.paciente = :paciente ORDER BY c.fecha"),
    @NamedQuery(name = "Consulta.recientes", query = "SELECT c FROM Consulta c ORDER BY c.fecha DESC"),
    @NamedQuery(name = "Consulta.contarEntre", query = "SELECT COUNT(c) FROM Consulta c WHERE c.fecha >= :desde AND c.fecha < :hasta"),
    @NamedQuery(name = "Consulta.ingresosEntre", query = "SELECT SUM(c.montoConsulta) FROM Consulta c WHERE c.fecha >= :desde AND c.fecha < :hasta AND c.estadoPago = com.nutricion.entidades.EstadoPago.PAGADO")
})
public class Consulta implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Paciente atendido (obligatorio).
    @ManyToOne(optional = false)
    @JoinColumn(name = "paciente_id", nullable = false)
    private Paciente paciente;

    /** Opcional: las consultas históricas pueden no tener cita. */
    // Dueño de la relación 1 a 1 con la cita (la llave cita_id está en esta tabla). unique evita dos
    // consultas para la misma cita.
    @OneToOne
    @JoinColumn(name = "cita_id", unique = true)
    private Cita cita;

    // Fecha y hora de la consulta; si no se captura, se asigna la actual en calcular().
    @Temporal(TemporalType.TIMESTAMP)
    @Column(nullable = false)
    private Date fecha;

    @Column(length = 500)
    private String motivo;

    // ---- Antropometría ----
    /** kg */
    // Los datos antropométricos son Double (admiten nulo) porque no siempre se miden todos.
    private Double peso;
    /** metros */
    private Double talla;
    /** Calculado automáticamente a partir de peso y talla. */
    private Double imc;
    /** porcentaje */
    @Column(name = "grasa_corporal")
    private Double grasaCorporal;
    /** kg */
    @Column(name = "masa_muscular_kg")
    private Double masaMuscular;
    /** porcentaje */
    @Column(name = "porcentaje_agua")
    private Double porcentajeAgua;
    /** nivel 1 - 30 */
    @Column(name = "grasa_visceral")
    private Double grasaVisceral;
    /** cm */
    private Double cintura;
    /** cm */
    private Double cadera;
    /** ej. 120/80 */
    @Column(name = "presion_arterial", length = 20)
    private String presionArterial;

    // ---- Notas clínicas: 7 apartados independientes (HU-10) ----
    /** 2. Historia dietética */
    // @Lob: texto largo sin el límite de un VARCHAR normal; se usa en las notas clínicas extensas.
    @Lob
    @Column(name = "historia_dietetica")
    private String historiaDietetica;
    /** 3. Actividad física */
    @Lob
    @Column(name = "actividad_fisica")
    private String actividadFisica;
    /** 4. Signos y síntomas */
    @Lob
    @Column(name = "signos_sintomas")
    private String signosSintomas;
    /** 5. Diagnóstico nutricio */
    @Column(length = 2000)
    private String diagnostico;
    /** 6. Intervención y estrategia nutricional */
    @Lob
    @Column(name = "intervencion")
    private String intervencion;
    /** 7. Monitoreo y metas */
    @Lob
    @Column(name = "monitoreo")
    private String monitoreo;

    // Campos heredados de la versión inicial (compatibilidad)
    // Estos tres campos son de la versión inicial del sistema y se conservan para no perder datos
    // antiguos.
    @Column(length = 2000)
    private String notas;
    @Column(length = 2000)
    private String objetivo;
    @Column(name = "plan_nutricional", length = 4000)
    private String plan;

    /** Si está cerrada, la consulta y su nota clínica quedan en solo lectura (HU-10). */
    // Regla de negocio: una consulta cerrada ya no se puede editar (queda como registro clínico).
    @Column(nullable = false)
    private boolean cerrada = false;

    // Momento en que se cerró la consulta.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_cierre")
    private Date fechaCierre;

    // Fecha sugerida de la siguiente cita (solo fecha).
    @Temporal(TemporalType.DATE)
    @Column(name = "proxima_cita")
    private Date proximaCita;

    // ---- Pago ----
    // Dinero: BigDecimal con 2 decimales (precision 10, scale 2). Nunca se usa double para dinero por
    // errores de redondeo.
    @Column(name = "monto_consulta", precision = 10, scale = 2)
    private BigDecimal montoConsulta;

    // Forma de pago; por omisión efectivo.
    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_pago", length = 20)
    private MetodoPago metodoPago = MetodoPago.EFECTIVO;

    // Para cerrar la consulta el cobro debe estar pagado (regla validada en el servicio).
    @Enumerated(EnumType.STRING)
    @Column(name = "estado_pago", nullable = false, length = 20)
    private EstadoPago estadoPago = EstadoPago.PENDIENTE;

    // Momento en que se registró el pago.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_pago")
    private Date fechaPago;

    // @PrePersist y @PreUpdate: se ejecuta antes de insertar y antes de actualizar. Asigna la fecha si
    // falta y recalcula el IMC con peso y talla, de modo que nunca quede desactualizado.
    @PrePersist
    @PreUpdate
    void calcular() {
        if (fecha == null) {
            fecha = new Date();
        }
        imc = CalculosNutricion.imc(peso, talla);
    }

    /** Clasificación OMS del IMC. */
    public String getClasificacionImc() {
        return CalculosNutricion.clasificarImc(imc);
    }

    /** Índice cintura/cadera. */
    public Double getIndiceCinturaCadera() {
        return CalculosNutricion.indiceCinturaCadera(cintura, cadera);
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Paciente getPaciente() { return paciente; }
    public void setPaciente(Paciente paciente) { this.paciente = paciente; }
    public Cita getCita() { return cita; }
    public void setCita(Cita cita) { this.cita = cita; }
    public Date getFecha() { return fecha; }
    public void setFecha(Date fecha) { this.fecha = fecha; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public Double getPeso() { return peso; }
    public void setPeso(Double peso) { this.peso = peso; }
    public Double getTalla() { return talla; }
    public void setTalla(Double talla) { this.talla = talla; }
    public Double getImc() { return imc; }
    public void setImc(Double imc) { this.imc = imc; }
    public Double getGrasaCorporal() { return grasaCorporal; }
    public void setGrasaCorporal(Double grasaCorporal) { this.grasaCorporal = grasaCorporal; }
    public Double getMasaMuscular() { return masaMuscular; }
    public void setMasaMuscular(Double masaMuscular) { this.masaMuscular = masaMuscular; }
    public Double getPorcentajeAgua() { return porcentajeAgua; }
    public void setPorcentajeAgua(Double porcentajeAgua) { this.porcentajeAgua = porcentajeAgua; }
    public Double getGrasaVisceral() { return grasaVisceral; }
    public void setGrasaVisceral(Double grasaVisceral) { this.grasaVisceral = grasaVisceral; }
    public Double getCintura() { return cintura; }
    public void setCintura(Double cintura) { this.cintura = cintura; }
    public Double getCadera() { return cadera; }
    public void setCadera(Double cadera) { this.cadera = cadera; }
    public String getPresionArterial() { return presionArterial; }
    public void setPresionArterial(String presionArterial) { this.presionArterial = presionArterial; }
    public String getHistoriaDietetica() { return historiaDietetica; }
    public void setHistoriaDietetica(String historiaDietetica) { this.historiaDietetica = historiaDietetica; }
    public String getActividadFisica() { return actividadFisica; }
    public void setActividadFisica(String actividadFisica) { this.actividadFisica = actividadFisica; }
    public String getSignosSintomas() { return signosSintomas; }
    public void setSignosSintomas(String signosSintomas) { this.signosSintomas = signosSintomas; }
    public String getIntervencion() { return intervencion; }
    public void setIntervencion(String intervencion) { this.intervencion = intervencion; }
    public String getMonitoreo() { return monitoreo; }
    public void setMonitoreo(String monitoreo) { this.monitoreo = monitoreo; }
    public boolean isCerrada() { return cerrada; }
    public void setCerrada(boolean cerrada) { this.cerrada = cerrada; }
    public Date getFechaCierre() { return fechaCierre; }
    public void setFechaCierre(Date fechaCierre) { this.fechaCierre = fechaCierre; }
    public String getEstadoTexto() { return cerrada ? "Cerrada" : "Borrador"; }
    public String getNotas() { return notas; }
    public void setNotas(String notas) { this.notas = notas; }
    public String getDiagnostico() { return diagnostico; }
    public void setDiagnostico(String diagnostico) { this.diagnostico = diagnostico; }
    public String getObjetivo() { return objetivo; }
    public void setObjetivo(String objetivo) { this.objetivo = objetivo; }
    public String getPlan() { return plan; }
    public void setPlan(String plan) { this.plan = plan; }
    public Date getProximaCita() { return proximaCita; }
    public void setProximaCita(Date proximaCita) { this.proximaCita = proximaCita; }
    public BigDecimal getMontoConsulta() { return montoConsulta; }
    public void setMontoConsulta(BigDecimal montoConsulta) { this.montoConsulta = montoConsulta; }
    public MetodoPago getMetodoPago() { return metodoPago; }
    public void setMetodoPago(MetodoPago metodoPago) { this.metodoPago = metodoPago; }
    public EstadoPago getEstadoPago() { return estadoPago; }
    public void setEstadoPago(EstadoPago estadoPago) { this.estadoPago = estadoPago; }
    public Date getFechaPago() { return fechaPago; }
    public void setFechaPago(Date fechaPago) { this.fechaPago = fechaPago; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof Consulta && id != null && id.equals(((Consulta) o).id);
    }
}
