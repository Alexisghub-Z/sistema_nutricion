package com.nutricion.asistente;

import java.io.Serializable;

/**
 * Un mensaje del historial que se le da a la IA como contexto.
 * delPaciente distingue quién habló (paciente o consultorio), que es como la IA arma los papeles del diálogo.
 * Serializable porque viaja como parámetro entre EJB y puede guardarse en la sesión del simulador.
 */
public final class TurnoConversacion implements Serializable {

    private static final long serialVersionUID = 1L;

    private final boolean delPaciente;
    private final String texto;

    public TurnoConversacion(boolean delPaciente, String texto) {
        this.delPaciente = delPaciente;
        this.texto = texto;
    }

    public boolean isDelPaciente() { return delPaciente; }
    public String getTexto() { return texto; }
}
