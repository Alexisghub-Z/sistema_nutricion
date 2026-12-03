package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.*;

/**
 * Cita de un paciente con el consultorio. Puede venir del panel, del portal público o de WhatsApp, y
 * pasa por estados (pendiente, apartada, confirmada, completada, cancelada, no asistió).
 */
@Entity
@Table(name = "citas")
@NamedQueries({
    // Consultas con nombre (JPQL): se validan al arrancar y los servicios las invocan por su nombre.
    @NamedQuery(name = "Cita.todas", query = "SELECT c FROM Cita c ORDER BY c.fechaHora DESC"),
    @NamedQuery(name = "Cita.porEstado", query = "SELECT c FROM Cita c WHERE c.estado = :estado ORDER BY c.fechaHora DESC"),
    @NamedQuery(name = "Cita.entreFechas", query = "SELECT c FROM Cita c WHERE c.fechaHora >= :desde AND c.fechaHora < :hasta ORDER BY c.fechaHora"),
    // Las consultas Cita.proximas y Cita.choques consideran solo citas activas (pendiente, confirmada o
    // apartada): las canceladas o completadas no ocupan horario.
    @NamedQuery(name = "Cita.proximas", query = "SELECT c FROM Cita c WHERE c.fechaHora >= :desde AND c.estado IN (com.nutricion.entidades.EstadoCita.PENDIENTE, com.nutricion.entidades.EstadoCita.CONFIRMADA, com.nutricion.entidades.EstadoCita.APARTADA) ORDER BY c.fechaHora"),
    @NamedQuery(name = "Cita.porPaciente", query = "SELECT c FROM Cita c WHERE c.paciente = :paciente ORDER BY c.fechaHora DESC"),
    @NamedQuery(name = "Cita.porCodigo", query = "SELECT c FROM Cita c WHERE c.codigo = :codigo"),
    @NamedQuery(name = "Cita.choques", query = "SELECT c FROM Cita c WHERE c.paciente.consultorio = :consultorio AND c.estado IN (com.nutricion.entidades.EstadoCita.PENDIENTE, com.nutricion.entidades.EstadoCita.CONFIRMADA, com.nutricion.entidades.EstadoCita.APARTADA) AND c.fechaHora >= :desde AND c.fechaHora < :hasta")
})
public class Cita implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Paciente de la cita (obligatorio). De aquí se obtiene también el consultorio.
    @ManyToOne(optional = false)
    @JoinColumn(name = "paciente_id", nullable = false)
    private Paciente paciente;

    // Fecha y hora de inicio de la cita.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_hora", nullable = false)
    private Date fechaHora;

    // Duración en minutos; 60 por omisión, aunque normalmente se toma de la configuración de la agenda.
    @Column(name = "duracion_minutos", nullable = false)
    private int duracionMinutos = 60;

    // Motivo de consulta capturado al agendar.
    @Column(name = "motivo_consulta", nullable = false, length = 1000)
    private String motivo;

    // Presencial o en línea. Los enums se guardan como texto.
    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_cita", nullable = false, length = 20)
    private TipoCita tipo = TipoCita.PRESENCIAL;

    // Estado del ciclo de vida de la cita; inicia pendiente.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoCita estado = EstadoCita.PENDIENTE;

    // Canal por el que se creó la cita (panel, portal o WhatsApp).
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private OrigenCita origen = OrigenCita.PANEL;

    // Una cita apartada desde el portal retiene el horario solo hasta esta fecha; si no se confirma, se
    // libera.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "expira_apartado")
    private Date expiraApartado;

    // HU-33: marcas de los recordatorios enviados por WhatsApp (una vez por cita y tipo).
    @Column(name = "aviso_wa_24")
    private Date avisoWa24;

    @Column(name = "aviso_wa_1")
    private Date avisoWa1;

    // @Version: bloqueo optimista. JPA aumenta este número en cada modificación; si dos personas editan la
    // misma cita a la vez, la segunda falla en lugar de sobrescribir en silencio.
    @Version
    private Long version;

    /** Código único que recibe el paciente para consultar su cita. */
    // Es único para que dos citas nunca compartan código.
    @Column(name = "codigo_cita", unique = true, length = 12)
    private String codigo;

    // Lado inverso (mappedBy) de la relación 1 a 1: la llave foránea está en Consulta. Es nulo mientras la
    // cita no se atienda.
    @OneToOne(mappedBy = "cita")
    private Consulta consulta;

    // Momento en que se creó el registro; se asigna automáticamente.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_registro", nullable = false)
    private Date fechaRegistro;

    // @PrePersist: JPA ejecuta este método justo antes del primer INSERT; aquí asigna la fecha de registro
    // si no venía.
    @PrePersist
    void alCrear() {
        if (fechaRegistro == null) {
            fechaRegistro = new Date();
        }
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Paciente getPaciente() { return paciente; }
    public void setPaciente(Paciente paciente) { this.paciente = paciente; }
    public Date getFechaHora() { return fechaHora; }
    public void setFechaHora(Date fechaHora) { this.fechaHora = fechaHora; }
    public int getDuracionMinutos() { return duracionMinutos; }
    public void setDuracionMinutos(int duracionMinutos) { this.duracionMinutos = duracionMinutos; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public TipoCita getTipo() { return tipo; }
    public void setTipo(TipoCita tipo) { this.tipo = tipo; }
    public EstadoCita getEstado() { return estado; }
    public void setEstado(EstadoCita estado) { this.estado = estado; }
    public OrigenCita getOrigen() { return origen; }
    public void setOrigen(OrigenCita origen) { this.origen = origen; }
    /** Momento en que se envió el recordatorio de 24 h por WhatsApp (HU-33); nulo si no se ha enviado. */
    public Date getAvisoWa24() { return avisoWa24; }
    public void setAvisoWa24(Date avisoWa24) { this.avisoWa24 = avisoWa24; }
    /** Momento en que se envió el recordatorio de 1 h por WhatsApp (HU-33); nulo si no se ha enviado. */
    public Date getAvisoWa1() { return avisoWa1; }
    public void setAvisoWa1(Date avisoWa1) { this.avisoWa1 = avisoWa1; }
    public Date getExpiraApartado() { return expiraApartado; }
    public void setExpiraApartado(Date expiraApartado) { this.expiraApartado = expiraApartado; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public Consulta getConsulta() { return consulta; }
    public void setConsulta(Consulta consulta) { this.consulta = consulta; }
    public Date getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(Date fechaRegistro) { this.fechaRegistro = fechaRegistro; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof Cita && id != null && id.equals(((Cita) o).id);
    }
}
