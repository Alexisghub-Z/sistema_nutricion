package com.nutricion.web.beans;

import com.nutricion.asistente.DecisionAsistente.Accion;
import com.nutricion.asistente.DecisionAsistente.Decision;
import com.nutricion.asistente.TurnoConversacion;
import com.nutricion.servicios.AsistenteWhatsapp;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Modo prueba del asistente: una conversación simulada que vive solo en esta página. No guarda
 * conversaciones, no envía nada por WhatsApp y no cuenta en la bandeja.
 */
@Named
@ViewScoped
public class SimuladorBean implements Serializable {

    private static final long serialVersionUID = 1L;
    // Límite de longitud del mensaje y número de mensajes previos que se envían como contexto.
    private static final int MAXIMO_CARACTERES = 1000;
    private static final int MENSAJES_DE_CONTEXTO = 8;

    @EJB
    private AsistenteWhatsapp asistente;

    @Inject
    private LoginBean login;

    // Conversación simulada (solo en memoria de la vista), texto escrito y si ya fue derivada a una persona.
    private final List<Linea> lineas = new ArrayList<>();
    private String texto;
    private boolean derivada;

    /** Una línea de la conversación simulada. */
    public static final class Linea implements Serializable {
        private static final long serialVersionUID = 1L;
        private final boolean delPaciente;
        private final String texto;
        private final String detalle;
        private final boolean nota;

        Linea(boolean delPaciente, String texto, String detalle, boolean nota) {
            this.delPaciente = delPaciente;
            this.texto = texto;
            this.detalle = detalle;
            this.nota = nota;
        }

        public boolean isDelPaciente() { return delPaciente; }
        public String getTexto() { return texto; }
        /** Cómo se decidió la respuesta: regla, saludo, pregunta frecuente, IA... */
        public String getDetalle() { return detalle; }
        /** Aviso del sistema, no un mensaje de WhatsApp. */
        public boolean isNota() { return nota; }
    }

    /**
     * Envía el texto escrito en la caja y la vacía.
     */
    public void enviar() {
        procesar(texto);
        texto = null;
    }

    /**
     * Envía uno de los mensajes de ejemplo de los botones de la vista.
     */
    public void enviarEjemplo(String ejemplo) {
        procesar(ejemplo);
    }

    /**
     * Empieza una conversación de prueba nueva.
     */
    public void reiniciar() {
        lineas.clear();
        derivada = false;
        texto = null;
    }

    /**
     * Procesa un mensaje simulado: valida, lo agrega como mensaje del paciente y pide al asistente su decisión
     * (responder o derivar a una persona), igual que en el servicio real pero sin enviar nada por WhatsApp.
     */
    private void procesar(String entrada) {
        String mensaje = entrada == null ? "" : entrada.trim();
        if (mensaje.isEmpty()) {
            Mensajes.error("Escribe un mensaje para probar.");
            return;
        }
        if (mensaje.length() > MAXIMO_CARACTERES) {
            Mensajes.error("El mensaje admite hasta " + MAXIMO_CARACTERES + " caracteres.");
            return;
        }
        lineas.add(new Linea(true, mensaje, "", false));
        // Igual que en producción: tras derivar, el asistente deja de contestar para no interferir con la persona.
        if (derivada) {
            lineas.add(new Linea(false, "Conversación derivada: el asistente guarda silencio y no responde. "
                    + "En el servicio real seguiría así 24 horas o hasta marcarla como atendida.", "", true));
            return;
        }
        try {
            // Llama al mismo EJB del asistente en modo simulación, con el consultorio activo y los últimos mensajes.
            Decision decision = asistente.simular(login.getConsultorioActivo(), contexto(), mensaje);
            boolean deriva = decision.getAccion() == Accion.DERIVAR;
            lineas.add(new Linea(false, decision.getTexto(), detalle(decision, deriva), false));
            if (deriva) {
                derivada = true;
                lineas.add(new Linea(false, "Aparecería en la bandeja Conversaciones como: "
                        + decision.getMotivo().getEtiqueta() + ".", "", true));
            }
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /** Últimos mensajes de la conversación simulada, para dar contexto a la IA. */
    private List<TurnoConversacion> contexto() {
        List<TurnoConversacion> turnos = new ArrayList<>();
        for (Linea l : lineas) {
            if (!l.isNota()) {
                turnos.add(new TurnoConversacion(l.isDelPaciente(), l.getTexto()));
            }
        }
        int desde = Math.max(0, turnos.size() - MENSAJES_DE_CONTEXTO);
        return new ArrayList<>(turnos.subList(desde, turnos.size()));
    }

    /**
     * Traduce el origen técnico de la decisión a un texto legible que se muestra debajo de cada respuesta.
     */
    private static String detalle(Decision d, boolean deriva) {
        String origen;
        switch (d.getOrigen()) {
            case "saludo": origen = "Saludo"; break;
            case "faq": origen = "Pregunta frecuente"; break;
            case "regla": origen = "Regla de derivación"; break;
            case "ia": origen = deriva ? "La IA no pudo o no debió responder" : "Respondió la IA"; break;
            default: origen = "Sin IA configurada";
        }
        return origen;
    }

    // Getters y setters para la vista.
    public List<Linea> getLineas() { return lineas; }
    public String getTexto() { return texto; }
    public void setTexto(String texto) { this.texto = texto; }
    public boolean isDerivada() { return derivada; }
    public boolean isIaConfigurada() { return asistente.iaConfigurada(); }
}
