package com.nutricion.entidades;

import java.io.Serializable;
import java.util.Date;
import java.util.UUID;
import javax.persistence.*;

/**
 * Vínculo entre un consultorio y su cuenta de Google Calendar (sincronización con OAuth del
 * nutriólogo). Guarda el token de acceso cifrado, nunca en claro.
 */
@Entity
@Table(name = "vinculos_google_calendar")
public class VinculoGoogleCalendar implements Serializable {

    private static final long serialVersionUID = 1L;

    // Llave primaria autoincremental: la genera MySQL al insertar (estrategia IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Relación 1 a 1: cada consultorio tiene a lo sumo un vínculo (unique = true).
    @OneToOne(optional = false)
    @JoinColumn(name = "consultorio_id", nullable = false, unique = true)
    private Consultorio consultorio;

    // Valor aleatorio y único que identifica los eventos creados por NutriVida en el calendario, para no
    // tocar eventos ajenos.
    @Column(nullable = false, unique = true, length = 32)
    private String marca;

    // Token de Google cifrado con AES-GCM (ver ConfiguracionGoogle); @Lob porque puede ser largo.
    @Lob
    @Column(name = "token_cifrado")
    private String tokenCifrado;

    // Última sincronización exitosa.
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "sincronizado_en")
    private Date sincronizadoEn;

    /** Cuenta de Google vinculada (correo), solo para mostrarla en pantalla. */
    @Column(name = "cuenta", length = 255)
    private String cuenta;

    // Se marca si la última sincronización falló, para avisarlo en pantalla.
    @Column(name = "error_sincronizacion", nullable = false)
    private boolean errorSincronizacion;

    // Constructor vacío exigido por JPA.
    protected VinculoGoogleCalendar() {
    }

    // Al crear el vínculo se genera la marca: un UUID sin guiones (32 caracteres).
    public VinculoGoogleCalendar(Consultorio consultorio) {
        this.consultorio = consultorio;
        this.marca = UUID.randomUUID().toString().replace("-", "");
    }

    // Getters y setters simples: solo leen o asignan el campo correspondiente.
    public Consultorio getConsultorio() { return consultorio; }
    public String getMarca() { return marca; }
    public String getTokenCifrado() { return tokenCifrado; }
    public void setTokenCifrado(String tokenCifrado) { this.tokenCifrado = tokenCifrado; }
    public Date getSincronizadoEn() { return sincronizadoEn; }
    public void setSincronizadoEn(Date sincronizadoEn) { this.sincronizadoEn = sincronizadoEn; }
    public String getCuenta() { return cuenta; }
    public void setCuenta(String cuenta) { this.cuenta = cuenta; }
    public boolean isErrorSincronizacion() { return errorSincronizacion; }
    public void setErrorSincronizacion(boolean errorSincronizacion) { this.errorSincronizacion = errorSincronizacion; }
}
