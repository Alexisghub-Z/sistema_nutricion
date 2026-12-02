package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import javax.persistence.*;

/**
 * Archivo clínico adjunto al expediente de un paciente (laboratorios, estudios y fotos de progreso).
 * En la base solo se guardan los metadatos; el contenido está en disco bajo un nombre aleatorio (ver
 * AlmacenArchivos).
 */
@Entity
// El índice acelera la consulta del expediente: adjuntos de un consultorio y paciente ordenados por
// fecha de carga.
@Table(name = "archivos_adjuntos", indexes =
        @Index(name = "idx_adjuntos_expediente", columnList = "consultorio_id, paciente_id, fecha_carga"))
public class ArchivoAdjunto implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Paciente dueño del archivo. LAZY: no se carga el paciente completo hasta que se necesite.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "paciente_id", nullable = false)
    private Paciente paciente;

    // Consultorio dueño del archivo; se guarda aparte para poder filtrar por consultorio y evitar que un
    // consultorio vea archivos de otro (aislamiento multiconsultorio).
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "consultorio_id", nullable = false)
    private Consultorio consultorio;

    // Tipo de adjunto, guardado como texto.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategoriaArchivo categoria;

    // Nombre con que el usuario subió el archivo; solo se usa para mostrarlo.
    @Column(name = "nombre_original", nullable = false, length = 255)
    private String nombreOriginal;

    // Identificador aleatorio (UUID) con el que se guarda en disco. Es único y nunca contiene el nombre
    // del usuario, lo que evita ataques de ruta (path traversal).
    @Column(name = "ruta_disco", nullable = false, unique = true, length = 36)
    private String rutaDisco;

    // Tipo real del archivo (PDF, JPG o PNG), verificado por su contenido al subirlo.
    @Column(name = "mime_type", nullable = false, length = 32)
    private String mimeType;

    // Tamaño en bytes.
    @Column(nullable = false)
    private long tamano;

    // Momento en que se subió el archivo.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_carga", nullable = false)
    private Date fechaCarga;

    // Fecha en que se tomó la fotografía de progreso (solo aplica a esa categoría); solo fecha, sin hora.
    @Temporal(TemporalType.DATE)
    @Column(name = "fecha_foto")
    private Date fechaFoto;

    // Constructor vacío exigido por JPA; es protegido para que el código normal use el constructor
    // completo.
    protected ArchivoAdjunto() {
    }

    // Constructor de negocio: toma el consultorio del paciente y marca la fecha de carga en este momento.
    public ArchivoAdjunto(Paciente paciente, CategoriaArchivo categoria, String nombreOriginal,
            String rutaDisco, String mimeType, long tamano, Date fechaFoto) {
        this.paciente = paciente;
        this.consultorio = paciente.getConsultorio();
        this.categoria = categoria;
        this.nombreOriginal = nombreOriginal;
        this.rutaDisco = rutaDisco;
        this.mimeType = mimeType;
        this.tamano = tamano;
        this.fechaCarga = new Date();
        this.fechaFoto = fechaFoto;
    }

    // Solo getters: un adjunto es inmutable una vez creado.
    public Long getId() { return id; }
    public CategoriaArchivo getCategoria() { return categoria; }
    public String getNombreOriginal() { return nombreOriginal; }
    public String getRutaDisco() { return rutaDisco; }
    public String getMimeType() { return mimeType; }
    public long getTamano() { return tamano; }
    public Date getFechaCarga() { return fechaCarga; }
    public Date getFechaFoto() { return fechaFoto; }
}
