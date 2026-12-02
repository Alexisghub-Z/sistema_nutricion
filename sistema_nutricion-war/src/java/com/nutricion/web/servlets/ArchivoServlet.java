package com.nutricion.web.servlets;

import com.nutricion.entidades.ArchivoAdjunto;
import com.nutricion.entidades.Rol;
import com.nutricion.servicios.ArchivoFacade;
import com.nutricion.util.AlmacenArchivos;
import com.nutricion.web.beans.LoginBean;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import javax.ejb.EJB;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

/**
 * Servlet de descarga de archivos adjuntos del expediente (/archivo?id=...). Se usa un servlet en lugar de
 * una ruta pública porque los archivos clínicos están en disco fuera del contexto web y requieren
 * autorización: solo ADMIN o NUTRIOLOGO con sesión, y únicamente archivos de su propio consultorio.
 * Parámetro opcional vista=1: muestra la imagen en línea en vez de descargarla.
 */
@WebServlet("/archivo")
public class ArchivoServlet extends HttpServlet {

    @EJB
    private ArchivoFacade archivos;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse res) throws IOException {
        // getSession(false): no crea sesión nueva; sin sesión previa el usuario no está autenticado.
        HttpSession sesion = req.getSession(false);
        Rol rol = sesion == null ? null : (Rol) sesion.getAttribute(LoginBean.ATRIBUTO_ROL);
        Long consultorio = sesion == null ? null : (Long) sesion.getAttribute(LoginBean.ATRIBUTO_CONSULTORIO);
        // Sin consultorio en sesión o con un rol distinto a ADMIN/NUTRIOLOGO: 403 Prohibido.
        if (consultorio == null || (rol != Rol.ADMIN && rol != Rol.NUTRIOLOGO)) {
            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return;
        }

        Long id;
        try {
            // El id llega por la URL; si no es numérico se responde 404 (no se explica el motivo).
            id = Long.valueOf(req.getParameter("id"));
        } catch (NumberFormatException e) {
            res.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        // El EJB devuelve el archivo solo si pertenece al consultorio de la sesión (evita ver archivos ajenos
        // cambiando el id en la URL). Si no existe o no es suyo, también 404 para no revelar su existencia.
        ArchivoAdjunto archivo = archivos.paraDescarga(id, consultorio, rol);
        if (archivo == null) {
            res.setStatus(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        // Se resuelve la ruta real en disco a partir de la ruta guardada, sin aceptar rutas del usuario.
        Path ubicacion = AlmacenArchivos.ubicacion(archivo.getRutaDisco());
        // NOFOLLOW_LINKS: no sigue enlaces simbólicos, para que nadie pueda apuntar a archivos del sistema.
        try (InputStream contenido = Files.newInputStream(ubicacion, LinkOption.NOFOLLOW_LINKS)) {
            // Nombre codificado según RFC 5987 (filename*=UTF-8''...) para respetar acentos y espacios.
            String nombre = URLEncoder.encode(archivo.getNombreOriginal(), StandardCharsets.UTF_8)
                    .replace("+", "%20").replace("*", "%2A");
            boolean imagen = archivo.getMimeType().startsWith("image/");
            // Solo las imágenes pueden mostrarse en línea; cualquier otro tipo siempre se descarga como adjunto.
            String disposicion = imagen && "1".equals(req.getParameter("vista")) ? "inline" : "attachment";
            res.setContentType(archivo.getMimeType());
            res.setContentLengthLong(archivo.getTamano());
            res.setHeader("Content-Disposition", disposicion + "; filename*=UTF-8''" + nombre);
            // Cabeceras defensivas: nosniff impide que el navegador adivine otro tipo de contenido, y la política
            // CSP con sandbox bloquea ejecutar scripts aunque se abriera un archivo malicioso.
            res.setHeader("X-Content-Type-Options", "nosniff");
            res.setHeader("Content-Security-Policy", "default-src 'none'; sandbox");
            // Copia el archivo a la respuesta por flujo (sin cargarlo completo en memoria).
            contenido.transferTo(res.getOutputStream());
        } catch (NoSuchFileException e) {
            // Registro en la base pero archivo borrado del disco: 404.
            res.setStatus(HttpServletResponse.SC_NOT_FOUND);
        }
    }
}
