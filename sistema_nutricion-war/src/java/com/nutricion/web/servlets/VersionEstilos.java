package com.nutricion.web.servlets;

import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import javax.servlet.ServletContext;
import javax.servlet.ServletContextEvent;
import javax.servlet.ServletContextListener;
import javax.servlet.annotation.WebListener;

/**
 * Oyente del arranque de la aplicación web (@WebListener). Calcula una huella SHA-256 de la hoja de estilos
 * principal y la publica en el contexto como «versionEstilos», para que las páginas agreguen esa huella a la
 * URL del CSS y el navegador descargue la hoja nueva cuando cambie.
 */
@WebListener
public class VersionEstilos implements ServletContextListener {

    /** Se ejecuta una vez al iniciar la aplicación: lee el CSS y guarda su huella. */
    @Override
    public void contextInitialized(ServletContextEvent evento) {
        ServletContext contexto = evento.getServletContext();
        // Lee el CSS desde el WAR. Si falta, la aplicación falla al arrancar en lugar de mostrar páginas sin estilos.
        try (InputStream estilos = contexto.getResourceAsStream("/resources/css/estilos.css")) {
            if (estilos == null) {
                throw new IllegalStateException("Falta la hoja de estilos de NutriVida.");
            }
            // Cambia la URL al cambiar el CSS, incluso si Edge todavía tiene la versión anterior.
            byte[] resumen = MessageDigest.getInstance("SHA-256").digest(estilos.readAllBytes());
            contexto.setAttribute("versionEstilos", Base64.getUrlEncoder().withoutPadding().encodeToString(resumen));
        } catch (IOException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("No se pudo calcular la versión de los estilos.", ex);
        }
    }
}
