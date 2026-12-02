package com.nutricion.servicios;

/** Asistencia registrada para un paciente en el periodo del panel. */
public final class ResumenAsistencia {
    // Por debajo de este porcentaje el panel marca al paciente con asistencia baja.
    public static final int UMBRAL_ASISTENCIA_BAJA = 80;

    private final String paciente;
    private final long citas;
    private final long asistidas;

    public ResumenAsistencia(String paciente, Long citas, Long asistidas) {
        this.paciente = paciente;
        this.citas = citas;
        this.asistidas = asistidas;
    }

    public String getPaciente() { return paciente; }
    public long getAsistidas() { return asistidas; }
    // citas cuenta solo las citas ya resueltas (COMPLETADA o NO_ASISTIO, ver CitaFacade); ausencias = citas - asistidas.
    public long getAusencias() { return citas - asistidas; }
    // Porcentaje de asistencia redondeado; la consulta de CitaFacade agrupa por paciente, así que cada fila tiene al menos una cita y citas nunca es 0.
    public long getPorcentaje() { return Math.round(100.0 * asistidas / citas); }
    public boolean isAsistenciaBaja() { return getPorcentaje() < UMBRAL_ASISTENCIA_BAJA; }
}
