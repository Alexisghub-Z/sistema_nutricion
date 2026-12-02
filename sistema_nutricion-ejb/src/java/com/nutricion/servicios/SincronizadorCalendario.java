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
    private static final int DIAS_SINCRONIZADOS = 90;

    @EJB
    private CalendarioGoogleFacade calendario;

    @EJB
    private CitaFacade citas;

    public void vincular(Consultorio consultorio, String tokenCifrado) {
        calendario.vincular(consultorio, tokenCifrado);
    }

    public void desvincular(Consultorio consultorio) {
        calendario.desvincular(consultorio);
    }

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

        if (!calendario.guardarBloqueos(vinculo, bloqueos)) {
            return;
        }
        // 2) Publicar las citas activas como eventos (crear o actualizar).
        for (Cita cita : citas.entreFechas(Date.from(desde), Date.from(hasta), consultorio)) {
            if (cita.getEstado() != EstadoCita.PENDIENTE && cita.getEstado() != EstadoCita.CONFIRMADA
                    && cita.getEstado() != EstadoCita.APARTADA) {
                continue;
            }
            String prefijo = prefijoConsultorio + Long.toHexString(cita.getId()) + "v";
            String id = prefijo + Long.toHexString(cita.getVersion() == null ? 0 : cita.getVersion());
            GoogleCalendarClient.Evento existente = propios.stream().filter(ev -> ev.id.startsWith(prefijo))
                    .findFirst().orElse(null);
            google.publicar(token, id, marca, cita.getFechaHora().toInstant(),
                    Fechas.sumarMinutos(cita.getFechaHora(), cita.getDuracionMinutos()).toInstant(), existente);
            propios.remove(existente);
        }
        // 3) Lo que quedó en 'propios' ya no corresponde a una cita activa (cancelada/reagendada): se borra de Google.
        for (GoogleCalendarClient.Evento obsoleto : propios) {
            if (!obsoleto.inicio.isBefore(desde)) {
                google.cancelar(token, obsoleto.id);
            }
        }
    }
}
