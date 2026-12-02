package com.nutricion.util;

import com.nutricion.entidades.Cita;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;

/**
 * Arma el enlace "Agregar a Google Calendar" que se le ofrece al PACIENTE en el portal público.
 *
 * Cómo funciona: Google acepta una URL con action=TEMPLATE y los datos del evento en la query; al abrirla,
 * el paciente ve el evento prellenado en SU calendario y solo pulsa "Guardar". No hay OAuth ni credenciales:
 * no pasa nada por nuestro servidor hacia Google. Es lo contrario de la sincronización del consultorio
 * (SincronizadorCalendario), que sí usa OAuth del nutriólogo.
 *
 * Privacidad: el evento solo lleva el nombre del consultorio, la dirección y el código de la cita; nunca
 * datos clínicos. Las fechas van en UTC (formato yyyyMMdd'T'HHmmss'Z') para que Google las convierta a la
 * zona horaria del paciente.
 */
public final class EnlaceCalendario {

    // Clase de utilidad: no se instancia.
    private EnlaceCalendario() {
    }

    /** @return la URL, o cadena vacía si la cita aún no tiene fecha. */
    public static String google(Cita cita) {
        if (cita == null || cita.getFechaHora() == null) {
            return "";
        }
        Date inicio = cita.getFechaHora();
        // La hora de fin es el inicio más la duración de la cita, en milisegundos.
        Date fin = new Date(inicio.getTime() + cita.getDuracionMinutos() * 60_000L);
        // Se usan el nombre y la dirección del consultorio si existen; si no, valores genéricos.
        String consultorio = cita.getPaciente() != null && cita.getPaciente().getConsultorio() != null
                ? cita.getPaciente().getConsultorio().getNombre() : "NutriVida";
        String lugar = cita.getPaciente() != null && cita.getPaciente().getConsultorio() != null
                && cita.getPaciente().getConsultorio().getDireccion() != null
                ? cita.getPaciente().getConsultorio().getDireccion() : "";
        // Cada valor se codifica para URL (espacios, acentos, símbolos) antes de añadirlo.
        return "https://calendar.google.com/calendar/render?action=TEMPLATE"
                + "&text=" + codificar("Consulta nutricional · " + consultorio)
                + "&dates=" + utc(inicio) + "/" + utc(fin)
                + "&details=" + codificar("Código de tu cita: " + cita.getCodigo())
                + "&location=" + codificar(lugar);
    }

    // Da formato a la fecha en UTC como exige Google Calendar.
    private static String utc(Date fecha) {
        SimpleDateFormat f = new SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'");
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(fecha);
    }

    // Codifica texto para usarlo en una URL; UTF-8 siempre existe, así que la excepción no debería
    // ocurrir.
    private static String codificar(String texto) {
        try {
            return URLEncoder.encode(texto, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
