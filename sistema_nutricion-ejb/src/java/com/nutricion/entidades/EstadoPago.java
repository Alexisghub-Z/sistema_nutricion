package com.nutricion.entidades;

public enum EstadoPago {
    PAGADO("Pagado"),
    /** Solo mientras la consulta está en curso: para cerrarla el cobro debe estar pagado. */
    PENDIENTE("Pendiente");

    private final String etiqueta;

    EstadoPago(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
