package com.nutricion.entidades;

/**
 * Paso en el que está una conversación de WhatsApp dentro de un flujo de cita (HU-30 a HU-34).
 * NINGUNA significa que no hay flujo activo y el asistente responde normalmente.
 */
public enum EtapaWa {
    NINGUNA,
    /** Eligiendo el día para agendar (lista numerada de días con horario libre). */
    AGENDA_DIA,
    /** Eligiendo la hora de la cita nueva. */
    AGENDA_HORA,
    /** La cita ya está apartada; falta la confirmación SÍ/NO del paciente (HU-32). */
    AGENDA_CONFIRMAR,
    /** Eligiendo el día para reagendar la cita indicada. */
    REAGENDA_DIA,
    /** Eligiendo la nueva hora. */
    REAGENDA_HORA,
    /** Falta confirmar el cambio de horario. */
    REAGENDA_CONFIRMAR,
    /** Falta confirmar la cancelación de la próxima cita (HU-34). */
    CANCELAR_CONFIRMAR,
    /** Recordatorio de 24 h enviado: SÍ confirma y NO cancela la cita (HU-33). */
    RECORDATORIO_24
}
