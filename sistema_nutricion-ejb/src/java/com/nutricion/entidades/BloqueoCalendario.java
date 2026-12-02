package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.*;

/**
 * Intervalo en que el consultorio no atiende (vacaciones, junta, etc.). La agenda no ofrece horarios
 * que se traslapen con un bloqueo.
 */
@Entity
// Índice para buscar rápido los bloqueos de un consultorio por rango de fechas.
@Table(name = "bloqueos_calendario", indexes = @Index(
        name = "idx_bloqueos_consultorio_fecha", columnList = "consultorio_id, inicio, fin"))
public class BloqueoCalendario implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Consultorio al que pertenece el bloqueo.
    @ManyToOne(optional = false)
    @JoinColumn(name = "consultorio_id", nullable = false)
    private Consultorio consultorio;

    // Inicio del bloqueo (fecha y hora).
    @Temporal(TemporalType.TIMESTAMP)
    @Column(nullable = false)
    private Date inicio;

    // Fin del bloqueo (fecha y hora).
    @Temporal(TemporalType.TIMESTAMP)
    @Column(nullable = false)
    private Date fin;

    // Constructor vacío exigido por JPA.
    protected BloqueoCalendario() {
    }

    public BloqueoCalendario(Consultorio consultorio, Date inicio, Date fin) {
        this.consultorio = consultorio;
        this.inicio = inicio;
        this.fin = fin;
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Date getInicio() { return inicio; }
    public Date getFin() { return fin; }

    /**
     * Indica si el bloqueo se traslapa con el rango [desde, hasta). Hay traslape cuando el bloqueo empieza
     * antes de que termine el rango y termina después de que empieza.
     */
    public boolean coincide(Date desde, Date hasta) {
        return inicio.before(hasta) && fin.after(desde);
    }
}
