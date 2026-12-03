package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.*;

/** Hilo de WhatsApp entre una persona y el consultorio. Hay uno por teléfono y consultorio. */
@Entity
// La restricción única garantiza un solo hilo por consultorio y teléfono; el índice acelera la bandeja
// de conversaciones que esperan a una persona, ordenadas por antigüedad.
@Table(name = "conversaciones_whatsapp",
        uniqueConstraints = @UniqueConstraint(name = "uq_conv_wa_consultorio_tel", columnNames = {"consultorio_id", "telefono"}),
        indexes = @Index(name = "idx_conv_wa_estado_espera", columnList = "consultorio_id, estado, fecha_ultimo_entrante"))
@NamedQueries({
    // Consultas con nombre (JPQL): se validan al arrancar y los servicios las invocan por su nombre.
    @NamedQuery(name = "ConversacionWhatsapp.porTelefono",
            query = "SELECT c FROM ConversacionWhatsapp c WHERE c.consultorio = :consultorio AND c.telefono = :telefono"),
    @NamedQuery(name = "ConversacionWhatsapp.pendientes",
            query = "SELECT c FROM ConversacionWhatsapp c WHERE c.consultorio = :consultorio "
                    + "AND c.estado = com.nutricion.entidades.EstadoConversacion.REQUIERE_HUMANO "
                    + "ORDER BY c.fechaUltimoEntrante, c.id"),
    @NamedQuery(name = "ConversacionWhatsapp.dePaciente",
            query = "SELECT c FROM ConversacionWhatsapp c WHERE c.paciente = :paciente ORDER BY c.fechaUltimoEntrante DESC"),
    @NamedQuery(name = "ConversacionWhatsapp.contarPendientes",
            query = "SELECT COUNT(c) FROM ConversacionWhatsapp c WHERE c.consultorio = :consultorio "
                    + "AND c.estado = com.nutricion.entidades.EstadoConversacion.REQUIERE_HUMANO")
})
public class ConversacionWhatsapp implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Consultorio que recibe los mensajes (obligatorio).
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

    // Nombre del perfil de WhatsApp de la persona, si lo envió.
    @Column(name = "nombre_contacto", length = 120)
    private String nombreContacto;

    // Quién atiende ahora: empieza con el asistente automático (BOT).
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EstadoConversacion estado = EstadoConversacion.BOT;

    // Por qué el asistente pasó la conversación a una persona, y cuándo (derivadaEn).
    @Enumerated(EnumType.STRING)
    @Column(name = "motivo_derivacion", length = 20)
    private MotivoDerivacion motivoDerivacion;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "derivada_en")
    private Date derivadaEn;

    // Último mensaje recibido del paciente; sirve para ordenar la bandeja por tiempo de espera.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_ultimo_entrante", nullable = false)
    private Date fechaUltimoEntrante;

    // Último mensaje enviado por el consultorio.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_ultimo_saliente")
    private Date fechaUltimoSaliente;

    // Cuándo se abrió la conversación; se asigna en alCrear() al insertar el registro.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_creacion", nullable = false)
    private Date fechaCreacion;

    // HU-30 a HU-34: paso del flujo de cita en curso. NINGUNA (o nulo) = el asistente responde normalmente.
    @Enumerated(EnumType.STRING)
    @Column(name = "etapa_cita", length = 30)
    private EtapaWa etapa;

    // Cita que el flujo está apartando, confirmando o reagendando.
    @Column(name = "cita_en_curso")
    private Long citaEnCurso;

    // Opciones numeradas que se le ofrecieron (instantes en milisegundos, separados por comas).
    @Column(name = "opciones_cita", length = 500)
    private String opcionesCita;

    // Hasta cuándo sigue vigente el paso; después el paciente vuelve a la conversación normal.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "expira_etapa")
    private Date expiraEtapa;

    // @PrePersist: antes del primer INSERT pone la fecha de creación y, si falta, la del último mensaje
    // entrante.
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

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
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
    public EtapaWa getEtapa() { return etapa; }
    public void setEtapa(EtapaWa etapa) { this.etapa = etapa; }
    public Long getCitaEnCurso() { return citaEnCurso; }
    public void setCitaEnCurso(Long citaEnCurso) { this.citaEnCurso = citaEnCurso; }
    public String getOpcionesCita() { return opcionesCita; }
    public void setOpcionesCita(String opcionesCita) { this.opcionesCita = opcionesCita; }
    public Date getExpiraEtapa() { return expiraEtapa; }
    public void setExpiraEtapa(Date expiraEtapa) { this.expiraEtapa = expiraEtapa; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof ConversacionWhatsapp && id != null && id.equals(((ConversacionWhatsapp) o).id);
    }
}
