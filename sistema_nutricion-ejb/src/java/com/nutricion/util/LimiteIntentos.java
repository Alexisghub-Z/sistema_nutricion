package com.nutricion.util;

import java.util.Deque;

/**
 * Ventana deslizante de intentos rechazados: con {@link #MAXIMO} rechazos dentro de {@link #VENTANA_MS} se
 * bloquean nuevos intentos hasta que el más antiguo salga de la ventana. Evita probar contactos en serie en la
 * reserva pública.
 */
public final class LimiteIntentos {

    // Máximo 3 rechazos dentro de una ventana de 10 minutos.
    public static final int MAXIMO = 3;
    public static final long VENTANA_MS = 10L * 60 * 1000;

    // Clase de utilidad: no se instancia. La cola de rechazos la guarda quien llama (por ejemplo la sesión
    // web).
    private LimiteIntentos() {
    }

    /** Retira los rechazos que ya salieron de la ventana e indica si quedan intentos. */
    public static boolean permitido(Deque<Long> rechazos, long ahora) {
        while (!rechazos.isEmpty() && ahora - rechazos.peekFirst() >= VENTANA_MS) {
            rechazos.pollFirst();
        }
        return rechazos.size() < MAXIMO;
    }

    // Anota la hora de un nuevo rechazo al final de la cola (la cola queda ordenada del más antiguo al más
    // reciente).
    public static void registrarRechazo(Deque<Long> rechazos, long ahora) {
        rechazos.addLast(ahora);
    }

    /** Minutos, redondeados hacia arriba, que faltan para volver a intentar. */
    public static long minutosDeEspera(Deque<Long> rechazos, long ahora) {
        if (rechazos.isEmpty()) {
            return 0;
        }
        // Tiempo que falta para que el rechazo más antiguo salga de la ventana; se redondea hacia arriba a
        // minutos y nunca es menor de 1.
        long restante = VENTANA_MS - (ahora - rechazos.peekFirst());
        return Math.max(1, (restante + 59_999) / 60_000);
    }
}
