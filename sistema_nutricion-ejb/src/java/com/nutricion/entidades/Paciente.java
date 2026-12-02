package com.nutricion.entidades;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import javax.persistence.*;

/**
 * Paciente del consultorio: datos de contacto, antecedentes clínicos (HU-06), alergias (HU-07) y
 * relaciones con sus citas, consultas y planes de tratamiento. Es la entidad central del expediente.
 */
@Entity
// Restricciones únicas por consultorio: en un mismo consultorio no se repiten correo ni teléfono, pero
// dos consultorios distintos sí pueden tener al mismo paciente registrado.
@Table(name = "pacientes", uniqueConstraints = {
    @UniqueConstraint(name = "uq_pacientes_consultorio_email", columnNames = {"consultorio_id", "email"}),
    @UniqueConstraint(name = "uq_pacientes_consultorio_tel", columnNames = {"consultorio_id", "telefono"})
})
@NamedQueries({
    // Consultas con nombre (JPQL): se validan al arrancar y los servicios las invocan por su nombre.
    @NamedQuery(name = "Paciente.todos", query = "SELECT p FROM Paciente p ORDER BY p.nombre"),
    @NamedQuery(name = "Paciente.porConsultorio", query = "SELECT p FROM Paciente p WHERE p.consultorio = :consultorio ORDER BY p.nombre"),
    // Las búsquedas usan LIKE sobre nombre, correo y teléfono; el texto llega en minúsculas y con
    // comodines desde el servicio.
    @NamedQuery(name = "Paciente.buscar", query = "SELECT p FROM Paciente p WHERE LOWER(p.nombre) LIKE :texto OR LOWER(p.email) LIKE :texto OR p.telefono LIKE :texto ORDER BY p.nombre"),
    @NamedQuery(name = "Paciente.buscarPorConsultorio", query = "SELECT p FROM Paciente p WHERE p.consultorio = :consultorio AND (LOWER(p.nombre) LIKE :texto OR LOWER(p.email) LIKE :texto OR p.telefono LIKE :texto) ORDER BY p.nombre"),
    @NamedQuery(name = "Paciente.porEmail", query = "SELECT p FROM Paciente p WHERE p.consultorio = :consultorio AND p.email = :email"),
    @NamedQuery(name = "Paciente.porTelefono", query = "SELECT p FROM Paciente p WHERE p.consultorio = :consultorio AND p.telefono = :telefono"),
    @NamedQuery(name = "Paciente.porCodigoAcceso", query = "SELECT p FROM Paciente p WHERE p.codigoAcceso = :codigo"),
    @NamedQuery(name = "Paciente.contar", query = "SELECT COUNT(p) FROM Paciente p"),
    @NamedQuery(name = "Paciente.contarPorConsultorio", query = "SELECT COUNT(p) FROM Paciente p WHERE p.consultorio = :consultorio")
})
public class Paciente implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Nombre, correo, teléfono y fecha de nacimiento son obligatorios (nullable = false).
    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(nullable = false, length = 120)
    private String email;

    @Column(nullable = false, length = 20)
    private String telefono;

    @Temporal(TemporalType.DATE)
    @Column(name = "fecha_nacimiento", nullable = false)
    private Date fechaNacimiento;

    // Sexo biológico; lo usan las fórmulas de gasto energético.
    @Enumerated(EnumType.STRING)
    @Column(length = 15)
    private Sexo sexo;

    /** Riesgo clínico: nunca proponerlos. */
    // Cuatro niveles de restricción alimentaria, de mayor a menor gravedad: alergias, intolerancias,
    // preferencias y disgustos.
    @Column(length = 1000)
    private String alergias;

    /** Causan malestar (lactosa, gluten...). */
    @Column(length = 1000)
    private String intolerancias;

    /** Decisión personal (vegetariano, sin cerdo...). */
    @Column(length = 1000)
    private String preferencias;

    /** Simplemente no le gustan. */
    @Column(length = 1000)
    private String disgustos;

    // ---- Antecedentes clínicos (HU-06) ----
    // Motivo principal por el que el paciente busca atención.
    @Column(name = "motivo_principal", length = 500)
    private String motivoPrincipal;

    @Lob
    @Column(name = "antecedentes_familiares")
    private String antecedentesFamiliares;

    @Lob
    @Column(name = "antecedentes_patologicos")
    private String antecedentesPatologicos;

    @Lob
    @Column(name = "antecedentes_no_patologicos")
    private String antecedentesNoPatologicos;

    @Lob
    @Column(name = "medicamentos_actuales")
    private String medicamentosActuales;

    // ---- Alergias estructuradas (HU-07) ----
    // Relación muchos a muchos con el catálogo de alergias mediante la tabla intermedia paciente_alergias.
    // LAZY: solo se carga cuando se consulta.
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "paciente_alergias",
            joinColumns = @JoinColumn(name = "paciente_id"),
            inverseJoinColumns = @JoinColumn(name = "alergia_id"))
    @OrderBy("nombre ASC")
    private List<Alergia> alergiasCatalogo = new ArrayList<>();

    // Alergias que no están en el catálogo, en texto libre.
    @Lob
    @Column(name = "alergias_otras")
    private String alergiasOtras;

    // Fecha de alta del paciente; se asigna automáticamente.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_registro", nullable = false)
    private Date fechaRegistro;

    // Consultorio al que pertenece. EAGER porque casi todas las operaciones validan el consultorio del
    // paciente.
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "consultorio_id")
    private Consultorio consultorio;

    // Código único y aleatorio con el que el paciente entra al portal sin contraseña.
    @Column(name = "codigo_acceso", unique = true, length = 12)
    private String codigoAcceso;

    // Relaciones uno a muchos (lado inverso, mappedBy). CascadeType.REMOVE y orphanRemoval: al borrar al
    // paciente se borran también sus citas y consultas, para no dejar registros huérfanos.
    @OneToMany(mappedBy = "paciente", cascade = CascadeType.REMOVE, orphanRemoval = true)
    @OrderBy("fechaHora DESC")
    private List<Cita> citas = new ArrayList<>();

    @OneToMany(mappedBy = "paciente", cascade = CascadeType.REMOVE, orphanRemoval = true)
    @OrderBy("fecha DESC, id DESC")
    private List<Consulta> consultas = new ArrayList<>();

    // Los planes de tratamiento también se eliminan junto con el paciente.
    @OneToMany(mappedBy = "paciente", cascade = CascadeType.REMOVE)
    private List<PlanTratamiento> planesTratamiento = new ArrayList<>();

    // @PrePersist: asigna la fecha de registro justo antes del primer INSERT.
    @PrePersist
    void alCrear() {
        if (fechaRegistro == null) {
            fechaRegistro = new Date();
        }
    }

    /** Edad en años cumplidos. */
    public int getEdad() {
        if (fechaNacimiento == null) {
            return 0;
        }
        // Convierte la fecha a LocalDate y usa Period para contar años completos, considerando si ya cumplió
        // años este año.
        java.time.LocalDate nac = new java.sql.Date(fechaNacimiento.getTime()).toLocalDate();
        return java.time.Period.between(nac, java.time.LocalDate.now()).getYears();
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public Date getFechaNacimiento() { return fechaNacimiento; }
    public void setFechaNacimiento(Date fechaNacimiento) { this.fechaNacimiento = fechaNacimiento; }
    public Sexo getSexo() { return sexo; }
    public void setSexo(Sexo sexo) { this.sexo = sexo; }
    public String getAlergias() { return alergias; }
    public void setAlergias(String alergias) { this.alergias = alergias; }
    public String getIntolerancias() { return intolerancias; }
    public void setIntolerancias(String intolerancias) { this.intolerancias = intolerancias; }
    public String getPreferencias() { return preferencias; }
    public void setPreferencias(String preferencias) { this.preferencias = preferencias; }
    public String getDisgustos() { return disgustos; }
    public void setDisgustos(String disgustos) { this.disgustos = disgustos; }
    public String getMotivoPrincipal() { return motivoPrincipal; }
    public void setMotivoPrincipal(String motivoPrincipal) { this.motivoPrincipal = motivoPrincipal; }
    public String getAntecedentesFamiliares() { return antecedentesFamiliares; }
    public void setAntecedentesFamiliares(String antecedentesFamiliares) { this.antecedentesFamiliares = antecedentesFamiliares; }
    public String getAntecedentesPatologicos() { return antecedentesPatologicos; }
    public void setAntecedentesPatologicos(String antecedentesPatologicos) { this.antecedentesPatologicos = antecedentesPatologicos; }
    public String getAntecedentesNoPatologicos() { return antecedentesNoPatologicos; }
    public void setAntecedentesNoPatologicos(String antecedentesNoPatologicos) { this.antecedentesNoPatologicos = antecedentesNoPatologicos; }
    public String getMedicamentosActuales() { return medicamentosActuales; }
    public void setMedicamentosActuales(String medicamentosActuales) { this.medicamentosActuales = medicamentosActuales; }
    public List<Alergia> getAlergiasCatalogo() { return alergiasCatalogo; }
    public void setAlergiasCatalogo(List<Alergia> alergiasCatalogo) { this.alergiasCatalogo = alergiasCatalogo; }
    public String getAlergiasOtras() { return alergiasOtras; }
    public void setAlergiasOtras(String alergiasOtras) { this.alergiasOtras = alergiasOtras; }
    // Última consulta: la lista viene ordenada por fecha descendente (@OrderBy), así que es la primera.
    public Consulta getUltimaConsulta() { return consultas == null || consultas.isEmpty() ? null : consultas.get(0); }
    public Date getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(Date fechaRegistro) { this.fechaRegistro = fechaRegistro; }
    public Consultorio getConsultorio() { return consultorio; }
    public void setConsultorio(Consultorio consultorio) { this.consultorio = consultorio; }
    public String getCodigoAcceso() { return codigoAcceso; }
    public void setCodigoAcceso(String codigoAcceso) { this.codigoAcceso = codigoAcceso; }
    public List<Cita> getCitas() { return citas; }
    public void setCitas(List<Cita> citas) { this.citas = citas; }
    public List<Consulta> getConsultas() { return consultas; }
    public void setConsultas(List<Consulta> consultas) { this.consultas = consultas; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof Paciente && id != null && id.equals(((Paciente) o).id);
    }

    // Muestra el nombre del paciente.
    @Override
    public String toString() { return nombre; }
}
