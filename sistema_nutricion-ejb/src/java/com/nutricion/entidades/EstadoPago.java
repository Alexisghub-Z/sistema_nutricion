package com.nutricion.entidades;

/** Estado del cobro de una consulta. */
public enum EstadoPago {
    PAGADO("Pagado"),
    /** Solo mientras la consulta está en curso: para cerrarla el cobro debe estar pagado. */
    PENDIENTE("Pendiente");

    // Texto legible que se muestra en las pantallas; el nombre del enum es el valor técnico que se guarda
    // en la base.
    private final String etiqueta;

    EstadoPago(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
