package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.*;

/** Hilo de WhatsApp entre una persona y el consultorio. Hay uno por teléfono y consultorio. */
@Entity
@Table(name = "conversaciones_whatsapp",
        uniqueConstraints = @UniqueConstraint(name = "uq_conv_wa_consultorio_tel", columnNames = {"consultorio_id", "telefono"}),
        indexes = @Index(name = "idx_conv_wa_estado_espera", columnList = "consultorio_id, estado, fecha_ultimo_entrante"))
@NamedQueries({
    @NamedQuery(name = "ConversacionWhatsapp.porTelefono",
            query = "SELECT c FROM ConversacionWhatsapp c WHERE c.consultorio = :consultorio AND c.telefono = :telefono"),
    @NamedQuery(name = "ConversacionWhatsapp.pendientes",
            query = "SELECT c FROM ConversacionWhatsapp c WHERE c.consultorio = :consultorio "
                    + "AND c.estado = com.nutricion.entidades.EstadoConversacion.REQUIERE_HUMANO "
                    + "ORDER BY c.fechaUltimoEntrante, c.id"),
    @NamedQuery(name = "ConversacionWhatsapp.contarPendientes",
            query = "SELECT COUNT(c) FROM ConversacionWhatsapp c WHERE c.consultorio = :consultorio "
                    + "AND c.estado = com.nutricion.entidades.EstadoConversacion.REQUIERE_HUMANO")
})
public class ConversacionWhatsapp implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "consultorio_id", nullable = false)
    private Consultorio consultorio;

    /** Paciente con ese teléfono, si ya está registrado. */
    @ManyToOne
    @JoinColumn(name = "paciente_id")
    private Paciente paciente;

    /** Solo dígitos, con código de país, como lo entrega WhatsApp. */
    @Column(nullable = false, length = 20)
    private String telefono;

    @Column(name = "nombre_contacto", length = 120)
    private String nombreContacto;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoConversacion estado = EstadoConversacion.BOT;

    @Enumerated(EnumType.STRING)
    @Column(name = "motivo_derivacion", length = 20)
    private MotivoDerivacion motivoDerivacion;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "derivada_en")
    private Date derivadaEn;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_ultimo_entrante", nullable = false)
    private Date fechaUltimoEntrante;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_ultimo_saliente")
    private Date fechaUltimoSaliente;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_creacion", nullable = false)
    private Date fechaCreacion;

    @PrePersist
    void alCrear() {
        Date ahora = new Date();
        if (fechaCreacion == null) {
            fechaCreacion = ahora;
        }
        if (fechaUltimoEntrante == null) {
            fechaUltimoEntrante = ahora;
        }
    }

    /** Nombre para mostrar: el del paciente, el del perfil de WhatsApp o el teléfono. */
    public String getNombreMostrado() {
        if (paciente != null) {
            return paciente.getNombre();
        }
        return nombreContacto != null && !nombreContacto.trim().isEmpty() ? nombreContacto : "+" + telefono;
    }

    public Long getId() { return id; }
    public Consultorio getConsultorio() { return consultorio; }
    public void setConsultorio(Consultorio consultorio) { this.consultorio = consultorio; }
    public Paciente getPaciente() { return paciente; }
    public void setPaciente(Paciente paciente) { this.paciente = paciente; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public String getNombreContacto() { return nombreContacto; }
    public void setNombreContacto(String nombreContacto) { this.nombreContacto = nombreContacto; }
    public EstadoConversacion getEstado() { return estado; }
    public void setEstado(EstadoConversacion estado) { this.estado = estado; }
    public MotivoDerivacion getMotivoDerivacion() { return motivoDerivacion; }
    public void setMotivoDerivacion(MotivoDerivacion motivoDerivacion) { this.motivoDerivacion = motivoDerivacion; }
    public Date getDerivadaEn() { return derivadaEn; }
    public void setDerivadaEn(Date derivadaEn) { this.derivadaEn = derivadaEn; }
    public Date getFechaUltimoEntrante() { return fechaUltimoEntrante; }
    public void setFechaUltimoEntrante(Date fechaUltimoEntrante) { this.fechaUltimoEntrante = fechaUltimoEntrante; }
    public Date getFechaUltimoSaliente() { return fechaUltimoSaliente; }
    public void setFechaUltimoSaliente(Date fechaUltimoSaliente) { this.fechaUltimoSaliente = fechaUltimoSaliente; }
    public Date getFechaCreacion() { return fechaCreacion; }

    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof ConversacionWhatsapp && id != null && id.equals(((ConversacionWhatsapp) o).id);
    }
}
