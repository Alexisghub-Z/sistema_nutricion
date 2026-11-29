package com.nutricion.entidades;

public enum DireccionMensaje {
    ENTRANTE("Paciente"),
    SALIENTE("Consultorio");

    private final String etiqueta;

    DireccionMensaje(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
