package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.*;

/** Un mensaje de una conversación de WhatsApp. */
@Entity
// Índice para leer rápido los mensajes de una conversación en orden de fecha.
@Table(name = "mensajes_whatsapp",
        indexes = @Index(name = "idx_msg_wa_conversacion", columnList = "conversacion_id, fecha"))
@NamedQueries({
    // Consultas con nombre (JPQL): se validan al arrancar y los servicios las invocan por su nombre.
    @NamedQuery(name = "MensajeWhatsapp.ultimos",
            query = "SELECT m FROM MensajeWhatsapp m WHERE m.conversacion = :conversacion ORDER BY m.fecha DESC, m.id DESC"),
    // porWaId cuenta mensajes con ese identificador de WhatsApp: si ya existe, el mensaje es un reenvío y
    // se ignora.
    @NamedQuery(name = "MensajeWhatsapp.porWaId",
            query = "SELECT COUNT(m) FROM MensajeWhatsapp m WHERE m.waMessageId = :waId")
})
public class MensajeWhatsapp implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Conversación a la que pertenece el mensaje (obligatoria).
    @ManyToOne(optional = false)
    @JoinColumn(name = "conversacion_id", nullable = false)
    private ConversacionWhatsapp conversacion;

    // Entrante (del paciente) o saliente (del consultorio).
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DireccionMensaje direccion;

    // Contenido del mensaje; 4096 es el máximo que admite WhatsApp para texto.
    @Column(nullable = false, length = 4096)
    private String texto;

    /** Identificador de WhatsApp; evita procesar dos veces un mensaje que Meta reenvía. */
    @Column(name = "wa_message_id", unique = true, length = 160)
    private String waMessageId;

    /** true cuando lo escribió el asistente, no una persona. */
    @Column(nullable = false)
    private boolean automatico;

    /**
     * true cuando el asistente redactó la respuesta pero el proveedor (Meta o Twilio) no la entregó, por ejemplo
     * porque se agotó el saldo de prueba. Solo ocurre en modo demostración; en los mensajes anteriores la columna
     * queda en null o 0, que significa entregado.
     */
    @Column(name = "no_entregado")
    private Boolean noEntregado;

    // Momento del mensaje; se asigna al guardar si no venía.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(nullable = false)
    private Date fecha;

    // @PrePersist: asigna la fecha justo antes del INSERT.
    @PrePersist
    void alCrear() {
        if (fecha == null) {
            fecha = new Date();
        }
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Long getId() { return id; }
    public ConversacionWhatsapp getConversacion() { return conversacion; }
    public void setConversacion(ConversacionWhatsapp conversacion) { this.conversacion = conversacion; }
    public DireccionMensaje getDireccion() { return direccion; }
    public void setDireccion(DireccionMensaje direccion) { this.direccion = direccion; }
    public String getTexto() { return texto; }
    public void setTexto(String texto) { this.texto = texto; }
    public String getWaMessageId() { return waMessageId; }
    public void setWaMessageId(String waMessageId) { this.waMessageId = waMessageId; }
    public boolean isAutomatico() { return automatico; }
    public void setAutomatico(boolean automatico) { this.automatico = automatico; }
    public boolean isNoEntregado() { return Boolean.TRUE.equals(noEntregado); }
    public void setNoEntregado(Boolean noEntregado) { this.noEntregado = noEntregado; }
    public Date getFecha() { return fecha; }
    public void setFecha(Date fecha) { this.fecha = fecha; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof MensajeWhatsapp && id != null && id.equals(((MensajeWhatsapp) o).id);
    }
}
