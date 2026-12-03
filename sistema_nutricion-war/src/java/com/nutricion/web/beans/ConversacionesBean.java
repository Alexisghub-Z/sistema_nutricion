package com.nutricion.web.beans;

import com.nutricion.asistente.ConfiguracionAsistente;
import com.nutricion.entidades.ConversacionWhatsapp;
import com.nutricion.entidades.EstadoConversacion;
import com.nutricion.entidades.MensajeWhatsapp;
import com.nutricion.servicios.ConversacionFacade;
import com.nutricion.web.util.Mensajes;
import java.io.Serializable;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.faces.view.ViewScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Pantalla Mensajes: todas las conversaciones de WhatsApp en una lista (como en paulnutriologo) y el chat de la
 * conversación elegida. La vista consulta cada pocos segundos (p:poll) para que los mensajes aparezcan en tiempo
 * real y se vayan acumulando. El filtro "Por atender" conserva la bandeja de HU-40: solo las derivadas a una persona,
 * la que lleva más tiempo esperando primero.
 */
@Named
@ViewScoped
public class ConversacionesBean implements Serializable {

    private static final long serialVersionUID = 1L;

    @EJB
    private ConversacionFacade conversaciones;

    // Sesión del usuario: de aquí sale el consultorio cuyas conversaciones se muestran.
    @Inject
    private LoginBean login;

    /** "todas" o "pendientes". */
    private String filtro = "todas";
    private List<Fila> filas = new ArrayList<>();
    /** Id de la conversación abierta; se guarda el id (no la entidad) para recargarla fresca en cada sondeo. */
    private Long abiertaId;
    private ConversacionWhatsapp abierta;
    private List<MensajeWhatsapp> mensajes = new ArrayList<>();

    /** Una conversación de la lista con lo que la vista necesita mostrar. */
    public static final class Fila implements Serializable {
        private static final long serialVersionUID = 1L;
        private final ConversacionWhatsapp conversacion;
        private final String ultimoMensaje;
        private final Date fecha;

        /** Solo la crea cargar(). */
        Fila(ConversacionWhatsapp conversacion, String ultimoMensaje, Date fecha) {
            this.conversacion = conversacion;
            this.ultimoMensaje = ultimoMensaje;
            this.fecha = fecha;
        }

        public ConversacionWhatsapp getConversacion() { return conversacion; }
        public String getUltimoMensaje() { return ultimoMensaje; }

        /** true si la conversación espera a una persona (se pinta con la etiqueta de alerta). */
        public boolean isPorAtender() { return conversacion.getEstado() == EstadoConversacion.REQUIERE_HUMANO; }

        /** Hora si fue hoy; fecha corta si fue otro día (como en una app de mensajería). */
        public String getHora() {
            if (fecha == null) {
                return "";
            }
            Calendar hoy = Calendar.getInstance();
            Calendar f = Calendar.getInstance();
            f.setTime(fecha);
            boolean esHoy = hoy.get(Calendar.YEAR) == f.get(Calendar.YEAR) && hoy.get(Calendar.DAY_OF_YEAR) == f.get(Calendar.DAY_OF_YEAR);
            return new SimpleDateFormat(esHoy ? "HH:mm" : "dd/MM", new Locale("es", "MX")).format(fecha);
        }

        /** Cuánto lleva esperando desde el último mensaje del paciente (para "Por atender"). */
        public String getEspera() {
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

    /** Carga inicial: la lista según el filtro y, si no hay ninguna abierta, abre la más reciente. */
    @PostConstruct
    public void cargar() {
        List<ConversacionWhatsapp> lista = "pendientes".equals(filtro)
                ? conversaciones.pendientes(login.getConsultorioActivo())
                : conversaciones.todas(login.getConsultorioActivo());
        List<Fila> nuevas = new ArrayList<>();
        for (ConversacionWhatsapp c : lista) {
            // Vista previa: último mensaje en cualquier dirección. Si lo escribió el consultorio, se antepone «Tú:».
            MensajeWhatsapp ultimo = conversaciones.ultimoMensaje(c);
            String texto = ultimo == null ? "" : (ultimo.getDireccion().name().equals("SALIENTE") ? "Tú: " : "") + ultimo.getTexto();
            nuevas.add(new Fila(c, recortar(texto.replace('\n', ' '), 90), ultimo == null ? c.getFechaUltimoEntrante() : ultimo.getFecha()));
        }
        filas = nuevas;
        if (abiertaId == null && !filas.isEmpty()) {
            abrir(filas.get(0).getConversacion().getId());
        }
    }

    /** Lo llama el p:poll cada pocos segundos: recarga la lista y el chat abierto. */
    public void refrescar() {
        try {
            cargar();
            if (abiertaId != null) {
                abrir(abiertaId);
            }
        } catch (Exception e) {
            // Un fallo de un sondeo no debe llenar la pantalla de avisos; el siguiente sondeo lo vuelve a intentar.
        }
    }

    /** Clic en una conversación de la lista. */
    public void ver(Fila fila) {
        try {
            abrir(fila.getConversacion().getId());
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /** Carga la conversación y sus mensajes validando que sea del consultorio de la sesión (lo hace la fachada). */
    private void abrir(Long id) {
        List<MensajeWhatsapp> nuevos = conversaciones.mensajes(id, login.getConsultorioActivo());
        abiertaId = id;
        abierta = nuevos.isEmpty() ? buscarEnLista(id) : nuevos.get(0).getConversacion();
        if (abierta == null) {
            abierta = buscarEnLista(id);
        }
        mensajes = nuevos;
    }

    /** Busca en la lista cargada la conversación con ese id; si no aparece, devuelve la que ya estaba abierta. */
    private ConversacionWhatsapp buscarEnLista(Long id) {
        for (Fila f : filas) {
            if (f.getConversacion().getId().equals(id)) {
                return f.getConversacion();
            }
        }
        return abierta;
    }

    /** Marca la conversación abierta como atendida: sale de "Por atender" y el asistente vuelve a contestar. */
    public void atender() {
        try {
            if (abiertaId == null) {
                return;
            }
            conversaciones.marcarAtendida(abiertaId, login.getConsultorioActivo());
            Mensajes.info("Conversación marcada como atendida.");
            refrescar();
        } catch (Exception e) {
            Mensajes.error(e);
        }
    }

    /** true si el asistente pasa a una persona lo clínico y lo dudoso (HU-35); false si la IA contesta todo. */
    public boolean isDerivacionActiva() {
        return !ConfiguracionAsistente.siempreIa();
    }

    /** Interruptor del panel: activa o desactiva la derivación a una persona sin reiniciar el servidor. */
    public void cambiarDerivacion() {
        if (!login.isAdmin() && !login.isNutriologo()) {
            Mensajes.error("Solo administración o nutrición pueden cambiar el asistente.");
            return;
        }
        boolean activar = !isDerivacionActiva();
        ConfiguracionAsistente.elegirSiempreIa(!activar);
        Mensajes.info(activar
                ? "Derivación activada: lo clínico y lo que pida una persona pasará a Por atender."
                : "Derivación desactivada: la IA contestará todos los mensajes.");
    }

    /** Cambia entre "Todas" y "Por atender". */
    public void cambiarFiltro(String nuevo) {
        filtro = "pendientes".equals(nuevo) ? "pendientes" : "todas";
        cargar();
    }

    /** Corta el texto a un máximo de caracteres y agrega puntos suspensivos si fue necesario. */
    private static String recortar(String texto, int maximo) {
        return texto.length() > maximo ? texto.substring(0, maximo - 1) + "…" : texto;
    }

    // Getters para el binding de la vista.
    public List<Fila> getFilas() { return filas; }
    public ConversacionWhatsapp getAbierta() { return abierta; }
    public Long getAbiertaId() { return abiertaId; }
    public List<MensajeWhatsapp> getMensajes() { return mensajes; }
    public String getFiltro() { return filtro; }
    /** Cuántas conversaciones de la lista esperan a una persona; alimenta el contador del filtro «Por atender». */
    public int getTotalPorAtender() {
        int n = 0;
        for (Fila f : filas) {
            if (f.isPorAtender()) {
                n++;
            }
        }
        return n;
    }
}
