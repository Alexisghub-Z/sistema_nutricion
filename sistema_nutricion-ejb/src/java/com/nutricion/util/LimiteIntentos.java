package com.nutricion.util;

import java.util.Deque;

/**
 * Ventana deslizante de intentos rechazados: con {@link #MAXIMO} rechazos dentro de {@link #VENTANA_MS} se
 * bloquean nuevos intentos hasta que el más antiguo salga de la ventana. Evita probar contactos en serie en la
 * reserva pública.
 */
public final class LimiteIntentos {

    public static final int MAXIMO = 3;
    public static final long VENTANA_MS = 10L * 60 * 1000;

    private LimiteIntentos() {
    }

    /** Retira los rechazos que ya salieron de la ventana e indica si quedan intentos. */
    public static boolean permitido(Deque<Long> rechazos, long ahora) {
        while (!rechazos.isEmpty() && ahora - rechazos.peekFirst() >= VENTANA_MS) {
            rechazos.pollFirst();
        }
        return rechazos.size() < MAXIMO;
    }

    public static void registrarRechazo(Deque<Long> rechazos, long ahora) {
        rechazos.addLast(ahora);
    }

    /** Minutos, redondeados hacia arriba, que faltan para volver a intentar. */
    public static long minutosDeEspera(Deque<Long> rechazos, long ahora) {
        if (rechazos.isEmpty()) {
            return 0;
        }
        long restante = VENTANA_MS - (ahora - rechazos.peekFirst());
        return Math.max(1, (restante + 59_999) / 60_000);
    }
}
