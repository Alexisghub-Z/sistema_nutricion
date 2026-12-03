package com.nutricion.servicios;

import com.nutricion.asistente.BaseConocimiento.DatosConsultorio;
import com.nutricion.asistente.ConfiguracionAsistente;
import com.nutricion.asistente.DecisionAsistente;
import com.nutricion.asistente.DecisionAsistente.Accion;
import com.nutricion.asistente.DecisionAsistente.Decision;
import com.nutricion.asistente.DetectorTemasClinicos;
import com.nutricion.asistente.IaClient;
import com.nutricion.asistente.MensajeEntrante;
import com.nutricion.asistente.TurnoConversacion;
import com.nutricion.asistente.WhatsappClient;
import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.HorarioLaboral;
import com.nutricion.entidades.MotivoDerivacion;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.Asynchronous;
import javax.ejb.EJB;
import javax.ejb.EJBException;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

/**
 * ORQUESTADOR del asistente de WhatsApp (HU-35, HU-36, HU-40).
 *
 * Qué hicimos: separamos el asistente en tres capas para poder explicarlo y probarlo:
 *  1. Esta clase (EJB) hace los pasos con efectos: guardar en la base, enviar por WhatsApp.
 *  2. {@link DecisionAsistente} (Java puro, sin base ni red) decide qué responder.
 *  3. {@link IaClient} / {@link WhatsappClient} hablan con los servicios externos.
 *
 * Flujo de un mensaje real:
 *   Meta -> WebhookWhatsapp (valida la firma) -> procesar() [asíncrono] -> atender():
 *   registrar mensaje -> armar historial -> decidir -> (derivar si toca) -> enviar -> guardar la respuesta.
 *
 * Por qué @Asynchronous: Meta exige respuesta HTTP rápida al webhook; la IA puede tardar segundos.
 * Por qué NOT_SUPPORTED: no mantener una transacción (y bloqueos en MySQL) abierta mientras se espera a la red.
 *
 * Atiende los mensajes de WhatsApp. El webhook lo invoca y responde de inmediato a Meta: el trabajo
 * (guardar, decidir, consultar a la IA y enviar) ocurre aparte. Las llamadas de red van fuera de
 * transacción para no mantener bloqueos en la base mientras se espera a un tercero.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class AsistenteWhatsapp {

    private static final Logger LOG = Logger.getLogger(AsistenteWhatsapp.class.getName());
    // Cuántos mensajes previos se dan a la IA como contexto: suficientes para entender la plática, sin gastar tokens de más.
    private static final int MENSAJES_DE_CONTEXTO = 8;

    @EJB
    private ConsultorioFacade consultorios;

    @EJB
    private ConversacionFacade conversaciones;

    @EJB
    private DisponibilidadService disponibilidad;

    @EJB
    private AgendaWhatsapp agenda;

    /**
     * Punto de entrada del webhook. Se ejecuta en otro hilo; ningún error sale de aquí.
     * Con @Asynchronous el contenedor regresa el control al webhook de inmediato (método void) y ejecuta
     * este método en un hilo de su propio pool, así el webhook puede responder 200 a Meta sin esperar.
     * En el log solo se escribe el tipo de excepción, nunca el texto del mensaje (puede tener datos de salud).
     */
    @Asynchronous
    public void procesar(MensajeEntrante mensaje) {
        try {
            atender(mensaje);
        } catch (RuntimeException e) {
            // Nunca se propaga: un fallo de este mensaje no debe afectar al siguiente.
            LOG.log(Level.SEVERE, "No se pudo atender un mensaje de WhatsApp ({0}).", e.getClass().getSimpleName());
        }
    }

    /** Los seis pasos de atención de un mensaje (visibilidad de paquete para poder probarlo directamente). */
    void atender(MensajeEntrante mensaje) {
        // 1) ¿De qué consultorio es este número? Sin consultorio activo no hay a quién atribuir el chat.
        Consultorio consultorio = consultorioDelNumero();
        if (consultorio == null) {
            LOG.warning("No hay un consultorio activo que atienda el número de WhatsApp.");
            return;
        }
        // 2) Guardar el mensaje. Si la conversación ya está derivada a una persona, 'isResponder' es false
        //    y el asistente guarda silencio (no le contesta al paciente encima del nutriólogo).
        ConversacionFacade.Entrada entrada = registrar(consultorio, mensaje);
        // entrada == null: el mensaje es un reenvío duplicado de Meta y ya se atendió antes.
        // En modo siempreIa se contesta aunque la conversación se hubiera derivado antes.
        if (entrada == null || (!entrada.isResponder() && !ConfiguracionAsistente.siempreIa())) {
            return;
        }
        Long id = entrada.getConversacionId();
        // 2b) HU-30 a HU-34: si la conversación está en un flujo de cita, o el paciente pide agendar, cambiar o
        //     cancelar, el flujo de citas responde. Lo clínico y las peticiones de hablar con alguien nunca entran aquí.
        String texto = mensaje.getTexto();
        if (!DetectorTemasClinicos.esClinico(texto) && !DetectorTemasClinicos.pidePersona(texto)
                && agenda.atiende(consultorio, id, texto)) {
            return;
        }
        // 3) Contexto: los últimos mensajes sirven a la IA para entender respuestas cortas ("sí", "el lunes").
        List<TurnoConversacion> historial = conversaciones.historial(id, MENSAJES_DE_CONTEXTO);
        DatosConsultorio datos = datosDe(consultorio);
        // 4) Decidir (reglas primero, IA al final). IaClient.configurado() es null si no hay API key:
        //    en ese caso solo responden reglas/FAQ y lo demás se deriva.
        Decision decision = DecisionAsistente.decidir(mensaje.getTexto(), datos, historial,
                IaClient.configurado(), ConfiguracionAsistente.umbral(), ConfiguracionAsistente.siempreIa());
        // 5) Si hay que pasar con una persona, se marca ANTES de enviar: aunque el envío falle, queda en la bandeja.
        if (decision.getAccion() == Accion.DERIVAR) {
            conversaciones.derivar(id, decision.getMotivo());
        }
        // 6) Enviar. Aun al derivar se le manda un texto al paciente ("una persona te atenderá...").
        String waId = WhatsappClient.enviarTexto(mensaje.getDesde(), decision.getTexto());
        if (waId == null && ConfiguracionAsistente.modoDemo()) {
            // Modo demostración: se guarda la respuesta marcada como no entregada y el asistente sigue atendiendo.
            conversaciones.registrarSaliente(id, decision.getTexto(), null, true, false);
            return;
        }
        if (waId == null) {
            // Nadie le respondió al paciente: que una persona lo vea en la bandeja.
            conversaciones.derivar(id, MotivoDerivacion.FALLO_TECNICO);
            return;
        }
        conversaciones.registrarSaliente(id, decision.getTexto(), waId, true);
    }

    /**
     * Modo prueba (pantalla Simulador): usa EXACTAMENTE la misma decisión que el servicio real,
     * así lo que se ve en el simulador es lo que haría WhatsApp. Lo que cambia es que no persiste ni envía.
     * Sin guardar nada ni enviar nada por WhatsApp. El último turno del historial es el del paciente.
     */
    public Decision simular(Consultorio consultorio, List<TurnoConversacion> historial, String texto) {
        return DecisionAsistente.decidir(texto, datosDe(consultorio), historial,
                IaClient.configurado(), ConfiguracionAsistente.umbral(), ConfiguracionAsistente.siempreIa());
    }

    /** Indica a la interfaz si hay proveedor de IA configurado (para avisar que solo funcionan reglas y FAQ). */
    public boolean iaConfigurada() {
        return ConfiguracionAsistente.iaConfigurada();
    }

    /** Un segundo intento cubre la carrera de dos primeros mensajes del mismo teléfono al mismo tiempo. */
    private ConversacionFacade.Entrada registrar(Consultorio consultorio, MensajeEntrante mensaje) {
        try {
            return conversaciones.registrarEntrante(consultorio, mensaje);
        } catch (EJBException e) {
            // Si dos hilos crean la misma conversación a la vez, uno falla por la restricción única y su
            // transacción se revierte. Al reintentar, la conversación ya existe y el mensaje se registra en ella.
            return conversaciones.registrarEntrante(consultorio, mensaje);
        }
    }

    /** Consultorio que atiende el número. Con un solo número de WhatsApp se configura por slug; si no, el primero activo. */
    Consultorio consultorioDelNumero() {
        String slug = ConfiguracionAsistente.whatsapp("consultorio");
        if (!slug.isEmpty()) {
            Consultorio c = consultorios.porSlug(slug);
            return c != null && c.isActivo() ? c : null;
        }
        List<Consultorio> activos = consultorios.activos();
        return activos.isEmpty() ? null : activos.get(0);
    }

    /**
     * Arma los datos públicos del consultorio que el asistente puede decir (nombre, dirección, teléfono,
     * correo, horario activo y enlace de reservación en línea). Solo datos del negocio, nunca de pacientes.
     */
    DatosConsultorio datosDe(Consultorio c) {
        List<String> horario = new ArrayList<>();
        for (HorarioLaboral h : disponibilidad.listarHorarios(c)) {
            if (h.isActivo()) {
                horario.add(h.getNombreDia() + ": " + h.getHoraInicio() + " a " + h.getHoraFin());
            }
        }
        String base = ConfiguracionAsistente.urlPublica();
        String reserva = base.isEmpty() ? "" : base + "/reservar.xhtml?c=" + c.getSlug();
        return new DatosConsultorio(c.getNombre(), c.getDireccion(), c.getTelefono(), c.getEmail(), horario, reserva);
    }
}
