package com.nutricion.entidades;

/**
 * Sentido de un mensaje de WhatsApp: ENTRANTE lo escribió el paciente y SALIENTE lo envió el
 * consultorio (persona o asistente).
 */
public enum DireccionMensaje {
    ENTRANTE("Paciente"),
    SALIENTE("Consultorio");

    // Texto legible que se muestra en las pantallas; el nombre del enum es el valor técnico que se guarda
    // en la base.
    private final String etiqueta;

    DireccionMensaje(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
