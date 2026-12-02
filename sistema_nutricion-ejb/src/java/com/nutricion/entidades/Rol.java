package com.nutricion.entidades;

/** Rol de un usuario del panel; determina qué pantallas y acciones tiene permitidas. */
public enum Rol {
    ADMIN("Administrador"),
    NUTRIOLOGO("Nutriólogo"),
    RECEPCION("Recepción");

    // Texto legible que se muestra en las pantallas; el nombre del enum es el valor técnico que se guarda
    // en la base.
    private final String etiqueta;

    Rol(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
