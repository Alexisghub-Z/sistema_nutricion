package com.nutricion.asistente;

import java.util.List;

/**
 * Servicio de IA que redacta la respuesta. Permite probar el asistente con uno ficticio.
 * Al ser una interfaz, DecisionAsistente no depende de un proveedor concreto (IaClient en producción,
 * un doble de prueba en las pruebas unitarias): inversión de dependencias.
 */
public interface ProveedorIa {

    /**
     * @param sistema   instrucciones y datos del consultorio
     * @param historial mensajes recientes, el último es el del paciente
     * @throws IaNoDisponibleException si el servicio falla, tarda o responde algo inválido
     */
    RespuestaIa consultar(String sistema, List<TurnoConversacion> historial) throws IaNoDisponibleException;
}
