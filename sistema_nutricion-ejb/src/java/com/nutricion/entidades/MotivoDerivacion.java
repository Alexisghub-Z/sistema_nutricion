package com.nutricion.entidades;

/** Por qué el asistente pasó la conversación a una persona. */
public enum MotivoDerivacion {
    PIDIO_PERSONA("Pidió hablar con una persona"),
    CLINICO("Pregunta clínica o de su plan"),
    GESTION_CITA("Cambio o cancelación de cita"),
    FALLO_TECNICO("El asistente no pudo responder"),
    OTRO("El asistente no supo resolverlo");

    private final String etiqueta;

    MotivoDerivacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
