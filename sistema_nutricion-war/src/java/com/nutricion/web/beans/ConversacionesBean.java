package com.nutricion.web.beans;

import com.nutricion.entidades.ConversacionWhatsapp;
import com.nutricion.entidades.MensajeWhatsapp;
import com.nutricion.servicios.ConversacionFacade;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;
import org.primefaces.context.RequestContext;

/** Bandeja de conversaciones de WhatsApp que esperan a una persona (HU-40). */
@Named
@ViewScoped
public class ConversacionesBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private ConversacionFacade conversaciones;

    @Inject
    private LoginBean login;

    // Filas de la bandeja, conversación abierta en el diálogo y sus mensajes.
    private List<Fila> filas = new ArrayList<>();
    private ConversacionWhatsapp abierta;
    private List<MensajeWhatsapp> mensajes = new ArrayList<>();

    /** Una conversación de la bandeja con lo que la tabla necesita mostrar. */
    public static final class Fila implements Serializable {
        private static final long serialVersionUID = 1L;
        private final ConversacionWhatsapp conversacion;
        private final String ultimoMensaje;

        Fila(ConversacionWhatsapp conversacion, String ultimoMensaje) {
            this.conversacion = conversacion;
            this.ultimoMensaje = ultimoMensaje;
        }

        public ConversacionWhatsapp getConversacion() { return conversacion; }
        public String getUltimoMensaje() { return ultimoMensaje; }

        /** Tiempo que lleva esperando, en texto corto. */
        public String getEspera() {
            // Minutos transcurridos desde el último mensaje del paciente (nunca negativo).
            long minutos = Math.max(0, (new Date().getTime() - conversacion.getFechaUltimoEntrante().getTime()) / 60_000L);
            if (minutos < 1) {
                return "menos de 1 min";
            }
            if (minutos < 60) {
                return minutos + " min";
            }
            long horas = minutos / 60;
            return horas < 48 ? horas + " h " + (minutos % 60) + " min" : (horas / 24) + " días";
        }
    }

    /**
     * Carga la bandeja: conversaciones del consultorio activo que esperan atención humana,
     * con un extracto de 140 caracteres del último mensaje del paciente.
     */
    @PostConstruct
    public void cargar() {
        List<Fila> nuevas = new ArrayList<>();
        for (ConversacionWhatsapp c : conversaciones.pendientes(login.getConsultorioActivo())) {
            nuevas.add(new Fila(c, recortar(conversaciones.ultimoMensajeDelPaciente(c), 140)));
        }
        filas = nuevas;
    }

    /**
     * Abre el diálogo con el historial de la conversación. El EJB vuelve a comprobar que pertenezca al consultorio activo.
     */
    public void ver(Fila fila) {
        try {
            abierta = fila.getConversacion();
            mensajes = conversaciones.mensajes(abierta.getId(), login.getConsultorioActivo());
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Marca la conversación como atendida (el asistente automático vuelve a responder) y la quita de la bandeja.
     */
    public void atender(Fila fila) {
        try {
            conversaciones.marcarAtendida(fila.getConversacion().getId(), login.getConsultorioActivo());
            Mensajes.info("Conversación marcada como atendida.");
            // Si era la conversación abierta en el diálogo, se cierra el diálogo y se limpia.
            if (abierta != null && abierta.equals(fila.getConversacion())) {
                abierta = null;
                mensajes = new ArrayList<>();
                RequestContext.getCurrentInstance().execute("PF('dlgConversacion').hide()");
            }
            cargar();
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /**
     * Acorta un texto largo y añade puntos suspensivos.
     */
    private static String recortar(String texto, int maximo) {
        return texto.length() > maximo ? texto.substring(0, maximo - 1) + "…" : texto;
    }

    // Getters para la vista.
    public List<Fila> getFilas() { return filas; }
    public ConversacionWhatsapp getAbierta() { return abierta; }
    public List<MensajeWhatsapp> getMensajes() { return mensajes; }
}
