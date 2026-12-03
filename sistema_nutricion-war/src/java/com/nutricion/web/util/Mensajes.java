package com.nutricion.web.util;

import com.nutricion.util.ReglaNegocioException;
import javax.ejb.EJBException;
import javax.faces.application.FacesMessage;
import javax.faces.context.FacesContext;

/** Atajos para mostrar mensajes en p:growl / p:messages. */
// Clase de utilidades (constructor privado, solo métodos estáticos). Centraliza la forma de
// avisar al usuario desde los beans para no repetir FacesMessage en cada pantalla.
public final class Mensajes {

    // Constructor privado: evita que alguien cree instancias de una clase que solo tiene métodos estáticos.
    private Mensajes() {
    }

    // Mensaje verde/informativo (éxito de una operación).
    public static void info(String texto) {
        agregar(FacesMessage.SEVERITY_INFO, texto);
    }

    // Advertencia: la operación se completó, pero conviene revisar algo (por ejemplo, un reparto fuera de rango).
    public static void advertencia(String texto) {
        agregar(FacesMessage.SEVERITY_WARN, texto);
    }

    // Mensaje de error con texto ya redactado para el usuario.
    public static void error(String texto) {
        agregar(FacesMessage.SEVERITY_ERROR, texto);
    }

    /** Muestra el mensaje de una regla de negocio o uno genérico si es un error inesperado. */
    public static void error(Exception e) {
        // Recorremos la cadena de causas de la excepción buscando una regla de negocio.
        // Los EJB envuelven los errores en EJBException, por eso hay que "desenvolverla"
        // con getCausedByException() y no solo con getCause().
        Throwable t = e;
        while (t != null) {
            if (t instanceof ReglaNegocioException) {
                // Es un error esperado (validación): se muestra tal cual, porque su texto ya está pensado para el usuario.
                error(t.getMessage());
                return;
            }
            t = t instanceof EJBException && ((EJBException) t).getCausedByException() != null
                    ? ((EJBException) t).getCausedByException() : t.getCause();
        }
        // Si no hay ninguna regla de negocio en la cadena, es un fallo técnico: no se filtra el detalle
        // al usuario (seguridad) y se registra en el log del servidor para poder diagnosticarlo.
        error("Ocurrió un error inesperado. Inténtalo de nuevo.");
        FacesContext.getCurrentInstance().getExternalContext().log("Error en la aplicación", e);
    }

    /** Conserva los mensajes después de una redirección. */
    public static void conservarTrasRedireccion() {
        // El mensaje vive en el contexto de la petición; el flash lo conserva una petición más para que
        // se vea después de un redirect (por ejemplo tras iniciar sesión o guardar y navegar).
        FacesContext.getCurrentInstance().getExternalContext().getFlash().setKeepMessages(true);
    }

    // Agrega el mensaje de forma global (clientId null), es decir, lo recogen p:growl y p:messages.
    private static void agregar(FacesMessage.Severity s, String texto) {
        FacesContext.getCurrentInstance().addMessage(null, new FacesMessage(s, texto, null));
    }
}
