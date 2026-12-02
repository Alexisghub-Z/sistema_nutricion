package com.nutricion.web.beans;

import com.nutricion.entidades.VinculoGoogleCalendar;
import com.nutricion.servicios.CalendarioGoogleFacade;
import com.nutricion.servicios.GoogleCalendarClient;
import com.nutricion.servicios.SincronizadorCalendario;
import com.nutricion.util.ConfiguracionGoogle;
import com.nutricion.web.util.Mensajes;
import java.io.IOException;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;
import java.util.Objects;
import java.util.UUID;
import javax.annotation.PostConstruct;
import javax.ejb.EJB;
import javax.enterprise.context.RequestScoped;
import javax.faces.context.ExternalContext;
import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.inject.Named;

/**
 * Pantalla de configuración de la integración con Google Calendar: iniciar la conexión (OAuth),
 * mostrar estado y desvincular. Solo ADMIN y NUTRIOLOGO. La respuesta de Google la recibe GoogleCalendarServlet.
 */
@Named
@RequestScoped
public class GoogleCalendarBean {

    @EJB
    private CalendarioGoogleFacade calendario;

    @EJB
    private SincronizadorCalendario sincronizador;

    @Inject
    private LoginBean login;

    private ConfiguracionGoogle configuracion;
    private VinculoGoogleCalendar vinculo;

    /**
     * Lee la configuración de Google y, si el usuario tiene permiso, el vínculo actual de su consultorio.
     */
    @PostConstruct
    public void cargar() {
        configuracion = ConfiguracionGoogle.cargar();
        if (login.isPuedeVerExpedientes()) {
            vinculo = calendario.vinculo(login.getConsultorioActivo());
        }
    }

    /**
     * Inicia el flujo OAuth: crea una Solicitud con un valor "state" aleatorio, la guarda en la sesión
     * y redirige al usuario a la pantalla de autorización de Google.
     */
    public void conectar() throws IOException {
        if (configuracion == null || !login.isPuedeVerExpedientes()) {
            return;
        }
        // El state liga la solicitud al usuario y consultorio actuales; el callback comprobará que coincida (anti-CSRF).
        Solicitud solicitud = new Solicitud(login.getUsuario().getId(), login.getConsultorioActivo().getId());
        ExternalContext contexto = FacesContext.getCurrentInstance().getExternalContext();
        contexto.getSessionMap().put(Solicitud.ATRIBUTO, solicitud);
        contexto.redirect(GoogleCalendarClient.autorizacion(configuracion, solicitud.estado).toASCIIString());
    }

    /**
     * Quita la vinculación del consultorio con Google Calendar y recarga el estado.
     */
    public void desvincular() {
        if (login.isPuedeVerExpedientes()) {
            sincronizador.desvincular(login.getConsultorioActivo());
            cargar();
            Mensajes.info("Google Calendar se desvinculó de este consultorio.");
        }
    }

    // Estados para la vista: configurado (hay credenciales en el servidor), vinculado (hay token guardado), etc.
    public boolean isConfigurado() { return configuracion != null; }
    public boolean isVinculado() { return vinculo != null && vinculo.getTokenCifrado() != null; }
    public Date getUltimaSincronizacion() { return vinculo == null ? null : vinculo.getSincronizadoEn(); }
    /** Correo de la cuenta de Google vinculada, o vacío si aún no se ha leído (primera sincronización pendiente). */
    public String getCuenta() { return vinculo == null || vinculo.getCuenta() == null ? "" : vinculo.getCuenta(); }
    public boolean isErrorSincronizacion() { return vinculo != null && vinculo.isErrorSincronizacion(); }

    /**
     * Datos de una autorización OAuth en curso, guardados en sesión. El "state" es un UUID aleatorio de un solo uso
     * con vigencia de 10 minutos, ligado al usuario y al consultorio. Es Serializable porque vive en la sesión.
     */
    public static final class Solicitud implements Serializable {
        private static final long serialVersionUID = 1L;
        public static final String ATRIBUTO = "nutricionSolicitudGoogle";
        private final String estado = UUID.randomUUID().toString();
        private final long vence = System.currentTimeMillis() + 10 * 60 * 1000L;
        private final Long usuario;
        private final Long consultorio;

        private Solicitud(Long usuario, Long consultorio) {
            this.usuario = usuario;
            this.consultorio = consultorio;
        }

        /**
         * Valida el state recibido de Google: misma longitud, no vencido, mismo usuario y consultorio, y comparación
         * con MessageDigest.isEqual (tiempo constante, para no filtrar información por tiempos de respuesta).
         */
        public boolean coincide(String recibido, Long usuarioActual, Long consultorioActual) {
            return recibido != null && recibido.length() == estado.length() && System.currentTimeMillis() < vence
                    && Objects.equals(usuario, usuarioActual) && Objects.equals(consultorio, consultorioActual)
                    && MessageDigest.isEqual(estado.getBytes(StandardCharsets.UTF_8),
                            recibido.getBytes(StandardCharsets.UTF_8));
        }
    }
}
