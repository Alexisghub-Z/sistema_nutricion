package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.*;

/**
 * Usuario del panel interno (administrador, nutriólogo o recepción). Incluye lo necesario para el
 * inicio de sesión seguro: contraseña con hash, bloqueo por intentos fallidos y recuperación de
 * contraseña.
 */
@Entity
@Table(name = "usuarios")
@NamedQueries({
    // Consultas con nombre (JPQL): se validan al arrancar y los servicios las invocan por su nombre.
    @NamedQuery(name = "Usuario.todos", query = "SELECT u FROM Usuario u ORDER BY u.nombre"),
    @NamedQuery(name = "Usuario.porEmail", query = "SELECT u FROM Usuario u WHERE u.email = :email"),
    @NamedQuery(name = "Usuario.porConsultorio", query = "SELECT u FROM Usuario u WHERE u.consultorio = :consultorio ORDER BY u.nombre"),
    @NamedQuery(name = "Usuario.contar", query = "SELECT COUNT(u) FROM Usuario u")
})
public class Usuario implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // El correo es el nombre de usuario, por eso es único.
    @Column(nullable = false, unique = true, length = 120)
    private String email;

    @Column(nullable = false, length = 120)
    private String nombre;

    // Nunca se guarda la contraseña en claro: solo su hash PBKDF2 con sal (ver Seguridad).
    @Column(name = "password_hash", nullable = false, length = 200)
    private String passwordHash;

    // Rol del usuario, guardado como texto.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Rol rol = Rol.ADMIN;

    // Consultorio en el que trabaja; EAGER porque se usa en cada petición para filtrar los datos.
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "consultorio_id")
    private Consultorio consultorio;

    // Un usuario desactivado no puede iniciar sesión, pero se conserva su historial.
    @Column(nullable = false)
    private boolean activo = true;

    // Protección contra fuerza bruta: se cuentan los intentos fallidos y, al superar el límite, la cuenta
    // queda bloqueada hasta bloqueadoHasta.
    @Column(name = "intentos_fallidos", nullable = false)
    private int intentosFallidos = 0;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "bloqueado_hasta")
    private Date bloqueadoHasta;

    // Fecha de alta; se asigna automáticamente.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_registro", nullable = false)
    private Date fechaRegistro;

    // Recuperación de contraseña: se guarda solo la huella SHA-256 del token enviado por correo (no el
    // token) y su fecha de vencimiento.
    @Column(name = "recuperacion_huella", length = 43, unique = true)
    private String recuperacionHuella;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "recuperacion_vence")
    private Date recuperacionVence;

    // Número que aumenta al cambiar la contraseña; permite invalidar sesiones o enlaces emitidos con la
    // credencial anterior.
    @Column(name = "revision_credencial")
    private Long revisionCredencial;

    // @PrePersist: asigna la fecha de registro antes del primer INSERT.
    @PrePersist
    void alCrear() {
        if (fechaRegistro == null) {
            fechaRegistro = new Date();
        }
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public Rol getRol() { return rol; }
    public void setRol(Rol rol) { this.rol = rol; }
    public Consultorio getConsultorio() { return consultorio; }
    public void setConsultorio(Consultorio consultorio) { this.consultorio = consultorio; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }
    public int getIntentosFallidos() { return intentosFallidos; }
    public void setIntentosFallidos(int intentosFallidos) { this.intentosFallidos = intentosFallidos; }
    public Date getBloqueadoHasta() { return bloqueadoHasta; }
    public void setBloqueadoHasta(Date bloqueadoHasta) { this.bloqueadoHasta = bloqueadoHasta; }
    // Está bloqueado si la fecha de desbloqueo todavía no llega.
    public boolean isBloqueadoAhora() { return bloqueadoHasta != null && bloqueadoHasta.after(new Date()); }
    public Date getFechaRegistro() { return fechaRegistro; }
    public void setFechaRegistro(Date fechaRegistro) { this.fechaRegistro = fechaRegistro; }
    public String getRecuperacionHuella() { return recuperacionHuella; }
    public void setRecuperacionHuella(String huella) { this.recuperacionHuella = huella; }
    public Date getRecuperacionVence() { return recuperacionVence; }
    public void setRecuperacionVence(Date vence) { this.recuperacionVence = vence; }
    // Si la columna es nula (usuarios antiguos) se toma como revisión 0.
    public long getRevisionCredencial() { return revisionCredencial == null ? 0L : revisionCredencial; }
    public void setRevisionCredencial(long revision) { this.revisionCredencial = revision; }

    // Igualdad por identidad de base de datos: dos objetos son el mismo registro si tienen el mismo id. Un
    // objeto todavía no guardado (id nulo) nunca es igual a otro.
    @Override
    public int hashCode() { return id == null ? 0 : id.hashCode(); }

    @Override
    public boolean equals(Object o) {
        return o instanceof Usuario && id != null && id.equals(((Usuario) o).id);
    }
}
