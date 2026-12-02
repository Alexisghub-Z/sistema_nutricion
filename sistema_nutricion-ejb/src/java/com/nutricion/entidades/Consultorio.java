package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.*;

/**
 * Consultorio (clínica) que usa el sistema. Es la raíz del aislamiento multiconsultorio: pacientes,
 * usuarios, citas y configuración pertenecen a un consultorio y nunca se mezclan con los de otro.
 */
@Entity
@Table(name = "consultorios")
@NamedQueries({
    // Consultas con nombre (JPQL): se validan al arrancar y los servicios las invocan por su nombre.
    @NamedQuery(name = "Consultorio.todos", query = "SELECT c FROM Consultorio c ORDER BY c.nombre"),
    @NamedQuery(name = "Consultorio.porSlug", query = "SELECT c FROM Consultorio c WHERE c.slug = :slug"),
    @NamedQuery(name = "Consultorio.contar", query = "SELECT COUNT(c) FROM Consultorio c")
})
public class Consultorio implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Datos de contacto públicos del consultorio; se muestran en el portal.
    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 20)
    private String telefono;

    @Column(length = 120)
    private String email;

    @Column(length = 300)
    private String direccion;

    // Identificador corto y único usado en la URL del portal público (por ejemplo /portal/mi-consultorio).
    @Column(nullable = false, unique = true, length = 60)
    private String slug;

    // Permite desactivar un consultorio sin borrar su información.
    @Column(nullable = false)
    private boolean activo = true;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_registro", nullable = false)
    private Date fechaRegistro;

    // @PrePersist: asigna la fecha de registro justo antes del primer INSERT.
    @PrePersist
    void alCrear() {
        if (fechaRegistro == null) {
            fechaRegistro = new Date();
        }
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getDireccion() { return direccion; }
    public void setDireccion(String direccion) { this.direccion = direccion; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public Date getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(Date fechaRegistro) { this.fechaRegistro = fechaRegistro; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof Consultorio && id != null && id.equals(((Consultorio) o).id);
    }
}
