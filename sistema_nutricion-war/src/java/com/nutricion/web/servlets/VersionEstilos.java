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

@WebListener
public class VersionEstilos implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent evento) {
        ServletContext contexto = evento.getServletContext();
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
