package com.nutricion.asistente;

import java.io.Serializable;

/** Mensaje de texto que un paciente envió por WhatsApp. */
public final class MensajeEntrante implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String phoneNumberId;
    private final String desde;
    private final String nombre;
    private final String id;
    private final String texto;

    public MensajeEntrante(String phoneNumberId, String desde, String nombre, String id, String texto) {
        this.phoneNumberId = phoneNumberId;
        this.desde = desde;
        this.nombre = nombre;
        this.id = id;
        this.texto = texto;
    }

    /** Identificador del número del consultorio que lo recibió. */
    public String getPhoneNumberId() { return phoneNumberId; }
    /** Teléfono del remitente: solo dígitos con código de país. */
    public String getDesde() { return desde; }
    /** Nombre del perfil de WhatsApp del remitente; puede venir vacío. */
    public String getNombre() { return nombre; }
    public String getId() { return id; }
    public String getTexto() { return texto; }
}
