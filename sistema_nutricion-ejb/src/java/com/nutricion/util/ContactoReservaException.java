package com.nutricion.util;

/**
 * Rechazo de una reserva pública por sus datos de contacto. Lleva siempre el mismo mensaje, sin indicar si el
 * correo o el teléfono pertenecen a un paciente, y la capa web cuenta estos rechazos para limitar los intentos.
 */
public class ContactoReservaException extends ReglaNegocioException {

    private static final long serialVersionUID = 1L;

    /** Mensaje único para cualquier contacto que no se pueda usar en la reserva pública. */
    public static final String MENSAJE = "No pudimos completar la reserva con estos datos de contacto. "
            + "Si ya tienes una cita, revísala en «Mi cita»; si no, comunícate con el consultorio.";

    // Siempre usa el mismo mensaje para no revelar qué datos existen en el sistema (evita la enumeración
    // de pacientes).
    public ContactoReservaException() {
        super(MENSAJE);
    }
}
