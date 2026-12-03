package com.nutricion.asistente;

import com.nutricion.asistente.BaseConocimiento.DatosConsultorio;
import com.nutricion.entidades.MotivoDerivacion;
import java.util.List;
import java.util.logging.Logger;

/**
 * CEREBRO del asistente: dado un mensaje, devuelve RESPONDER o DERIVAR.
 *
 * Idea de diseño (para explicarla): la IA es el ÚLTIMO recurso, no el primero. Primero van reglas
 * deterministas porque son baratas, predecibles y seguras: lo clínico (qué comer, síntomas, medicamentos)
 * NUNCA lo contesta un modelo, siempre pasa a una persona. Esto es una decisión de seguridad del consultorio.
 * Al ser una función estática sin base de datos ni red, se prueba con tests rápidos (AsistenteWhatsappTest).
 *
 * Decide qué hace el asistente con un mensaje. No toca base de datos ni red, salvo la llamada al
 * proveedor de IA que se le pasa. Orden: persona pedida, tema clínico, gestión de cita, saludo,
 * pregunta frecuente y, al final, la IA. Todo lo dudoso se deriva a una persona.
 */
public final class DecisionAsistente {

    private static final Logger LOG = Logger.getLogger(DecisionAsistente.class.getName());

    /** Las dos únicas salidas posibles: contestar automáticamente o pasar la conversación a una persona. */
    public enum Accion { RESPONDER, DERIVAR }

    /** Resultado inmutable de decidir(): acción, texto para el paciente, motivo (si deriva) y origen. */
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

    // Solo métodos estáticos: no se instancia.
    private DecisionAsistente() {
    }

    /**
     * @param ia     proveedor de IA, o null si no está configurado
     * @param umbral confianza mínima (0 a 1) para responder sin una persona
     */
    public static Decision decidir(String texto, DatosConsultorio datos, List<TurnoConversacion> historial,
            ProveedorIa ia, double umbral) {
        return decidir(texto, datos, historial, ia, umbral, false);
    }

    /**
     * Con siempreIa=true nunca se deriva: se saltan las reglas de derivación (persona, clínico, gestión de cita),
     * la IA recibe instrucciones de contestar siempre y, si aun así no da respuesta o falla, se manda un texto
     * genérico en lugar de pasar la conversación a una persona.
     */
    public static Decision decidir(String texto, DatosConsultorio datos, List<TurnoConversacion> historial,
            ProveedorIa ia, double umbral, boolean siempreIa) {
        // 0) Urgencia médica: antes de cualquier otra regla o de la IA, se indica llamar al 911 y se deriva.
        if (DetectorTemasClinicos.esUrgencia(texto)) {
            return derivarUrgencia(datos);
        }
        if (siempreIa) {
            return siempreResponder(texto, datos, historial, ia);
        }
        // Orden = prioridad. Cada regla que coincide corta el flujo y deriva con su propio motivo,
        // que luego se ve en la bandeja de Conversaciones.
        // 1) El paciente pidió hablar con alguien: se respeta siempre.
        if (DetectorTemasClinicos.pidePersona(texto)) {
            return derivar(datos, MotivoDerivacion.PIDIO_PERSONA, "regla");
        }
        // 2) Tema clínico (HU-35): el asistente no da consejo médico ni nutricional.
        if (DetectorTemasClinicos.esClinico(texto)) {
            return derivar(datos, MotivoDerivacion.CLINICO, "regla");
        }
        // 3) Agendar/cambiar/cancelar citas por WhatsApp aún no está implementado (HU-30 a HU-34): lo atiende una persona.
        if (DetectorTemasClinicos.pideGestionarCita(texto)) {
            return derivar(datos, MotivoDerivacion.GESTION_CITA, "regla");
        }
        // 4) Saludos y 5) preguntas frecuentes (horario, dirección, teléfono): respuesta fija con datos reales
        //    del consultorio, sin gastar tokens de IA.
        if (BaseConocimiento.esSaludo(texto)) {
            return new Decision(Accion.RESPONDER, BaseConocimiento.saludo(datos), null, "saludo");
        }
        String faq = BaseConocimiento.respuestaFaq(texto, datos);
        if (faq != null) {
            return new Decision(Accion.RESPONDER, faq, null, "faq");
        }
        // 6) Solo si nada de lo anterior aplica se consulta a la IA. Sin API key configurada, se deriva.
        if (ia == null) {
            return derivar(datos, MotivoDerivacion.OTRO, "derivacion");
        }
        try {
            RespuestaIa r = ia.consultar(BaseConocimiento.promptSistema(datos), historial);
            // La IA también puede pedir derivar; y si responde con poca confianza (bajo el umbral), no nos
            // arriesgamos: se deriva. Es la red de seguridad contra respuestas inventadas.
            if (r.isDerivar() || r.getRespuesta().isEmpty() || r.getConfianza() < umbral) {
                MotivoDerivacion motivo = r.isDerivar() && r.getMotivo() != null ? r.getMotivo() : MotivoDerivacion.OTRO;
                return derivar(datos, motivo, "ia");
            }
            return new Decision(Accion.RESPONDER, r.getRespuesta(), null, "ia");
        } catch (IaNoDisponibleException e) {
            // Red caída, clave inválida, JSON mal formado... cualquier fallo de la IA termina en una persona.
            LOG.warning("La IA no pudo responder; se deriva a una persona.");
            return derivar(datos, MotivoDerivacion.FALLO_TECNICO, "ia");
        }
    }

    // Al derivar el paciente igual recibe un mensaje amable ("una persona te atenderá"), nunca silencio.
    /** Camino del modo siempreIa: saludo y FAQ con reglas; lo demás, la IA; nunca se deriva. */
    private static Decision siempreResponder(String texto, DatosConsultorio datos, List<TurnoConversacion> historial,
            ProveedorIa ia) {
        if (BaseConocimiento.esSaludo(texto)) {
            return new Decision(Accion.RESPONDER, BaseConocimiento.saludo(datos), null, "saludo");
        }
        String faq = BaseConocimiento.respuestaFaq(texto, datos);
        if (faq != null) {
            return new Decision(Accion.RESPONDER, faq, null, "faq");
        }
        if (ia != null) {
            try {
                RespuestaIa r = ia.consultar(BaseConocimiento.promptSistema(datos, true), historial);
                if (!r.getRespuesta().isEmpty()) {
                    return new Decision(Accion.RESPONDER, r.getRespuesta(), null, "ia");
                }
            } catch (IaNoDisponibleException e) {
                LOG.warning("La IA no pudo responder; se envía una respuesta genérica (modo siempreIa).");
            }
        }
        return new Decision(Accion.RESPONDER, BaseConocimiento.respuestaGenerica(datos), null, "generica");
    }

    /** Urgencia: mensaje con el número de emergencias y derivación a una persona. Siempre se deriva, aun en modo siempreIa. */
    private static Decision derivarUrgencia(DatosConsultorio datos) {
        String texto = "Si es una urgencia (dolor de pecho, dificultad para respirar, desmayo o sangrado), llama al 911 "
                + "o acude a urgencias ahora. " + BaseConocimiento.mensajeDerivacion(datos, MotivoDerivacion.CLINICO);
        return new Decision(Accion.DERIVAR, texto, MotivoDerivacion.CLINICO, "urgencia");
    }

    private static Decision derivar(DatosConsultorio datos, MotivoDerivacion motivo, String origen) {
        return new Decision(Accion.DERIVAR, BaseConocimiento.mensajeDerivacion(datos, motivo), motivo, origen);
    }
}
