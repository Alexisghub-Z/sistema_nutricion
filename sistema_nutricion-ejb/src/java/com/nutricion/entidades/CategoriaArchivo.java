package com.nutricion.entidades;

/** Categoría de un archivo adjunto del expediente. */
public enum CategoriaArchivo {
    LABORATORIO("Laboratorio"),
    ESTUDIO("Estudio"),
    FOTO_PROGRESO("Fotografía de progreso");

    // Texto legible que se muestra en las pantallas; el nombre del enum es el valor técnico.
    private final String etiqueta;

    CategoriaArchivo(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}
