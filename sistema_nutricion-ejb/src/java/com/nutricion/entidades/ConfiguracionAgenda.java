package com.nutricion.entidades;

import java.io.Serializable;
import javax.persistence.*;

/**
 * Parámetros de la agenda de un consultorio: duración de la consulta, anticipación mínima para
 * reservar, tiempo de retención de un apartado, recordatorio al nutriólogo y días para considerar
 * activo a un paciente.
 */
@Entity
@Table(name = "configuracion_agenda")
public class ConfiguracionAgenda implements Serializable {

    private static final long serialVersionUID = 1L;
    // Límites permitidos (en minutos) para el recordatorio al nutriólogo: de 5 minutos a 24 horas.
    public static final int MIN_RECORDATORIO = 5;
    public static final int MAX_RECORDATORIO = 1440;
    // Valor que se usa si el consultorio nunca configuró el recordatorio.
    private static final int RECORDATORIO_PREDETERMINADO = 30;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Un consultorio tiene una sola configuración (unique = true en la llave foránea).
    @ManyToOne
    @JoinColumn(name = "consultorio_id", unique = true)
    private Consultorio consultorio;

    // Duración de cada consulta en minutos.
    @Column(name = "duracion_consulta_min", nullable = false)
    private int duracionConsultaMin = 60;

    // Horas mínimas de anticipación para reservar; evita citas para dentro de unos minutos.
    @Column(name = "anticipacion_minima_horas", nullable = false)
    private int anticipacionMinimaHoras = 2;

    // Integer (admite nulo) para distinguir el consultorio que no lo ha configurado; el getter devuelve
    // entonces el valor predeterminado.
    @Column(name = "minutos_recordatorio_nutriologo")
    private Integer minutosRecordatorioNutriologo;

    // Minutos que una cita apartada retiene el horario antes de liberarse.
    @Column(name = "minutos_expiracion_apartado", nullable = false)
    private int minutosExpiracionApartado = 15;

    // Días sin consulta tras los cuales un paciente deja de contarse como activo.
    @Column(name = "dias_paciente_activo", nullable = false)
    private int diasPacienteActivo = 60;

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public void setConsultorio(Consultorio consultorio) { this.consultorio = consultorio; }
    public int getDuracionConsultaMin() { return duracionConsultaMin; }
    public void setDuracionConsultaMin(int duracionConsultaMin) { this.duracionConsultaMin = duracionConsultaMin; }
    public int getAnticipacionMinimaHoras() { return anticipacionMinimaHoras; }
    public void setAnticipacionMinimaHoras(int anticipacionMinimaHoras) { this.anticipacionMinimaHoras = anticipacionMinimaHoras; }
    // Getter con regla: si no hay valor guardado, devuelve el predeterminado de 30 minutos.
    public int getMinutosRecordatorioNutriologo() {
        return minutosRecordatorioNutriologo == null ? RECORDATORIO_PREDETERMINADO : minutosRecordatorioNutriologo;
    }
    public void setMinutosRecordatorioNutriologo(int minutos) { this.minutosRecordatorioNutriologo = minutos; }
    public int getMinutosExpiracionApartado() { return minutosExpiracionApartado; }
    public void setMinutosExpiracionApartado(int minutosExpiracionApartado) { this.minutosExpiracionApartado = minutosExpiracionApartado; }
    public int getDiasPacienteActivo() { return diasPacienteActivo; }
    public void setDiasPacienteActivo(int diasPacienteActivo) { this.diasPacienteActivo = diasPacienteActivo; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof ConfiguracionAgenda && id != null && id.equals(((ConfiguracionAgenda) o).id);
    }
}
