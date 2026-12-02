package com.nutricion.asistente;

/**
 * El proveedor de IA no pudo dar una respuesta utilizable.
 * Es una excepción comprobada (extiende Exception) a propósito: obliga a quien llama a la IA a decidir qué
 * hacer si falla; en el asistente, la respuesta es derivar la conversación a una persona.
 */
public class IaNoDisponibleException extends Exception {

    private static final long serialVersionUID = 1L;

    public IaNoDisponibleException(String mensaje) {
        super(mensaje);
    }

    public IaNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
