package com.nutricion.asistente;

import com.nutricion.entidades.MotivoDerivacion;

/**
 * Lo que devuelve el modelo ya validado: respuesta, si debe pasar a una persona y qué tan seguro está.
 * Es inmutable (campos final, sin setters): una vez validada, nadie puede alterarla en el camino.
 * La confianza (0 a 1) se compara con el umbral configurado; por debajo, el mensaje se deriva a una persona.
 */
public final class RespuestaIa {

    private final String respuesta;
    private final boolean derivar;
    private final MotivoDerivacion motivo;
    private final double confianza;

    public RespuestaIa(String respuesta, boolean derivar, MotivoDerivacion motivo, double confianza) {
        this.respuesta = respuesta;
        this.derivar = derivar;
        this.motivo = motivo;
        this.confianza = confianza;
    }

    public String getRespuesta() { return respuesta; }
    public boolean isDerivar() { return derivar; }
    public MotivoDerivacion getMotivo() { return motivo; }
    public double getConfianza() { return confianza; }
}
