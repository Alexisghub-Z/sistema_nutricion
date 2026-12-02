package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.*;

/** Publicación de un aviso dentro de NutriVida. */
@Entity
// Restricción única cita + tipo: una cita no puede tener dos recordatorios del mismo tipo, aunque el
// proceso que los programa se ejecute varias veces.
@Table(name = "recordatorios",
        uniqueConstraints = @UniqueConstraint(name = "uq_recordatorios_cita_tipo", columnNames = {"cita_id", "tipo"}))
public class Recordatorio implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Cita a la que se refiere el aviso (obligatoria).
    @ManyToOne(optional = false)
    @JoinColumn(name = "cita_id", nullable = false)
    private Cita cita;

    // Destinatario del aviso; por ahora solo el nutriólogo.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoRecordatorio tipo = TipoRecordatorio.NUTRIOLOGO;

    // Momento en que debe mostrarse el aviso.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "programado_para", nullable = false)
    private Date programadoPara;

    // Constructor vacío exigido por JPA.
    protected Recordatorio() {
    }

    public Recordatorio(Cita cita, Date programadoPara) {
        this.cita = cita;
        this.programadoPara = programadoPara;
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Cita getCita() { return cita; }
    public Date getProgramadoPara() { return programadoPara; }
    public void setProgramadoPara(Date programadoPara) { this.programadoPara = programadoPara; }
}
