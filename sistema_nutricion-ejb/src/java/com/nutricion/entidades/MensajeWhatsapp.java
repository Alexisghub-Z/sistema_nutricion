package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.*;

/** Un mensaje de una conversación de WhatsApp. */
@Entity
@Table(name = "mensajes_whatsapp",
        indexes = @Index(name = "idx_msg_wa_conversacion", columnList = "conversacion_id, fecha"))
@NamedQueries({
    @NamedQuery(name = "MensajeWhatsapp.ultimos",
            query = "SELECT m FROM MensajeWhatsapp m WHERE m.conversacion = :conversacion ORDER BY m.fecha DESC, m.id DESC"),
    @NamedQuery(name = "MensajeWhatsapp.porWaId",
            query = "SELECT COUNT(m) FROM MensajeWhatsapp m WHERE m.waMessageId = :waId")
})
public class MensajeWhatsapp implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "conversacion_id", nullable = false)
    private ConversacionWhatsapp conversacion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DireccionMensaje direccion;

    @Column(nullable = false, length = 4096)
    private String texto;

    /** Identificador de WhatsApp; evita procesar dos veces un mensaje que Meta reenvía. */
    @Column(name = "wa_message_id", unique = true, length = 160)
    private String waMessageId;

    /** true cuando lo escribió el asistente, no una persona. */
    @Column(nullable = false)
    private boolean automatico;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(nullable = false)
    private Date fecha;

    @PrePersist
    void alCrear() {
        if (fecha == null) {
            fecha = new Date();
        }
    }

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
    public Date getFecha() { return fecha; }
    public void setFecha(Date fecha) { this.fecha = fecha; }

    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof MensajeWhatsapp && id != null && id.equals(((MensajeWhatsapp) o).id);
    }
}
