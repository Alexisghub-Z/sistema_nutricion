package com.nutricion.entidades;

/** Quién atiende una conversación de WhatsApp. */
public enum EstadoConversacion {
    BOT("Atiende el asistente"),
    REQUIERE_HUMANO("Requiere atención"),
    ATENDIDA("Atendida");

    private final String etiqueta;

    EstadoConversacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
