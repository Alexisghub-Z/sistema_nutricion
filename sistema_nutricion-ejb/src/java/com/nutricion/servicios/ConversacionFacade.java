package com.nutricion.servicios;

import com.nutricion.asistente.MensajeEntrante;
import com.nutricion.asistente.TurnoConversacion;
import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.ConversacionWhatsapp;
import com.nutricion.entidades.DireccionMensaje;
import com.nutricion.entidades.EtapaWa;
import com.nutricion.entidades.EstadoConversacion;
import com.nutricion.entidades.MensajeWhatsapp;
import com.nutricion.entidades.MotivoDerivacion;
import com.nutricion.entidades.Paciente;
import com.nutricion.util.ReglaNegocioException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import javax.ejb.Stateless;
import javax.persistence.EntityManager;
import javax.persistence.LockModeType;
import javax.persistence.PersistenceContext;

/**
 * ACCESO A DATOS de las conversaciones de WhatsApp (patrón Facade: una clase por entidad con su lógica de base).
 *
 * Ciclo de vida de una conversación (EstadoConversacion):
 *   BOT  --(el asistente deriva)-->  REQUIERE_HUMANO  --(alguien pulsa "Atendida")-->  ATENDIDA
 *   Mientras está en REQUIERE_HUMANO (24 h) el asistente NO contesta; si el paciente escribe después de
 *   atendida, o pasa el plazo, vuelve a BOT. Así nunca se pelea con el nutriólogo por el chat.
 *
 * Conversaciones de WhatsApp del consultorio: registro de mensajes, derivación a una persona y bandeja. */
@Stateless
public class ConversacionFacade extends AbstractFacade<ConversacionWhatsapp> {

    /** Tras derivar, el asistente guarda silencio este tiempo si nadie atiende la conversación. */
    public static final int HORAS_DERIVACION = 24;

    @PersistenceContext(unitName = "NutricionPU")
    private EntityManager em;

    public ConversacionFacade() {
        super(ConversacionWhatsapp.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    /** Resultado de registrar un mensaje entrante. */
    public static final class Entrada implements Serializable {
        private static final long serialVersionUID = 1L;
        private final Long conversacionId;
        private final boolean responder;

        /** Solo lo crea registrarEntrante. */
        Entrada(Long conversacionId, boolean responder) {
            this.conversacionId = conversacionId;
            this.responder = responder;
        }

        public Long getConversacionId() { return conversacionId; }
        /** false cuando la conversación espera a una persona y el asistente debe guardar silencio. */
        public boolean isResponder() { return responder; }
    }

    /**
     * Guarda el mensaje y devuelve si el asistente debe contestarlo. Devuelve null si ese mensaje
     * ya se había registrado (Meta reenvía los webhooks que no recibe confirmados).
     */
    public Entrada registrarEntrante(Consultorio consultorio, MensajeEntrante m) {
        // Idempotencia: Meta reenvía el webhook si no recibe 200 a tiempo. Si el id del mensaje ya existe, se ignora.
        long repetidos = em.createNamedQuery("MensajeWhatsapp.porWaId", Long.class)
                .setParameter("waId", m.getId()).getSingleResult();
        if (repetidos > 0) {
            return null;
        }
        Date ahora = new Date();
        List<ConversacionWhatsapp> existentes = em.createNamedQuery("ConversacionWhatsapp.porTelefono", ConversacionWhatsapp.class)
                .setParameter("consultorio", consultorio).setParameter("telefono", m.getDesde())
                // Bloqueo pesimista: dos mensajes del mismo teléfono a la vez no deben crear dos conversaciones.
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
        ConversacionWhatsapp conv;
        if (existentes.isEmpty()) {
            conv = new ConversacionWhatsapp();
            conv.setConsultorio(consultorio);
            conv.setTelefono(m.getDesde());
            conv.setNombreContacto(m.getNombre());
            conv.setPaciente(pacientePorTelefono(consultorio, m.getDesde()));
            em.persist(conv);
            // Con claves autogeneradas el id no existe hasta que se inserta la fila.
            em.flush();
        } else {
            conv = existentes.get(0);
            if (conv.getNombreContacto() == null && m.getNombre() != null) {
                conv.setNombreContacto(m.getNombre());
            }
            if (conv.getPaciente() == null) {
                conv.setPaciente(pacientePorTelefono(consultorio, m.getDesde()));
            }
        }
        MensajeWhatsapp mensaje = new MensajeWhatsapp();
        mensaje.setConversacion(conv);
        mensaje.setDireccion(DireccionMensaje.ENTRANTE);
        mensaje.setTexto(m.getTexto());
        mensaje.setWaMessageId(m.getId());
        mensaje.setFecha(ahora);
        em.persist(mensaje);
        conv.setFechaUltimoEntrante(ahora);

        // ¿Contestamos? No si una persona tiene pendiente esta conversación (derivación vigente).
        boolean responder = true;
        if (conv.getEstado() == EstadoConversacion.REQUIERE_HUMANO && derivacionVigente(conv.getDerivadaEn(), ahora)) {
            responder = false;
        } else if (conv.getEstado() != EstadoConversacion.BOT) {
            // Ya la atendieron, o pasó el plazo sin que nadie lo hiciera: el asistente retoma.
            conv.setEstado(EstadoConversacion.BOT);
            conv.setMotivoDerivacion(null);
            conv.setDerivadaEn(null);
        }
        return new Entrada(conv.getId(), responder);
    }

    /**
     * Teléfono al que conviene escribirle a un paciente: el de su conversación de WhatsApp si ya existe (es el
     * formato exacto con el que el proveedor lo entrega, p. ej. con el "1" de México) o, si no, el que se recibió.
     * Se compara por los últimos 10 dígitos para reconocer el mismo número escrito de dos formas.
     */
    public String telefonoParaEscribir(Consultorio consultorio, String digitos) {
        ConversacionWhatsapp conv = conversacionPorNumero(consultorio, digitos);
        return conv == null ? digitos : conv.getTelefono();
    }

    /**
     * Guarda en la conversación del paciente un aviso que mandó el sistema (por ejemplo, la confirmación de una
     * reserva web), creando la conversación si no existía. Así el aviso se ve en Mensajes junto con el chat.
     */
    public void registrarAviso(Consultorio consultorio, String digitos, String nombre, String texto, String waId,
            boolean entregado) {
        ConversacionWhatsapp conv = conversacionPorNumero(consultorio, digitos);
        if (conv == null) {
            conv = new ConversacionWhatsapp();
            conv.setConsultorio(consultorio);
            conv.setTelefono(digitos);
            conv.setNombreContacto(nombre);
            conv.setPaciente(pacientePorTelefono(consultorio, digitos));
            // La conversación nace con el aviso; aún no hay mensaje del paciente.
            conv.setFechaUltimoEntrante(new Date());
            em.persist(conv);
            em.flush();
        }
        registrarSaliente(conv.getId(), texto, waId, true, entregado);
    }

    /**
     * Conversación del consultorio cuyo teléfono termina en los mismos 10 dígitos; nula si no hay ninguna
     * o si el número tiene menos de 10 dígitos.
     */
    private ConversacionWhatsapp conversacionPorNumero(Consultorio consultorio, String digitos) {
        if (consultorio == null || digitos == null || digitos.length() < 10) {
            return null;
        }
        List<ConversacionWhatsapp> r = em.createQuery("SELECT c FROM ConversacionWhatsapp c WHERE c.consultorio = :c "
                + "AND c.telefono LIKE :sufijo ORDER BY c.fechaUltimoEntrante DESC", ConversacionWhatsapp.class)
                .setParameter("c", consultorio).setParameter("sufijo", "%" + digitos.substring(digitos.length() - 10))
                .setMaxResults(1).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** Últimos mensajes de la conversación en orden cronológico, para dar contexto a la IA. */
    public List<TurnoConversacion> historial(Long conversacionId, int maximo) {
        ConversacionWhatsapp conv = em.find(ConversacionWhatsapp.class, conversacionId);
        if (conv == null) {
            return new ArrayList<>();
        }
        List<MensajeWhatsapp> recientes = em.createNamedQuery("MensajeWhatsapp.ultimos", MensajeWhatsapp.class)
                .setParameter("conversacion", conv).setMaxResults(maximo).getResultList();
        // La consulta trae los más nuevos primero (para limitar a 'maximo'); se invierten para dejarlos cronológicos.
        Collections.reverse(recientes);
        List<TurnoConversacion> turnos = new ArrayList<>(recientes.size());
        for (MensajeWhatsapp m : recientes) {
            turnos.add(new TurnoConversacion(m.getDireccion() == DireccionMensaje.ENTRANTE, m.getTexto()));
        }
        return turnos;
    }

    /**
     * Guarda una respuesta enviada al paciente. 'automatico' distingue lo que contestó el asistente de lo que
     * escribió una persona. El texto se recorta a 4096 caracteres, el máximo que admite WhatsApp por mensaje.
     */
    public void registrarSaliente(Long conversacionId, String texto, String waMessageId, boolean automatico) {
        registrarSaliente(conversacionId, texto, waMessageId, automatico, true);
    }

    /**
     * Igual que el anterior, pero indicando si el proveedor entregó el mensaje. En modo demostración se guarda la
     * respuesta aunque no se haya entregado, para ver en el panel cómo contestó el asistente.
     */
    public void registrarSaliente(Long conversacionId, String texto, String waMessageId, boolean automatico,
            boolean entregado) {
        ConversacionWhatsapp conv = em.find(ConversacionWhatsapp.class, conversacionId);
        if (conv == null) {
            return;
        }
        Date ahora = new Date();
        MensajeWhatsapp mensaje = new MensajeWhatsapp();
        mensaje.setConversacion(conv);
        mensaje.setDireccion(DireccionMensaje.SALIENTE);
        mensaje.setTexto(texto.length() > 4096 ? texto.substring(0, 4096) : texto);
        mensaje.setWaMessageId(waMessageId);
        mensaje.setAutomatico(automatico);
        mensaje.setNoEntregado(entregado ? null : Boolean.TRUE);
        mensaje.setFecha(ahora);
        em.persist(mensaje);
        conv.setFechaUltimoSaliente(ahora);
    }

    /** Pasa la conversación a una persona. Si ya estaba derivada y vigente, conserva el primer motivo. */
    public void derivar(Long conversacionId, MotivoDerivacion motivo) {
        ConversacionWhatsapp conv = em.find(ConversacionWhatsapp.class, conversacionId, LockModeType.PESSIMISTIC_WRITE);
        if (conv == null) {
            return;
        }
        Date ahora = new Date();
        // Ya derivada y dentro del plazo: no se reinicia el reloj de 24 h ni se cambia el motivo original.
        if (conv.getEstado() == EstadoConversacion.REQUIERE_HUMANO && derivacionVigente(conv.getDerivadaEn(), ahora)) {
            return;
        }
        conv.setEstado(EstadoConversacion.REQUIERE_HUMANO);
        conv.setMotivoDerivacion(motivo);
        conv.setDerivadaEn(ahora);
    }

    /** Conversaciones que esperan a una persona, la que lleva más tiempo esperando primero (HU-40). */
    public List<ConversacionWhatsapp> pendientes(Consultorio consultorio) {
        if (consultorio == null) {
            return new ArrayList<>();
        }
        return em.createNamedQuery("ConversacionWhatsapp.pendientes", ConversacionWhatsapp.class)
                .setParameter("consultorio", consultorio).getResultList();
    }

    /** Número de conversaciones que esperan a una persona (contador del menú del panel). */
    public long contarPendientes(Consultorio consultorio) {
        if (consultorio == null) {
            return 0;
        }
        return em.createNamedQuery("ConversacionWhatsapp.contarPendientes", Long.class)
                .setParameter("consultorio", consultorio).getSingleResult();
    }

    /**
     * Fija el paso del flujo de cita en curso (HU-30 a HU-34): la etapa, la cita que se maneja, las opciones
     * numeradas ofrecidas y hasta cuándo sigue vigente. Las opciones se guardan como instantes en milisegundos.
     */
    public void fijarEtapa(Long conversacionId, EtapaWa etapa, Long citaId, List<Date> opciones, Date expira) {
        ConversacionWhatsapp conv = em.find(ConversacionWhatsapp.class, conversacionId);
        if (conv == null) {
            return;
        }
        conv.setEtapa(etapa);
        conv.setCitaEnCurso(citaId);
        conv.setExpiraEtapa(expira);
        StringBuilder texto = new StringBuilder();
        if (opciones != null) {
            for (Date d : opciones) {
                texto.append(texto.length() == 0 ? "" : ",").append(d.getTime());
            }
        }
        conv.setOpcionesCita(texto.length() == 0 ? null : texto.toString());
    }

    /** Termina el flujo de cita en curso; la conversación vuelve a la atención normal del asistente. */
    public void limpiarEtapa(Long conversacionId) {
        fijarEtapa(conversacionId, EtapaWa.NINGUNA, null, null, null);
    }

    /** Conversación de WhatsApp vinculada a un paciente, la más reciente; nula si nunca nos escribió. */
    public ConversacionWhatsapp dePaciente(Paciente paciente) {
        List<ConversacionWhatsapp> r = em.createNamedQuery("ConversacionWhatsapp.dePaciente", ConversacionWhatsapp.class)
                .setParameter("paciente", paciente).setMaxResults(1).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /**
     * Retira la conversación de la bandeja: la marca como atendida, sale de Por atender y el asistente vuelve a
     * contestar. Verifica que sea del consultorio del usuario y la bloquea para escribir.
     */
    public void marcarAtendida(Long conversacionId, Consultorio consultorio) {
        ConversacionWhatsapp conv = delConsultorio(conversacionId, consultorio, true);
        if (conv.getEstado() == EstadoConversacion.REQUIERE_HUMANO) {
            conv.setEstado(EstadoConversacion.ATENDIDA);
        }
    }

    /** Mensajes de una conversación del consultorio, en orden cronológico. */
    public List<MensajeWhatsapp> mensajes(Long conversacionId, Consultorio consultorio) {
        ConversacionWhatsapp conv = delConsultorio(conversacionId, consultorio, false);
        return em.createQuery("SELECT m FROM MensajeWhatsapp m WHERE m.conversacion = :c ORDER BY m.fecha, m.id",
                MensajeWhatsapp.class).setParameter("c", conv).setMaxResults(200).getResultList();
    }

    /**
     * Todas las conversaciones del consultorio (las que contestó el asistente, las derivadas y las atendidas),
     * con la de actividad más reciente primero. La usa la vista "Todas" de Mensajes.
     */
    public List<ConversacionWhatsapp> todas(Consultorio consultorio) {
        if (consultorio == null) {
            return new ArrayList<>();
        }
        return em.createQuery("SELECT c FROM ConversacionWhatsapp c WHERE c.consultorio = :consultorio "
                + "ORDER BY c.fechaUltimoEntrante DESC, c.id DESC", ConversacionWhatsapp.class)
                .setParameter("consultorio", consultorio).setMaxResults(200).getResultList();
    }

    /** Último mensaje de la conversación en cualquier dirección (para la vista previa de la lista). */
    public MensajeWhatsapp ultimoMensaje(ConversacionWhatsapp conv) {
        List<MensajeWhatsapp> r = em.createQuery("SELECT m FROM MensajeWhatsapp m WHERE m.conversacion = :c "
                + "ORDER BY m.fecha DESC, m.id DESC", MensajeWhatsapp.class).setParameter("c", conv).setMaxResults(1).getResultList();
        return r.isEmpty() ? null : r.get(0);
    }

    /** Texto del último mensaje que envió el paciente; cadena vacía si todavía no ha escrito. */
    public String ultimoMensajeDelPaciente(ConversacionWhatsapp conv) {
        List<MensajeWhatsapp> r = em.createQuery("SELECT m FROM MensajeWhatsapp m WHERE m.conversacion = :c "
                + "AND m.direccion = com.nutricion.entidades.DireccionMensaje.ENTRANTE ORDER BY m.fecha DESC, m.id DESC",
                MensajeWhatsapp.class).setParameter("c", conv).setMaxResults(1).getResultList();
        return r.isEmpty() ? "" : r.get(0).getTexto();
    }

    /** true si la derivación ocurrió hace menos de HORAS_DERIVACION horas (3 600 000 ms por hora). */
    static boolean derivacionVigente(Date derivadaEn, Date ahora) {
        return derivadaEn != null && ahora.getTime() - derivadaEn.getTime() < HORAS_DERIVACION * 3_600_000L;
    }

    /** Busca una conversación por id y lanza error si no pertenece al consultorio indicado. */
    // Seguridad multiconsultorio: busca la conversación y comprueba que pertenezca al consultorio de quien la
    // pide; así un usuario no puede leer ni modificar chats de otro consultorio cambiando el id en la petición.
    private ConversacionWhatsapp delConsultorio(Long id, Consultorio consultorio, boolean bloquear) {
        ConversacionWhatsapp conv = id == null ? null
                : (bloquear ? em.find(ConversacionWhatsapp.class, id, LockModeType.PESSIMISTIC_WRITE)
                        : em.find(ConversacionWhatsapp.class, id));
        if (conv == null || consultorio == null || !conv.getConsultorio().equals(consultorio)) {
            throw new ReglaNegocioException("La conversación no pertenece a este consultorio.");
        }
        return conv;
    }

    /** Solo vincula si hay exactamente un paciente con esos últimos 10 dígitos; ante la duda, no vincula. */
    // Se comparan los últimos 10 dígitos porque WhatsApp manda el número con lada internacional (p. ej. 52...)
    // y en el expediente suele estar a 10 dígitos. Se piden como máximo 2 resultados: basta para saber si es único.
    private Paciente pacientePorTelefono(Consultorio consultorio, String telefono) {
        if (telefono.length() < 10) {
            return null;
        }
        List<Paciente> r = em.createQuery("SELECT p FROM Paciente p WHERE p.consultorio = :c AND p.telefono LIKE :sufijo",
                Paciente.class).setParameter("c", consultorio)
                .setParameter("sufijo", "%" + telefono.substring(telefono.length() - 10)).setMaxResults(2).getResultList();
        return r.size() == 1 ? r.get(0) : null;
    }
}
