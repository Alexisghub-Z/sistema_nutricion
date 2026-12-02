package com.nutricion.servicios;

import java.util.Calendar;
import java.util.Date;

/** Utilidades de rangos de fecha para las consultas JPQL. */
// Los rangos de fecha se manejan como [inicio, fin): incluyen el inicio y excluyen el fin, por eso hay métodos de "inicio del mes siguiente".
public final class Fechas {

    private Fechas() {
    }

    /**
     * Devuelve la misma fecha a las 00:00:00.000 (medianoche).
     */
    public static Date inicioDelDia(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    /**
     * Suma días de calendario (Calendar respeta cambios de horario y fin de mes).
     */
    public static Date sumarDias(Date d, int dias) {
        Calendar c = Calendar.getInstance();
        c.setTime(d);
        c.add(Calendar.DAY_OF_MONTH, dias);
        return c.getTime();
    }

    /**
     * Suma minutos; 60_000 ms por minuto. Se usa, por ejemplo, para calcular el fin de una cita.
     */
    public static Date sumarMinutos(Date d, int minutos) {
        return new Date(d.getTime() + minutos * 60_000L);
    }

    /**
     * Primer día del mes a las 00:00.
     */
    public static Date inicioDelMes(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(inicioDelDia(d));
        c.set(Calendar.DAY_OF_MONTH, 1);
        return c.getTime();
    }

    /**
     * Primer día del mes siguiente: sirve como límite superior exclusivo de un rango mensual.
     */
    public static Date inicioMesSiguiente(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(inicioDelMes(d));
        c.add(Calendar.MONTH, 1);
        return c.getTime();
    }

    /**
     * Primer día del mes anterior.
     */
    public static Date inicioMesAnterior(Date d) {
        Calendar c = Calendar.getInstance();
        c.setTime(inicioDelMes(d));
        c.add(Calendar.MONTH, -1);
        return c.getTime();
    }

    /** Fecha con hora concreta, útil para datos de ejemplo. */
    public static Date en(int diasDesdeHoy, int hora, int minuto) {
        Calendar c = Calendar.getInstance();
        c.setTime(sumarDias(inicioDelDia(new Date()), diasDesdeHoy));
        c.set(Calendar.HOUR_OF_DAY, hora);
        c.set(Calendar.MINUTE, minuto);
        return c.getTime();
    }
}
