package com.nutricion.servicios;

import com.nutricion.entidades.BloqueoCalendario;
import com.nutricion.entidades.Cita;
import com.nutricion.entidades.Consultorio;
import com.nutricion.entidades.EstadoCita;
import com.nutricion.entidades.VinculoGoogleCalendar;
import com.nutricion.util.ConfiguracionGoogle;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.logging.Logger;
import javax.ejb.Asynchronous;
import javax.ejb.EJB;
import javax.ejb.Schedule;
import javax.ejb.Singleton;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

/**
 * SINCRONIZACIÓN CON GOOGLE CALENDAR (HU-16, HU-19). Lo que estamos integrando ahora.
 *
 * Dos sentidos, cada 5 minutos y por cada consultorio vinculado:
 *   Google -> NutriVida: los eventos AJENOS ocupados del calendario del nutriólogo se guardan como
 *       BloqueoCalendario; la reservación pública (HU-19) no ofrece esos horarios.
 *   NutriVida -> Google: las citas activas (pendiente, confirmada, apartada) se publican como eventos
 *       "Consulta NutriVida" SIN datos del paciente (privacidad); si se reagenda, el evento se actualiza,
 *       y si se cancela o desaparece, se borra.
 *
 * Cómo distinguimos nuestros eventos de los del nutriólogo: el id del evento empieza con "nv<marca>v..."
 * y lleva una marca privada. Así nunca tocamos ni borramos eventos que no creamos nosotros.
 * El id incluye la versión de la cita: cambiar la cita cambia el id y se republica.
 *
 * Seguridad: el token de Google se guarda cifrado (AES-GCM) y se descifra solo aquí, en memoria.
 * Singleton + @Schedule: el temporizador del servidor lo dispara; NOT_SUPPORTED para no abrir
 * transacciones durante las llamadas de red a Google.
 */
@Singleton
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class SincronizadorCalendario {

    private static final Logger LOG = Logger.getLogger(SincronizadorCalendario.class.getName());
    // Ventana de sincronización: solo se miran los próximos 90 días (suficiente para reservar, y limita el volumen).
    private static final int DIAS_SINCRONIZADOS = 90;

    // Fachada transaccional de vínculos y bloqueos (aquí no hay transacción; cada llamada a la fachada abre la suya).
    @EJB
    private CalendarioGoogleFacade calendario;

    @EJB
    private CitaFacade citas;

    /** Guarda el token (ya cifrado) del consultorio tras el retorno de OAuth. */
    public void vincular(Consultorio consultorio, String tokenCifrado) {
        calendario.vincular(consultorio, tokenCifrado);
    }

    /** Quita el token del consultorio y sus bloqueos: deja de sincronizarse. */
    public void desvincular(Consultorio consultorio) {
        calendario.desvincular(consultorio);
    }

    /**
     * Tarea programada: el contenedor EJB la ejecuta cada 5 minutos. persistent = false significa que si el
     * servidor estuvo apagado no se recuperan ejecuciones atrasadas (no hace falta: la siguiente sincroniza todo).
     */
    @Schedule(hour = "*", minute = "*/5", persistent = false)
    public void sincronizar() {
        // Sin credenciales válidas (ver ConfiguracionGoogle.cargar) la integración queda apagada, sin errores.
        ConfiguracionGoogle config = ConfiguracionGoogle.cargar();
        if (config == null) {
            return;
        }
        for (VinculoGoogleCalendar vinculo : calendario.vinculados()) {
            sincronizarVinculo(vinculo, config);
        }
    }

    /**
     * Sincroniza YA un consultorio, sin esperar al temporizador de 5 minutos. Lo llama el portal público
     * justo después de reservar o cancelar, para que la cita aparezca en el Google Calendar del nutriólogo
     * en segundos (igual que en paulnutriologo). Es asíncrono: el paciente no espera a Google.
     */
    @Asynchronous
    public void sincronizarAhora(Consultorio consultorio) {
        ConfiguracionGoogle config = ConfiguracionGoogle.cargar();
        VinculoGoogleCalendar vinculo = config == null ? null : calendario.vinculo(consultorio);
        if (vinculo != null) {
            sincronizarVinculo(vinculo, config);
        }
    }

    // Sincroniza un vínculo aislando los fallos: si Google falla para un consultorio, se registra una advertencia
    // (solo ids y tipo de error, sin datos sensibles), se marca el error en el vínculo y los demás consultorios continúan.
    private void sincronizarVinculo(VinculoGoogleCalendar vinculo, ConfiguracionGoogle config) {
        boolean correcto = false;
        String cuenta = "";
        try (GoogleCalendarClient google = new GoogleCalendarClient()) {
            sincronizar(vinculo, config, google, Instant.now().truncatedTo(ChronoUnit.SECONDS));
            cuenta = google.cuenta();
            correcto = true;
        } catch (RuntimeException e) {
            LOG.warning("Calendar no pudo sincronizar el consultorio " + vinculo.getConsultorio().getId()
                    + " (" + e.getClass().getSimpleName() + ").");
        }
        calendario.registrarResultado(vinculo, correcto, cuenta);
    }

    /**
     * Lógica de la sincronización de un consultorio (visibilidad de paquete para poder probarla con un
     * cliente de Google falso). Pasos: 1) leer Google, 2) publicar citas, 3) borrar eventos huérfanos.
     */
    void sincronizar(VinculoGoogleCalendar vinculo, ConfiguracionGoogle config,
            GoogleCalendarClient google, Instant desde) {
        Consultorio consultorio = vinculo.getConsultorio();
        String marca = vinculo.getMarca();
        String prefijoConsultorio = "nv" + marca + "v";
        Instant hasta = desde.plus(DIAS_SINCRONIZADOS, ChronoUnit.DAYS);
        // Token guardado (cifrado) -> se descifra y se cambia por un access token de corta vida.
        String autorizado = config.descifrar(vinculo.getTokenCifrado(), consultorio.getId());
        String token = google.refrescar(config, autorizado);
        List<BloqueoCalendario> bloqueos = new ArrayList<>();
        List<GoogleCalendarClient.Evento> propios = new ArrayList<>();
        // 1) Leer eventos de los próximos 90 días: los nuestros se separan; los ajenos "ocupados" bloquean horario.
        for (GoogleCalendarClient.Evento evento : google.eventos(token, desde, hasta)) {
            if (marca.equals(evento.marca) && evento.id.startsWith(prefijoConsultorio)) {
                propios.add(evento);
            } else if (evento.ocupado) {
                bloqueos.add(new BloqueoCalendario(consultorio, Date.from(evento.inicio), Date.from(evento.fin)));
            }
        }

        // Reemplaza los bloqueos guardados por los recién leídos. Devuelve false si mientras tanto el nutriólogo
        // desvinculó la cuenta (o cambió el token): en ese caso se aborta para no republicar con datos viejos.
        if (!calendario.guardarBloqueos(vinculo, bloqueos)) {
            return;
        }
        // 2) Publicar las citas activas como eventos (crear o actualizar).
        for (Cita cita : citas.entreFechas(Date.from(desde), Date.from(hasta), consultorio)) {
            if (cita.getEstado() != EstadoCita.PENDIENTE && cita.getEstado() != EstadoCita.CONFIRMADA
                    && cita.getEstado() != EstadoCita.APARTADA) {
                continue;
            }
            // El id del evento = "nv" + marca + "v" + id de cita + "v" + versión (en hexadecimal; Google exige
            // ids con caracteres 0-9 y a-v). 'prefijo' identifica la cita; al cambiar la versión cambia el id.
            String prefijo = prefijoConsultorio + Long.toHexString(cita.getId()) + "v";
            String id = prefijo + Long.toHexString(cita.getVersion() == null ? 0 : cita.getVersion());
            GoogleCalendarClient.Evento existente = propios.stream().filter(ev -> ev.id.startsWith(prefijo))
                    .findFirst().orElse(null);
            google.publicar(token, id, marca, cita.getFechaHora().toInstant(),
                    Fechas.sumarMinutos(cita.getFechaHora(), cita.getDuracionMinutos()).toInstant(), existente);
            // Lo ya tratado sale de 'propios'; lo que sobre al final es obsoleto.
            propios.remove(existente);
        }
        // 3) Lo que quedó en 'propios' ya no corresponde a una cita activa (cancelada/reagendada): se borra de Google.
        for (GoogleCalendarClient.Evento obsoleto : propios) {
            // Los eventos pasados se dejan como historial; solo se borran los futuros.
            if (!obsoleto.inicio.isBefore(desde)) {
                google.cancelar(token, obsoleto.id);
            }
        }
    }
}
