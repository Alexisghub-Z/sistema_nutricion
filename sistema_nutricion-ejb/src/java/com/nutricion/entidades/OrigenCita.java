package com.nutricion.entidades;

/** Canal por el que se creó una cita: el panel interno, el portal web público o WhatsApp. */
public enum OrigenCita {
    PANEL("Panel"),
    PORTAL("Portal web"),
    WHATSAPP("WhatsApp");

    // Texto legible que se muestra en las pantallas; el nombre del enum es el valor técnico que se guarda
    // en la base.
    private final String etiqueta;

    OrigenCita(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
