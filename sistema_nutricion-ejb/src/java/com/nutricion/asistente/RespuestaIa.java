package com.nutricion.asistente;

import com.nutricion.entidades.MotivoDerivacion;

/** Lo que devuelve el modelo ya validado: respuesta, si debe pasar a una persona y qué tan seguro está. */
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
