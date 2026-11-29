package com.nutricion.asistente;

import com.nutricion.asistente.BaseConocimiento.DatosConsultorio;
import com.nutricion.entidades.MotivoDerivacion;
import java.util.List;
import java.util.logging.Logger;

/**
 * Decide qué hace el asistente con un mensaje. No toca base de datos ni red, salvo la llamada al
 * proveedor de IA que se le pasa. Orden: persona pedida, tema clínico, gestión de cita, saludo,
 * pregunta frecuente y, al final, la IA. Todo lo dudoso se deriva a una persona.
 */
public final class DecisionAsistente {

    private static final Logger LOG = Logger.getLogger(DecisionAsistente.class.getName());

    public enum Accion { RESPONDER, DERIVAR }

    public static final class Decision {
        private final Accion accion;
        private final String texto;
        private final MotivoDerivacion motivo;
        private final String origen;

        Decision(Accion accion, String texto, MotivoDerivacion motivo, String origen) {
            this.accion = accion;
            this.texto = texto;
            this.motivo = motivo;
            this.origen = origen;
        }

        public Accion getAccion() { return accion; }
        /** Lo que se le envía al paciente. */
        public String getTexto() { return texto; }
        /** Solo cuando la acción es derivar. */
        public MotivoDerivacion getMotivo() { return motivo; }
        /** De dónde salió: regla, saludo, faq, ia o derivacion. Para trazas y pruebas. */
        public String getOrigen() { return origen; }
    }

    private DecisionAsistente() {
    }

    /**
     * @param ia     proveedor de IA, o null si no está configurado
     * @param umbral confianza mínima (0 a 1) para responder sin una persona
     */
    public static Decision decidir(String texto, DatosConsultorio datos, List<TurnoConversacion> historial,
            ProveedorIa ia, double umbral) {
        if (DetectorTemasClinicos.pidePersona(texto)) {
            return derivar(datos, MotivoDerivacion.PIDIO_PERSONA, "regla");
        }
        if (DetectorTemasClinicos.esClinico(texto)) {
            return derivar(datos, MotivoDerivacion.CLINICO, "regla");
        }
        if (DetectorTemasClinicos.pideGestionarCita(texto)) {
            return derivar(datos, MotivoDerivacion.GESTION_CITA, "regla");
        }
        if (BaseConocimiento.esSaludo(texto)) {
            return new Decision(Accion.RESPONDER, BaseConocimiento.saludo(datos), null, "saludo");
        }
        String faq = BaseConocimiento.respuestaFaq(texto, datos);
        if (faq != null) {
            return new Decision(Accion.RESPONDER, faq, null, "faq");
        }
        if (ia == null) {
            return derivar(datos, MotivoDerivacion.OTRO, "derivacion");
        }
        try {
            RespuestaIa r = ia.consultar(BaseConocimiento.promptSistema(datos), historial);
            if (r.isDerivar() || r.getRespuesta().isEmpty() || r.getConfianza() < umbral) {
                MotivoDerivacion motivo = r.isDerivar() && r.getMotivo() != null ? r.getMotivo() : MotivoDerivacion.OTRO;
                return derivar(datos, motivo, "ia");
            }
            return new Decision(Accion.RESPONDER, r.getRespuesta(), null, "ia");
        } catch (IaNoDisponibleException e) {
            LOG.warning("La IA no pudo responder; se deriva a una persona.");
            return derivar(datos, MotivoDerivacion.FALLO_TECNICO, "ia");
        }
    }

    private static Decision derivar(DatosConsultorio datos, MotivoDerivacion motivo, String origen) {
        return new Decision(Accion.DERIVAR, BaseConocimiento.mensajeDerivacion(datos, motivo), motivo, origen);
    }
}
