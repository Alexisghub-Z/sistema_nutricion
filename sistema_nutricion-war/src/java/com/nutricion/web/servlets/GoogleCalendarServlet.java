package com.nutricion.web.servlets;

import com.nutricion.servicios.GoogleCalendarClient;
import com.nutricion.servicios.SincronizadorCalendario;
import com.nutricion.util.ConfiguracionGoogle;
import com.nutricion.web.beans.GoogleCalendarBean.Solicitud;
import com.nutricion.web.beans.LoginBean;
import java.io.IOException;
import javax.ejb.EJB;
import javax.inject.Inject;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/**
 * Callback de OAuth: Google regresa aquí al nutriólogo después de autorizar (o cancelar).
 *
 * Controles de seguridad, en orden: 1) integración configurada, 2) usuario con permiso y sesión activa,
 * 3) parámetro "state" que coincide con el que generamos al iniciar (anti-CSRF: evita que un tercero
 * vincule SU calendario a nuestro consultorio; se consume una sola vez), 4) recién entonces se canjea el "code".
 * El token se cifra (AES-GCM, ligado al id del consultorio) antes de guardarse; nunca se registra en logs.
 * Siempre termina redirigiendo a la pantalla de configuración con ?google=ok|error|cancelado.
 */
// La ruta /api/google/callback debe coincidir con la URI de redirección registrada en Google Cloud.
@WebServlet("/api/google/callback")
public class GoogleCalendarServlet extends HttpServlet {

    @EJB
    private SincronizadorCalendario sincronizador;

    @Inject
    private LoginBean login;

    @Override
    // Sin caché y sin enviar Referer: la URL contiene el código de autorización y no debe quedar guardada ni filtrarse.
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        res.setHeader("Cache-Control", "no-store");
        res.setHeader("Referrer-Policy", "no-referrer");
        // Pantalla a la que siempre se regresa; el resultado viaja como parámetro (ok, error o cancelado).
        String destino = req.getContextPath() + "/vistas/agenda/configuracion.xhtml?google=";
        // Carga la configuración (client id, secreto, etc.) desde el servidor; null significa integración no configurada.
        ConfiguracionGoogle config = ConfiguracionGoogle.cargar();
        // Corta con "error" si falta configuración, si el usuario no tiene permiso o si el state es inválido.
        // Por cortocircuito, consumirSolicitud solo se evalúa si lo anterior pasó.
        if (config == null || !login.isPuedeVerExpedientes() || !consumirSolicitud(req)) {
            res.sendRedirect(destino + "error");
            return;
        }
        String codigo = req.getParameter("code");
        // Si Google devolvió error (el usuario canceló) o no vino código, se informa como cancelado.
        if (codigo == null || codigo.isEmpty() || req.getParameter("error") != null) {
            res.sendRedirect(destino + "cancelado");
            return;
        }

        String resultado = "error";
        // try-with-resources: el cliente HTTP se cierra siempre.
        try (GoogleCalendarClient cliente = new GoogleCalendarClient()) {
            // Canjea el código de un solo uso por el token de actualización (refresh token).
            String token = cliente.canjear(config, codigo);
            // Se cifra antes de guardar, ligado al id del consultorio: un token copiado a otro consultorio no sirve.
            String cifrado = config.cifrar(token, login.getConsultorioActivo().getId());
            // Guarda el token cifrado y vincula el consultorio con su calendario.
            sincronizador.vincular(login.getConsultorioActivo(), cifrado);
            resultado = "ok";
        } catch (RuntimeException e) {
            // Solo se registra el tipo de excepción, jamás el mensaje, que podría contener datos sensibles.
            log("La autorización de Google Calendar falló (" + e.getClass().getSimpleName() + ").");
        }
        res.sendRedirect(destino + resultado);
    }

    /**
     * Verifica y consume el parámetro state guardado en sesión al iniciar la autorización (protección anti-CSRF).
     * Devuelve true solo si coincide para este usuario y consultorio; se borra para que no pueda reutilizarse.
     */
    private boolean consumirSolicitud(HttpServletRequest req) {
        HttpSession sesion = req.getSession(false);
        if (sesion == null) {
            return false;
        }
        // synchronized sobre la sesión: evita que dos peticiones simultáneas consuman el mismo state.
        synchronized (sesion) {
            Solicitud solicitud = (Solicitud) sesion.getAttribute(Solicitud.ATRIBUTO);
            if (solicitud == null || !solicitud.coincide(req.getParameter("state"),
                    login.getUsuario().getId(), login.getConsultorioActivo().getId())) {
                return false;
            }
            sesion.removeAttribute(Solicitud.ATRIBUTO);
            return true;
        }
    }
}
