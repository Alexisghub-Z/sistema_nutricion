package com.nutricion.entidades;

/** Quién atiende una conversación de WhatsApp. */
public enum EstadoConversacion {
    // BOT: responde el asistente; REQUIERE_HUMANO: espera en la bandeja a una persona; ATENDIDA: ya la
    // resolvió el personal.
    BOT("Atiende el asistente"),
    REQUIERE_HUMANO("Requiere atención"),
    ATENDIDA("Atendida");

    // Texto legible que se muestra en las pantallas; el nombre del enum es el valor técnico que se guarda
    // en la base.
    private final String etiqueta;

    EstadoConversacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
