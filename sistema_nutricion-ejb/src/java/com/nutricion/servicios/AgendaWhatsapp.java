package com.nutricion.servicios;

import com.nutricion.asistente.FlujoCitasWa;
import com.nutricion.asistente.FlujoCitasWa.Intencion;
import com.nutricion.asistente.ConfiguracionAsistente;
import com.nutricion.asistente.WhatsappClient;
import com.nutricion.entidades.Cita;
import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.ConversacionWhatsapp;
import com.nutricion.entidades.EstadoCita;
import com.nutricion.entidades.EtapaWa;
import com.nutricion.entidades.OrigenCita;
import com.nutricion.entidades.Paciente;
import com.nutricion.util.ReglaNegocioException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.Stateless;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

/**
 * Agendar, cambiar y cancelar citas por WhatsApp, con confirmación en dos pasos y recordatorios (HU-30 a HU-34).
 *
 * El paciente responde con números y SÍ/NO: nada de interpretar fechas en texto libre. Cada paso se guarda en la
 * conversación ({@code EtapaWa}), así un mensaje de seguimiento sabe a qué respondía. Las citas nuevas nacen
 * APARTADAS con el plazo del consultorio; si el paciente no confirma a tiempo, el temporizador ya existente las
 * libera. Las reglas de horario y empalmes son las de la agenda interna ({@link CitaFacade#guardar}).
 *
 * NOT_SUPPORTED como el asistente: cada llamada a una fachada abre su propia transacción.
 */
@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class AgendaWhatsapp {

    private static final Logger LOG = Logger.getLogger(AgendaWhatsapp.class.getName());
    // Cuántos días y horas se ofrecen en cada menú: con más opciones un mensaje de WhatsApp se vuelve difícil de leer.
    private static final int MAX_DIAS = 5;
    private static final int MAX_HORAS = 6;
    // Días hacia adelante que se revisan al buscar horarios libres.
    private static final int DIAS_A_REVISAR = 14;
    // Tiempo para responder un menú o una confirmación de cambio (las citas apartadas usan su propio plazo).
    private static final int MINUTOS_RESPUESTA = 15;

    @EJB
    private ConversacionFacade conversaciones;

    @EJB
    private CitaFacade citas;

    @EJB
    private DisponibilidadService disponibilidad;

    /**
     * Atiende el mensaje si pertenece a un flujo de cita. Devuelve true si ya contestó (y el asistente no debe
     * seguir); false si el mensaje es una pregunta normal que debe pasar por la decisión habitual.
     */
    public boolean atiende(Consultorio consultorio, Long conversacionId, String texto) {
        ConversacionWhatsapp conv = conversaciones.find(conversacionId);
        if (conv == null) {
            return false;
        }
        Date ahora = new Date();
        EtapaWa etapa = conv.getEtapa() == null ? EtapaWa.NINGUNA : conv.getEtapa();
        if (etapa != EtapaWa.NINGUNA) {
            boolean vencido = conv.getExpiraEtapa() != null && ahora.after(conv.getExpiraEtapa());
            if (!vencido) {
                continuar(consultorio, conv, etapa, texto);
                return true;
            }
            conversaciones.limpiarEtapa(conversacionId);
            if (etapa == EtapaWa.AGENDA_CONFIRMAR) {
                // El apartado venció: el temporizador ya lo liberó. Se le avisa para que no crea que sigue apartado.
                enviar(conv, "Tu apartado venció y el horario ya se liberó. Escribe «agendar» para intentarlo otra vez.");
                return true;
            }
        }
        Intencion intencion = FlujoCitasWa.intencion(texto);
        // Sin paciente identificado no se puede tocar su agenda: la conversación sigue el camino de siempre (persona).
        if (intencion == Intencion.NINGUNA || conv.getPaciente() == null) {
            return false;
        }
        switch (intencion) {
            case AGENDAR:
                iniciarAgendar(consultorio, conv);
                return true;
            case REAGENDAR:
                iniciarCambio(consultorio, conv, EtapaWa.REAGENDA_DIA, "Vas a cambiar tu cita");
                return true;
            case CANCELAR:
                iniciarCancelar(consultorio, conv);
                return true;
            default:
                return false;
        }
    }

    /**
     * Recordatorios por WhatsApp (HU-33): 24 h antes, con SÍ para confirmar o NO para cancelar, y 1 h antes solo
     * si la cita sigue confirmada. Lo llama el temporizador cada minuto. Una vez por cita y tipo.
     */
    public void recordatorios(Consultorio consultorio) {
        Date ahora = new Date();
        List<Cita> proximas = citas.entreFechas(ahora, Fechas.sumarMinutos(ahora, 24 * 60 + 1), consultorio);
        for (Cita cita : proximas) {
            if (cita.getEstado() != EstadoCita.PENDIENTE && cita.getEstado() != EstadoCita.CONFIRMADA) {
                continue;
            }
            // Sin conversación no sabemos el teléfono del paciente con código de país: no se puede avisar.
            ConversacionWhatsapp conv = conversaciones.dePaciente(cita.getPaciente());
            if (conv == null) {
                continue;
            }
            long minutos = (cita.getFechaHora().getTime() - ahora.getTime()) / 60000L;
            try {
                EtapaWa etapa = conv.getEtapa() == null ? EtapaWa.NINGUNA : conv.getEtapa();
                // Recordatorio de 24 h: entre 24 h y 1 h antes, una sola vez, y sin interrumpir otro flujo del paciente.
                if (cita.getAvisoWa24() == null && minutos <= 24 * 60 && minutos > 60 && etapa == EtapaWa.NINGUNA) {
                    String texto = "Recordatorio: tienes cita el " + fmtFecha(cita.getFechaHora())
                            + ". Responde SÍ para confirmarla o NO para cancelarla.";
                    if (enviarRecordatorio(conv, texto, ConfiguracionAsistente.whatsapp("plantillaRecordatorio24"),
                            fmtFecha(cita.getFechaHora()))) {
                        conversaciones.fijarEtapa(conv.getId(), EtapaWa.RECORDATORIO_24, cita.getId(), null,
                                cita.getFechaHora());
                        citas.marcarAvisoWhatsapp(cita.getId(), true, ahora);
                    }
                }
                if (cita.getAvisoWa1() == null && minutos <= 60 && minutos > 0
                        && cita.getEstado() == EstadoCita.CONFIRMADA) {
                    String texto = "Tu cita es en una hora, a las " + fmtHora(cita.getFechaHora()) + ". Te esperamos.";
                    if (enviarRecordatorio(conv, texto, ConfiguracionAsistente.whatsapp("plantillaRecordatorio1"),
                            fmtHora(cita.getFechaHora()))) {
                        citas.marcarAvisoWhatsapp(cita.getId(), false, ahora);
                    }
                }
            } catch (RuntimeException e) {
                // Un fallo con una cita no detiene los recordatorios de las demás. Solo se registra el tipo de error.
                LOG.log(Level.WARNING, "No se pudo enviar un recordatorio por WhatsApp ({0}).",
                        e.getClass().getSimpleName());
            }
        }
    }

    // ---------- inicio de cada flujo ----------

    /** Inicia el flujo de agendar: ofrece los días con horario libre y guarda el paso AGENDA_DIA. */
    private void iniciarAgendar(Consultorio consultorio, ConversacionWhatsapp conv) {
        List<Date> dias = diasConHorario(consultorio);
        if (dias.isEmpty()) {
            enviar(conv, "Por ahora no hay horarios libres para agendar por WhatsApp. Intenta de nuevo más tarde o usa el enlace de reservación.");
            return;
        }
        conversaciones.fijarEtapa(conv.getId(), EtapaWa.AGENDA_DIA, null, dias, expiraEn(MINUTOS_RESPUESTA));
        enviar(conv, "¿Qué día te gustaría? Responde con el número:\n" + menu(dias, true));
    }

    /** Inicia reagendar o cambiar la próxima cita: ofrece los días libres y guarda esa cita en el paso indicado. */
    private void iniciarCambio(Consultorio consultorio, ConversacionWhatsapp conv, EtapaWa etapa, String encabezado) {
        Cita actual = citas.siguienteDePaciente(conv.getPaciente());
        if (actual == null) {
            enviar(conv, "No encontré una cita próxima a tu nombre. Escribe «agendar» si quieres apartar una.");
            return;
        }
        List<Date> dias = diasConHorario(consultorio);
        if (dias.isEmpty()) {
            enviar(conv, "Por ahora no hay horarios libres para cambiar tu cita. Intenta más tarde.");
            return;
        }
        conversaciones.fijarEtapa(conv.getId(), etapa, actual.getId(), dias, expiraEn(MINUTOS_RESPUESTA));
        enviar(conv, encabezado + " del " + fmtFecha(actual.getFechaHora())
                + ". ¿Qué día prefieres? Responde con el número:\n" + menu(dias, true));
    }

    /** Pide confirmación SÍ/NO para cancelar la próxima cita del paciente. */
    private void iniciarCancelar(Consultorio consultorio, ConversacionWhatsapp conv) {
        Cita proxima = citas.siguienteDePaciente(conv.getPaciente());
        if (proxima == null) {
            enviar(conv, "No encontré una cita próxima a tu nombre.");
            return;
        }
        conversaciones.fijarEtapa(conv.getId(), EtapaWa.CANCELAR_CONFIRMAR, proxima.getId(), null,
                expiraEn(MINUTOS_RESPUESTA));
        enviar(conv, "¿Cancelo tu cita del " + fmtFecha(proxima.getFechaHora())
                + "? Responde SÍ para cancelarla o NO para conservarla.");
    }

    // ---------- continuar un flujo ----------

    /**
     * Enruta la respuesta del paciente según el paso en curso. Si una regla de negocio falla (horario ocupado,
     * cita no válida), termina el flujo y le envía el mensaje de la regla.
     */
    private void continuar(Consultorio consultorio, ConversacionWhatsapp conv, EtapaWa etapa, String texto) {
        try {
            switch (etapa) {
                case AGENDA_DIA:
                    elegirDia(consultorio, conv, texto, EtapaWa.AGENDA_HORA);
                    break;
                case REAGENDA_DIA:
                    elegirDia(consultorio, conv, texto, EtapaWa.REAGENDA_HORA);
                    break;
                case AGENDA_HORA:
                    elegirHoraAgendar(consultorio, conv, texto);
                    break;
                case REAGENDA_HORA:
                    elegirHoraCambiar(consultorio, conv, texto);
                    break;
                case AGENDA_CONFIRMAR:
                    confirmarAgendar(consultorio, conv, texto);
                    break;
                case REAGENDA_CONFIRMAR:
                    confirmarCambiar(consultorio, conv, texto);
                    break;
                case CANCELAR_CONFIRMAR:
                    confirmarCancelar(consultorio, conv, texto);
                    break;
                case RECORDATORIO_24:
                    respuestaRecordatorio(consultorio, conv, texto);
                    break;
                default:
                    conversaciones.limpiarEtapa(conv.getId());
            }
        } catch (ReglaNegocioException e) {
            // Mensajes de la propia regla (horario ocupado, cita no válida...): se le dicen al paciente tal cual.
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, e.getMessage());
        }
    }

    /** Procesa el número del día elegido, busca sus horarios libres y ofrece hasta MAX_HORAS opciones. */
    private void elegirDia(Consultorio consultorio, ConversacionWhatsapp conv, String texto, EtapaWa siguiente) {
        List<Date> dias = opciones(conv);
        int n = FlujoCitasWa.opcion(texto, dias.size());
        if (n < 0) {
            enviar(conv, "Responde con el número del día (del 1 al " + dias.size() + ").");
            return;
        }
        Date dia = dias.get(n - 1);
        List<Date> horas = disponibilidad.slotsDisponibles(dia, consultorio);
        if (horas.isEmpty()) {
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, "Ese día ya no tiene horarios libres. Escribe «agendar» para ver otros días.");
            return;
        }
        List<Date> ofrecidas = horas.subList(0, Math.min(MAX_HORAS, horas.size()));
        conversaciones.fijarEtapa(conv.getId(), siguiente, conv.getCitaEnCurso(), ofrecidas, expiraEn(MINUTOS_RESPUESTA));
        enviar(conv, "Horarios libres el " + fmtDia(dia) + ". Responde con el número:\n" + menu(ofrecidas, false));
    }

    /** Crea la cita apartada con el horario elegido (con plazo de confirmación) y pide la confirmación SÍ/NO. */
    private void elegirHoraAgendar(Consultorio consultorio, ConversacionWhatsapp conv, String texto) {
        List<Date> horas = opciones(conv);
        int n = FlujoCitasWa.opcion(texto, horas.size());
        if (n < 0) {
            enviar(conv, "Responde con el número del horario (del 1 al " + horas.size() + ").");
            return;
        }
        Date hora = horas.get(n - 1);
        int duracion = disponibilidad.obtenerConfiguracion(consultorio).getDuracionConsultaMin();
        Cita nueva = new Cita();
        nueva.setPaciente(conv.getPaciente());
        nueva.setFechaHora(hora);
        nueva.setDuracionMinutos(duracion);
        nueva.setMotivo("Cita agendada por WhatsApp");
        nueva.setEstado(EstadoCita.APARTADA);
        nueva.setOrigen(OrigenCita.WHATSAPP);
        // guardar revalida horario y empalmes; si otra persona tomó la hora, lanza ReglaNegocioException.
        Cita apartada = citas.guardar(nueva, consultorio);
        conversaciones.fijarEtapa(conv.getId(), EtapaWa.AGENDA_CONFIRMAR, apartada.getId(), null,
                apartada.getExpiraApartado());
        enviar(conv, "Apartamos tu cita para el " + fmtFecha(hora) + ". Responde SÍ para confirmarla o NO para cancelarla. "
                + "Tienes " + minutosRestantes(apartada.getExpiraApartado()) + " minutos para confirmar.");
    }

    /** Guarda el nuevo horario elegido para el cambio y pide la confirmación SÍ/NO. Aún no mueve la cita. */
    private void elegirHoraCambiar(Consultorio consultorio, ConversacionWhatsapp conv, String texto) {
        List<Date> horas = opciones(conv);
        int n = FlujoCitasWa.opcion(texto, horas.size());
        if (n < 0) {
            enviar(conv, "Responde con el número del horario (del 1 al " + horas.size() + ").");
            return;
        }
        Date hora = horas.get(n - 1);
        conversaciones.fijarEtapa(conv.getId(), EtapaWa.REAGENDA_CONFIRMAR, conv.getCitaEnCurso(),
                java.util.Collections.singletonList(hora), expiraEn(MINUTOS_RESPUESTA));
        enviar(conv, "¿Cambiamos tu cita al " + fmtFecha(hora) + "? Responde SÍ para confirmar o NO para conservar la anterior.");
    }

    /** Segundo paso de una cita apartada: SÍ la confirma, NO la cancela; cualquier otro texto vuelve a preguntar. */
    private void confirmarAgendar(Consultorio consultorio, ConversacionWhatsapp conv, String texto) {
        Long citaId = conv.getCitaEnCurso();
        Cita cita = citas.delConsultorio(citaId, consultorio);
        if (cita == null || cita.getEstado() != EstadoCita.APARTADA) {
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, "Tu apartado ya no está vigente. Escribe «agendar» para intentarlo otra vez.");
            return;
        }
        if (FlujoCitasWa.esSi(texto)) {
            // Segundo paso de confirmación (HU-32): la cita pasa a confirmada y ya no vence.
            citas.cambiarEstado(citaId, EstadoCita.CONFIRMADA, consultorio);
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, "Listo, tu cita quedó confirmada para el " + fmtFecha(cita.getFechaHora()) + ".");
        } else if (FlujoCitasWa.esNo(texto)) {
            citas.cambiarEstado(citaId, EstadoCita.CANCELADA, consultorio);
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, "Cancelamos el apartado. Escribe «agendar» cuando quieras elegir otro horario.");
        } else {
            enviar(conv, "Responde SÍ para confirmar tu cita o NO para cancelarla.");
        }
    }

    /** Aplica el cambio de horario si el paciente responde SÍ; con NO conserva la cita como estaba. */
    private void confirmarCambiar(Consultorio consultorio, ConversacionWhatsapp conv, String texto) {
        Long citaId = conv.getCitaEnCurso();
        if (FlujoCitasWa.esSi(texto)) {
            Cita cita = citas.delConsultorio(citaId, consultorio);
            // La única opción guardada en el paso anterior es el nuevo horario que se eligió.
            Date nueva = opciones(conv).get(0);
            if (cita == null) {
                conversaciones.limpiarEtapa(conv.getId());
                enviar(conv, "No encontré tu cita. Intenta de nuevo más tarde.");
                return;
            }
            Date anterior = cita.getFechaHora();
            cita.setFechaHora(nueva);
            // guardar revalida el horario y los empalmes con la nueva hora antes de guardar.
            citas.guardar(cita, consultorio);
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, "Listo, tu cita pasó del " + fmtFecha(anterior) + " al " + fmtFecha(nueva) + ".");
        } else if (FlujoCitasWa.esNo(texto)) {
            Cita cita = citas.delConsultorio(citaId, consultorio);
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, "Conservamos tu cita"
                    + (cita == null ? "." : " del " + fmtFecha(cita.getFechaHora()) + "."));
        } else {
            enviar(conv, "Responde SÍ para cambiar tu cita o NO para conservarla.");
        }
    }

    /** Cancela la próxima cita si el paciente responde SÍ; con NO la conserva. */
    private void confirmarCancelar(Consultorio consultorio, ConversacionWhatsapp conv, String texto) {
        Long citaId = conv.getCitaEnCurso();
        Cita cita = citas.delConsultorio(citaId, consultorio);
        if (FlujoCitasWa.esSi(texto)) {
            if (cita != null) {
                citas.cambiarEstado(citaId, EstadoCita.CANCELADA, consultorio);
            }
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, "Cancelamos tu cita" + (cita == null ? "." : " del " + fmtFecha(cita.getFechaHora())
                    + ". El horario queda libre; escribe «agendar» si quieres otro.") );
        } else if (FlujoCitasWa.esNo(texto)) {
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, "Conservamos tu cita" + (cita == null ? "." : " del " + fmtFecha(cita.getFechaHora()) + "."));
        } else {
            enviar(conv, "Responde SÍ para cancelar tu cita o NO para conservarla.");
        }
    }

    /** Respuesta al recordatorio de 24 h: SÍ confirma la cita y NO la cancela. */
    private void respuestaRecordatorio(Consultorio consultorio, ConversacionWhatsapp conv, String texto) {
        Long citaId = conv.getCitaEnCurso();
        if (FlujoCitasWa.esSi(texto)) {
            citas.cambiarEstado(citaId, EstadoCita.CONFIRMADA, consultorio);
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, "Gracias, tu cita quedó confirmada. Te esperamos.");
        } else if (FlujoCitasWa.esNo(texto)) {
            citas.cambiarEstado(citaId, EstadoCita.CANCELADA, consultorio);
            conversaciones.limpiarEtapa(conv.getId());
            enviar(conv, "Cancelamos tu cita y el horario queda libre. Escribe «agendar» si quieres otro.");
        } else {
            enviar(conv, "Responde SÍ para confirmar tu cita o NO para cancelarla.");
        }
    }

    // ---------- apoyo ----------

    /** Hasta MAX_DIAS días de los próximos DIAS_A_REVISAR que tienen al menos un horario libre. */
    private List<Date> diasConHorario(Consultorio consultorio) {
        List<Date> dias = new ArrayList<>();
        Date hoy = Fechas.inicioDelDia(new Date());
        for (int k = 0; k < DIAS_A_REVISAR && dias.size() < MAX_DIAS; k++) {
            Date dia = Fechas.sumarDias(hoy, k);
            if (!disponibilidad.slotsDisponibles(dia, consultorio).isEmpty()) {
                dias.add(dia);
            }
        }
        return dias;
    }

    /** Opciones numeradas guardadas en la conversación (instantes en milisegundos). */
    private List<Date> opciones(ConversacionWhatsapp conv) {
        List<Date> lista = new ArrayList<>();
        String texto = conv.getOpcionesCita();
        if (texto == null || texto.isEmpty()) {
            return lista;
        }
        for (String parte : texto.split(",")) {
            lista.add(new Date(Long.parseLong(parte.trim())));
        }
        return lista;
    }

    /** Arma la lista numerada (1., 2., ...) de días u horas que se envía al paciente. */
    private static String menu(List<Date> opciones, boolean esDia) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < opciones.size(); i++) {
            sb.append(i + 1).append(". ").append(esDia ? fmtDia(opciones.get(i)) : fmtHora(opciones.get(i))).append('\n');
        }
        return sb.toString();
    }

    /** Envía el texto y lo guarda en la conversación. Devuelve false si WhatsApp no lo aceptó. */
    private boolean enviar(ConversacionWhatsapp conv, String texto) {
        String waId = WhatsappClient.enviarTexto(conv.getTelefono(), texto);
        if (waId == null && ConfiguracionAsistente.modoDemo()) {
            // Modo demostración: se guarda como no entregado y el flujo de citas continúa.
            conversaciones.registrarSaliente(conv.getId(), texto, null, true, false);
            return true;
        }
        if (waId == null) {
            LOG.warning("No se pudo enviar un mensaje del flujo de citas por WhatsApp.");
            return false;
        }
        conversaciones.registrarSaliente(conv.getId(), texto, waId, true);
        return true;
    }

    /** Ventana de conversación de WhatsApp: el texto libre solo llega dentro de 24 h del último mensaje del paciente. */
    private static final long VENTANA_MS = 24L * 60 * 60 * 1000;

    /**
     * Recordatorio (HU-33): texto libre si el paciente escribió en las últimas 24 h; fuera de esa ventana, la plantilla
     * aprobada con su parámetro. Sin plantilla configurada se intenta el texto, que puede no llegar.
     */
    private boolean enviarRecordatorio(ConversacionWhatsapp conv, String texto, String plantilla, String parametro) {
        Date ultimo = conv.getFechaUltimoEntrante();
        boolean dentroVentana = ultimo != null && System.currentTimeMillis() - ultimo.getTime() < VENTANA_MS;
        if (dentroVentana || plantilla.isEmpty()) {
            return enviar(conv, texto);
        }
        String waId = WhatsappClient.enviarPlantilla(conv.getTelefono(), plantilla, parametro);
        if (waId == null && ConfiguracionAsistente.modoDemo()) {
            conversaciones.registrarSaliente(conv.getId(), texto, null, true, false);
            return true;
        }
        if (waId == null) {
            LOG.warning("No se pudo enviar un recordatorio con plantilla por WhatsApp.");
            return false;
        }
        conversaciones.registrarSaliente(conv.getId(), texto, waId, true);
        return true;
    }

    /** Instante en que vence un paso del flujo, contado desde ahora. */
    private static Date expiraEn(int minutos) {
        return new Date(System.currentTimeMillis() + minutos * 60000L);
    }

    /** Minutos que faltan para que venza un apartado (mínimo 1), para avisárselos al paciente. */
    private static long minutosRestantes(Date expira) {
        if (expira == null) {
            return MINUTOS_RESPUESTA;
        }
        return Math.max(1L, (expira.getTime() - System.currentTimeMillis()) / 60000L);
    }

    /** Fecha y hora en español de México, por ejemplo «lunes 5 de enero a las 10:00». */
    private static String fmtFecha(Date d) {
        return new SimpleDateFormat("EEEE d 'de' MMMM 'a las' HH:mm", new Locale("es", "MX")).format(d);
    }

    /** Solo el día en español de México, por ejemplo «lunes 5 de enero», para los menús de días. */
    private static String fmtDia(Date d) {
        return new SimpleDateFormat("EEEE d 'de' MMMM", new Locale("es", "MX")).format(d);
    }

    /** Solo la hora (HH:mm), para los menús de horarios. */
    private static String fmtHora(Date d) {
        return new SimpleDateFormat("HH:mm", new Locale("es", "MX")).format(d);
    }
}
