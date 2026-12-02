package com.nutricion.entidades;

/**
 * Tiempos de comida del día en que se reparten las porciones y platillos de un plan alimenticio, en
 * orden cronológico.
 */
public enum TiempoComida {
    DESAYUNO("Desayuno"),
    COLACION_MATUTINA("Colación matutina"),
    COMIDA("Comida"),
    COLACION_VESPERTINA("Colación vespertina"),
    CENA("Cena");

    // Texto legible que se muestra en las pantallas; el nombre del enum es el valor técnico que se guarda
    // en la base.
    private final String etiqueta;

    TiempoComida(String etiqueta) { this.etiqueta = etiqueta; }

    public String getEtiqueta() { return etiqueta; }
}
