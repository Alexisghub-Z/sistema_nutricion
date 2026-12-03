package com.nutricion.web.filtros;

import com.nutricion.entidades.Rol;
import com.nutricion.servicios.UsuarioFacade;
import com.nutricion.web.beans.LoginBean;
import java.io.IOException;
import javax.ejb.EJB;
import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/** Protege las vistas privadas y sus descargas con una sesión activa y el rol vigente. */
// El filtro se aplica a todas las vistas privadas (/vistas/*), a la descarga de archivos y al callback de Google.
// Las tres páginas públicas de la lista (recuperar, restablecer, registro) solo pasan por aquí para recibir
// cabeceras de seguridad; no exigen sesión.
@WebFilter(urlPatterns = {"/vistas/*", "/archivo", "/api/google/callback", "/recuperar.xhtml", "/restablecer.xhtml",
    "/registro.xhtml"})
public class FiltroAcceso implements Filter {

    // Se usa el EJB para confirmar en la base que el usuario sigue activo y con el mismo rol y contraseña.
    @EJB
    private UsuarioFacade usuarioFacade;

    @Override
    public void init(FilterConfig filterConfig) {
    }

    /**
     * Se ejecuta antes de cada petición protegida. Pasos: 1) páginas públicas con cabeceras seguras,
     * 2) sesión válida y vigente (si no, al login), 3) permisos por rol, 4) actualizar actividad y deshabilitar caché.
     */
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse res = (HttpServletResponse) response;
        String ruta = req.getServletPath();
        // Páginas públicas: sin caché (contienen códigos o contraseñas en el formulario) y sin Referer, que podría filtrar el código de la URL.
        if ("/recuperar.xhtml".equals(ruta) || "/restablecer.xhtml".equals(ruta) || "/registro.xhtml".equals(ruta)) {
            res.setHeader("Cache-Control", "no-store");
            res.setHeader("Referrer-Policy", "no-referrer");
            chain.doFilter(request, response);
            return;
        }
        // Se leen de la sesión los datos que guardó LoginBean al iniciar sesión (sin crear una sesión nueva).
        HttpSession sesion = req.getSession(false);
        Long id = sesion == null ? null : (Long) sesion.getAttribute(LoginBean.ATRIBUTO_USUARIO);
        Rol rol = sesion == null ? null : (Rol) sesion.getAttribute(LoginBean.ATRIBUTO_ROL);
        Long consultorio = sesion == null ? null : (Long) sesion.getAttribute(LoginBean.ATRIBUTO_CONSULTORIO);
        Long ultimaActividad = sesion == null ? null : (Long) sesion.getAttribute(LoginBean.ATRIBUTO_ULTIMA_ACTIVIDAD);
        Long revision = sesion == null ? null : (Long) sesion.getAttribute(LoginBean.ATRIBUTO_REVISION_CREDENCIAL);
        long ahora = System.currentTimeMillis();
        // Se rechaza si falta algún dato, si pasó el tiempo de inactividad, o si el EJB indica que la sesión
        // ya no es vigente (usuario desactivado o bloqueado, rol cambiado, o contraseña cambiada en otra sesión).
        if (id == null || rol == null || consultorio == null || expiroPorInactividad(sesion, ultimaActividad, ahora)
                || !usuarioFacade.sesionVigente(id, rol, consultorio, revision == null ? 0L : revision)) {
            // Se invalida la sesión vieja para que no pueda reutilizarse.
            if (sesion != null && id != null) {
                sesion.invalidate();
            }
            redirigir(req, res, "/acceso.xhtml");
            return;
        }

        // Recepción solo puede usar la agenda y la pantalla de pagos pendientes; no ve expedientes clínicos.
        if (rol == Rol.RECEPCION && !"/vistas/agenda/agenda.xhtml".equals(ruta)
                && !"/vistas/pagos/pendientes.xhtml".equals(ruta)) {
            redirigir(req, res, "/vistas/agenda/agenda.xhtml?denegado=1");
            return;
        }
        // La sección de administración es exclusiva del rol ADMIN.
        if (ruta.startsWith("/vistas/admin") && rol != Rol.ADMIN) {
            redirigir(req, res, "/vistas/dashboard.xhtml?denegado=1");
            return;
        }
        // Los sondeos automáticos (p:poll) no cuentan como actividad; si contaran, la sesión nunca expiraría con la pestaña abierta.
        if (ultimaActividad == null || !esSondeoAutomatico(req, ruta)) {
            sesion.setAttribute(LoginBean.ATRIBUTO_ULTIMA_ACTIVIDAD, ahora);
        }
        // Evita que el botón "atrás" muestre páginas privadas después de cerrar sesión.
        res.setHeader("Cache-Control", "no-cache, no-store, must-revalidate");
        chain.doFilter(request, response);
    }

    /**
     * true si el tiempo desde la última actividad supera el tiempo máximo de inactividad de la sesión (configurado en web.xml).
     */
    private boolean expiroPorInactividad(HttpSession sesion, Long ultimaActividad, long ahora) {
        int limite = sesion.getMaxInactiveInterval();
        return ultimaActividad != null && limite > 0 && ahora - ultimaActividad >= limite * 1000L;
    }

    /**
     * Reconoce las peticiones AJAX del polling de recordatorios y del panel, por el id del componente que las disparó.
     */
    private boolean esSondeoAutomatico(HttpServletRequest req, String ruta) {
        if (!"partial/ajax".equals(req.getHeader("Faces-Request"))) return false;
        String origen = req.getParameter("javax.faces.source");
        return "frmRecordatorios:pollRecordatorios".equals(origen)
                || ("/vistas/dashboard.xhtml".equals(ruta) && "frmPanel:pollPanel".equals(origen))
                // El chat de Mensajes se actualiza solo cada 4 s; tampoco es actividad del usuario (HU-02).
                || ("/vistas/conversaciones/lista.xhtml".equals(ruta) && "frmChat:pollChat".equals(origen));
    }

    /**
     * Redirige a otra página. Si la petición es AJAX de JSF, un sendRedirect normal no funcionaría (el navegador
     * espera XML), así que se responde con un partial-response que ordena al cliente JSF redirigir.
     */
    private void redirigir(HttpServletRequest req, HttpServletResponse res, String destino) throws IOException {
        String url = req.getContextPath() + destino;
        if ("partial/ajax".equals(req.getHeader("Faces-Request"))) {
            res.setContentType("text/xml;charset=UTF-8");
            res.setHeader("Cache-Control", "no-store");
            res.getWriter().write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                    + "<partial-response><redirect url=\"" + url + "\"/></partial-response>");
        } else {
            res.sendRedirect(url);
        }
    }

    // init y destroy no necesitan lógica, pero la interfaz Filter los exige.
    @Override
    public void destroy() {
    }
}
