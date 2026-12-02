package com.nutricion.entidades;

/**
 * Estados del ciclo de vida de una cita. PENDIENTE, APARTADA y CONFIRMADA ocupan horario en la agenda;
 * COMPLETADA, CANCELADA y NO_ASISTIO ya no lo ocupan. APARTADA es una reserva temporal del portal que
 * expira si no se confirma.
 */
public enum EstadoCita {
    PENDIENTE("Pendiente"),
    APARTADA("Apartada"),
    CONFIRMADA("Confirmada"),
    COMPLETADA("Completada"),
    CANCELADA("Cancelada"),
    NO_ASISTIO("No asistió");

    // Texto legible que se muestra en las pantallas; el nombre del enum es el valor técnico que se guarda
    // en la base.
    private final String etiqueta;

    EstadoCita(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto legible para mostrar en las vistas. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
