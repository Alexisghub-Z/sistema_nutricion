package com.nutricion.servicios;

import com.nutricion.asistente.BaseConocimiento.DatosConsultorio;
import com.nutricion.asistente.ConfiguracionAsistente;
import com.nutricion.asistente.DecisionAsistente;
import com.nutricion.asistente.DecisionAsistente.Accion;
import com.nutricion.asistente.DecisionAsistente.Decision;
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
 * Atiende los mensajes de WhatsApp. El webhook lo invoca y responde de inmediato a Meta: el trabajo
 * (guardar, decidir, consultar a la IA y enviar) ocurre aparte. Las llamadas de red van fuera de
 * transacción para no mantener bloqueos en la base mientras se espera a un tercero.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class AsistenteWhatsapp {

    private static final Logger LOG = Logger.getLogger(AsistenteWhatsapp.class.getName());
    private static final int MENSAJES_DE_CONTEXTO = 8;

    @EJB
    private ConsultorioFacade consultorios;

    @EJB
    private ConversacionFacade conversaciones;

    @EJB
    private DisponibilidadService disponibilidad;

    @Asynchronous
    public void procesar(MensajeEntrante mensaje) {
        try {
            atender(mensaje);
        } catch (RuntimeException e) {
            // Nunca se propaga: un fallo de este mensaje no debe afectar al siguiente.
            LOG.log(Level.SEVERE, "No se pudo atender un mensaje de WhatsApp ({0}).", e.getClass().getSimpleName());
        }
    }

    void atender(MensajeEntrante mensaje) {
        Consultorio consultorio = consultorioDelNumero();
        if (consultorio == null) {
            LOG.warning("No hay un consultorio activo que atienda el número de WhatsApp.");
            return;
        }
        ConversacionFacade.Entrada entrada = registrar(consultorio, mensaje);
        if (entrada == null || !entrada.isResponder()) {
            return;
        }
        Long id = entrada.getConversacionId();
        List<TurnoConversacion> historial = conversaciones.historial(id, MENSAJES_DE_CONTEXTO);
        DatosConsultorio datos = datosDe(consultorio);
        Decision decision = DecisionAsistente.decidir(mensaje.getTexto(), datos, historial,
                IaClient.configurado(), ConfiguracionAsistente.umbral());
        if (decision.getAccion() == Accion.DERIVAR) {
            conversaciones.derivar(id, decision.getMotivo());
        }
        String waId = WhatsappClient.enviarTexto(mensaje.getDesde(), decision.getTexto());
        if (waId == null) {
            // Nadie le respondió al paciente: que una persona lo vea en la bandeja.
            conversaciones.derivar(id, MotivoDerivacion.FALLO_TECNICO);
            return;
        }
        conversaciones.registrarSaliente(id, decision.getTexto(), waId, true);
    }

    /**
     * Modo prueba: decide cómo respondería el asistente, con las mismas reglas y la misma IA que el
     * servicio real, pero sin guardar nada ni enviar nada por WhatsApp. El último turno es el del paciente.
     */
    public Decision simular(Consultorio consultorio, List<TurnoConversacion> historial, String texto) {
        return DecisionAsistente.decidir(texto, datosDe(consultorio), historial,
                IaClient.configurado(), ConfiguracionAsistente.umbral());
    }

    public boolean iaConfigurada() {
        return ConfiguracionAsistente.iaConfigurada();
    }

    /** Un segundo intento cubre la carrera de dos primeros mensajes del mismo teléfono al mismo tiempo. */
    private ConversacionFacade.Entrada registrar(Consultorio consultorio, MensajeEntrante mensaje) {
        try {
            return conversaciones.registrarEntrante(consultorio, mensaje);
        } catch (EJBException e) {
            return conversaciones.registrarEntrante(consultorio, mensaje);
        }
    }

    /** El consultorio indicado por {@code nutricion.whatsapp.consultorio}, o el primero activo. */
    Consultorio consultorioDelNumero() {
        String slug = ConfiguracionAsistente.whatsapp("consultorio");
        if (!slug.isEmpty()) {
            Consultorio c = consultorios.porSlug(slug);
            return c != null && c.isActivo() ? c : null;
        }
        List<Consultorio> activos = consultorios.activos();
        return activos.isEmpty() ? null : activos.get(0);
    }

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
