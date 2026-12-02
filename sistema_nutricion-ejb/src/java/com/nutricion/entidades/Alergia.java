package com.nutricion.entidades;

import java.io.Serializable;
import javax.persistence.*;

/**
 * Catálogo de alergias e intolerancias alimentarias (HU-07). Cada paciente se relaciona con varias
 * entradas de este catálogo (relación muchos a muchos definida en Paciente).
 */
@Entity
@Table(name = "alergias")
@NamedQueries({
    // Consultas con nombre (JPQL): se validan al arrancar y los servicios las invocan por su nombre.
    @NamedQuery(name = "Alergia.todas", query = "SELECT a FROM Alergia a ORDER BY a.tipo, a.nombre"),
    @NamedQuery(name = "Alergia.porNombre", query = "SELECT a FROM Alergia a WHERE LOWER(a.nombre) = :nombre"),
    @NamedQuery(name = "Alergia.contar", query = "SELECT COUNT(a) FROM Alergia a")
})
public class Alergia implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // El nombre es único para que el catálogo no tenga entradas repetidas.
    @Column(nullable = false, unique = true, length = 100)
    private String nombre;

    // Se guarda como texto (STRING) y no como número: así el dato sigue siendo correcto aunque cambie el
    // orden del enum. Por omisión es alergia.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TipoAlergia tipo = TipoAlergia.ALERGIA;

    // Grupo de alimentos afectado (por ejemplo lácteos); opcional.
    @Column(name = "grupo_alimento", length = 100)
    private String grupoAlimento;

    public Alergia() {
    }

    public Alergia(String nombre, TipoAlergia tipo, String grupoAlimento) {
        this.nombre = nombre;
        this.tipo = tipo;
        this.grupoAlimento = grupoAlimento;
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public TipoAlergia getTipo() { return tipo; }
    public void setTipo(TipoAlergia tipo) { this.tipo = tipo; }
    public String getGrupoAlimento() { return grupoAlimento; }
    public void setGrupoAlimento(String grupoAlimento) { this.grupoAlimento = grupoAlimento; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof Alergia && id != null && id.equals(((Alergia) o).id);
    }

    // Muestra el nombre, útil en listas desplegables y mensajes.
    @Override
    public String toString() { return nombre; }
}
