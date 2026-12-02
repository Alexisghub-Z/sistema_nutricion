package com.nutricion.asistente;

/**
 * Servicio de IA al que se le pide una respuesta JSON para una tarea puntual (no una conversación).
 * Pedir JSON permite validar la respuesta campo por campo en lugar de confiar en texto libre del modelo.
 */
public interface ProveedorJson {

    /**
     * @param sistema        instrucciones y formato esperado
     * @param usuario        petición concreta
     * @param maxTokens      tope de la respuesta
     * @param segundosLectura tiempo máximo de espera
     * @return el contenido de texto de la respuesta, que debe ser un objeto JSON
     * @throws IaNoDisponibleException si el servicio falla, tarda o no responde
     */
    String completar(String sistema, String usuario, int maxTokens, int segundosLectura) throws IaNoDisponibleException;
}
