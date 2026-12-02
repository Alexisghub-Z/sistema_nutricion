package com.nutricion.entidades;

/** Sexo del paciente; las fórmulas de gasto energético usan coeficientes distintos para cada uno. */
public enum Sexo {
    FEMENINO("Femenino"),
    MASCULINO("Masculino");

    // Texto legible que se muestra en las pantallas; el nombre del enum es el valor técnico que se guarda
    // en la base.
    private final String etiqueta;

    Sexo(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
