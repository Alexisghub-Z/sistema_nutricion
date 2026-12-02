package com.nutricion.entidades;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.persistence.*;

/**
 * Horario de atención de un día de la semana con uno o varios bloques (HU-15).
 * Un día sin bloques no es laboral.
 */
@Entity
// Restricción única: un consultorio tiene a lo sumo un registro por día de la semana.
@Table(name = "horarios_laborales", uniqueConstraints = @UniqueConstraint(columnNames = {"consultorio_id", "dia_semana"}))
@NamedQueries({
    // Consultas con nombre (JPQL): se validan al arrancar y los servicios las invocan por su nombre.
    @NamedQuery(name = "HorarioLaboral.todos", query = "SELECT h FROM HorarioLaboral h WHERE h.consultorio = :consultorio ORDER BY h.diaSemana"),
    @NamedQuery(name = "HorarioLaboral.porDia", query = "SELECT h FROM HorarioLaboral h WHERE h.consultorio = :consultorio AND h.diaSemana = :dia")
})
public class HorarioLaboral implements Serializable {

    private static final long serialVersionUID = 1L;
    // Nombres de los días; el índice 0 corresponde a Lunes (día 1).
    private static final String[] NOMBRES = {"Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo"};

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Consultorio al que pertenece este horario.
    @ManyToOne
    @JoinColumn(name = "consultorio_id")
    private Consultorio consultorio;

    /** 1 = Lunes ... 7 = Domingo (ISO-8601). */
    @Column(name = "dia_semana", nullable = false)
    private int diaSemana;

    /** Bloques de atención del día, ordenados por hora de inicio. */
    // @ElementCollection: lista de objetos embebidos guardada en la tabla bloques_horario. EAGER porque la
    // agenda siempre necesita los bloques al leer el horario.
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "bloques_horario", joinColumns = @JoinColumn(name = "horario_id"))
    @OrderBy("inicio")
    private List<BloqueHorario> bloques = new ArrayList<>();

    /*
     * Columnas del esquema anterior (un bloque y, después, un segundo bloque opcional).
     * Se leen solo cuando el día todavía no tiene filas en bloques_horario; al guardar,
     * hora_inicio y hora_fin conservan el primer y el último límite del día.
     */
    @Column(name = "hora_inicio", nullable = false, length = 5)
    private String horaInicio = "09:00";

    @Column(name = "hora_fin", nullable = false, length = 5)
    private String horaFin = "19:00";

    @Column(name = "hora_inicio2", length = 5)
    private String horaInicio2;

    @Column(name = "hora_fin2", length = 5)
    private String horaFin2;

    // Indica si el día es laboral.
    @Column(nullable = false)
    private boolean activo = true;

    // Constructor vacío requerido por JPA y constructor de conveniencia con un solo bloque.
    public HorarioLaboral() {
    }

    public HorarioLaboral(int diaSemana, String horaInicio, String horaFin, boolean activo) {
        this.diaSemana = diaSemana;
        this.horaInicio = horaInicio;
        this.horaFin = horaFin;
        this.activo = activo;
    }

    // Nombre del día en español; protege contra valores fuera de 1 a 7.
    public String getNombreDia() {
        return diaSemana >= 1 && diaSemana <= 7 ? NOMBRES[diaSemana - 1] : "Día " + diaSemana;
    }

    /**
     * Bloques con los que trabaja la agenda. Los días guardados con el esquema anterior
     * se interpretan a partir de sus columnas de hora sin modificar la base.
     */
    public List<BloqueHorario> getBloquesVigentes() {
        // Día no laboral: sin bloques.
        if (!activo) {
            return Collections.emptyList();
        }
        // Esquema nuevo: se devuelven los bloques guardados, en lista no modificable para que nadie los altere
        // por fuera.
        if (!bloques.isEmpty()) {
            return Collections.unmodifiableList(bloques);
        }
        // Esquema anterior: se arman los bloques a partir de las columnas viejas, sin tocar la base.
        List<BloqueHorario> anteriores = new ArrayList<>(2);
        if (horaInicio != null && horaFin != null) {
            anteriores.add(new BloqueHorario(horaInicio, horaFin));
        }
        if (horaInicio2 != null && !horaInicio2.trim().isEmpty() && horaFin2 != null && !horaFin2.trim().isEmpty()) {
            anteriores.add(new BloqueHorario(horaInicio2.trim(), horaFin2.trim()));
        }
        return anteriores;
    }

    /** Sustituye los bloques del día; un día sin bloques queda como no laboral. */
    public void reemplazarBloques(List<BloqueHorario> nuevos) {
        // Se copian los bloques para no compartir instancias con quien llamó.
        bloques.clear();
        for (BloqueHorario b : nuevos) {
            bloques.add(new BloqueHorario(b.getInicio(), b.getFin()));
        }
        // Se mantienen sincronizadas las columnas antiguas: primer inicio y último fin del día; el segundo
        // bloque viejo se limpia.
        activo = !bloques.isEmpty();
        if (activo) {
            horaInicio = bloques.get(0).getInicio();
            horaFin = bloques.get(bloques.size() - 1).getFin();
        }
        horaInicio2 = null;
        horaFin2 = null;
    }

    /** Texto legible de los bloques, por ejemplo «09:00–11:00, 13:00–14:00 y 16:00–18:00». */
    public String getDescripcionBloques() {
        List<BloqueHorario> vigentes = getBloquesVigentes();
        if (vigentes.isEmpty()) {
            return "sin atención";
        }
        StringBuilder texto = new StringBuilder();
        for (int i = 0; i < vigentes.size(); i++) {
            if (i > 0) {
                texto.append(i == vigentes.size() - 1 ? " y " : ", ");
            }
            texto.append(vigentes.get(i));
        }
        return texto.toString();
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public void setConsultorio(Consultorio consultorio) { this.consultorio = consultorio; }
    public int getDiaSemana() { return diaSemana; }
    public void setDiaSemana(int diaSemana) { this.diaSemana = diaSemana; }
    public String getHoraInicio() { return horaInicio; }
    public void setHoraInicio(String horaInicio) { this.horaInicio = horaInicio; }
    public String getHoraFin() { return horaFin; }
    public void setHoraFin(String horaFin) { this.horaFin = horaFin; }
    public String getHoraInicio2() { return horaInicio2; }
    public void setHoraInicio2(String horaInicio2) { this.horaInicio2 = horaInicio2; }
    public String getHoraFin2() { return horaFin2; }
    public void setHoraFin2(String horaFin2) { this.horaFin2 = horaFin2; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof HorarioLaboral && id != null && id.equals(((HorarioLaboral) o).id);
    }
}
