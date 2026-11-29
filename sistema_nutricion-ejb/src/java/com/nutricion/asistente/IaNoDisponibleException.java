package com.nutricion.asistente;

/** El proveedor de IA no pudo dar una respuesta utilizable. */
public class IaNoDisponibleException extends Exception {

    private static final long serialVersionUID = 1L;

    public IaNoDisponibleException(String mensaje) {
        super(mensaje);
    }

    public IaNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
