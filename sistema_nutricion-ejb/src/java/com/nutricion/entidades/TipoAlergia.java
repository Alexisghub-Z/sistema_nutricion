package com.nutricion.entidades;

/** Distingue una alergia (riesgo clínico) de una intolerancia (malestar) en el catálogo de alergias. */
public enum TipoAlergia {
    ALERGIA("Alergia"),
    INTOLERANCIA("Intolerancia");

    // Texto legible que se muestra en las pantallas; el nombre del enum es el valor técnico que se guarda
    // en la base.
    private final String etiqueta;

    TipoAlergia(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
