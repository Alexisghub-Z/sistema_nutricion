package com.nutricion.servicios;

import com.nutricion.entidades.BloqueHorario;
import com.nutricion.entidades.HorarioLaboral;
import com.nutricion.util.ReglaNegocioException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Texto con los bloques de la semana que intercambian la cuadrícula de horarios y el servidor.
 * Formato: {@code 1=09:00-11:00,13:00-14:00;2=;...;7=} (1 = lunes ... 7 = domingo).
 */
public final class BloquesSemana {

    // Tope de tamaño del texto recibido del navegador, como defensa ante entradas abusivas.
    private static final int MAX_TEXTO = 4000;

    private BloquesSemana() {
    }

    /**
     * Convierte los horarios de la semana al texto de intercambio (por ejemplo 1=09:00-11:00,13:00-14:00;2=...).
     * Días separados por punto y coma, bloques por coma, y inicio-fin por guion.
     */
    public static String formatear(List<HorarioLaboral> semana) {
        StringBuilder texto = new StringBuilder();
        for (HorarioLaboral h : semana) {
            if (texto.length() > 0) {
                texto.append(';');
            }
            texto.append(h.getDiaSemana()).append('=');
            List<BloqueHorario> bloques = h.getBloquesVigentes();
            for (int i = 0; i < bloques.size(); i++) {
                if (i > 0) {
                    texto.append(',');
                }
                texto.append(bloques.get(i).getInicio()).append('-').append(bloques.get(i).getFin());
            }
        }
        return texto.toString();
    }

    /** Devuelve los bloques de los siete días; un día ausente o vacío queda sin bloques. */
    // Procesa el texto inverso: valida estructura y rangos y lanza ReglaNegocioException si no se puede leer.
    // El servidor nunca confía en el texto del navegador: lo valida aquí.
    public static Map<Integer, List<BloqueHorario>> parsear(String texto) {
        Map<Integer, List<BloqueHorario>> semana = new LinkedHashMap<>();
        // Se inicializan los siete días con lista vacía para que un día ausente quede sin bloques.
        for (int dia = 1; dia <= 7; dia++) {
            semana.put(dia, new ArrayList<>());
        }
        if (texto == null || texto.trim().isEmpty()) {
            return semana;
        }
        if (texto.length() > MAX_TEXTO) {
            throw new ReglaNegocioException("El horario enviado es demasiado largo.");
        }
        for (String parteDia : texto.trim().split(";")) {
            if (parteDia.trim().isEmpty()) {
                continue;
            }
            String[] claveValor = parteDia.split("=", -1);
            int dia;
            try {
                dia = Integer.parseInt(claveValor[0].trim());
            } catch (NumberFormatException e) {
                throw new ReglaNegocioException("No se pudo leer el horario. Recarga la página e inténtalo de nuevo.");
            }
            // Cada parte debe ser exactamente dia=bloques y el día debe estar entre 1 (lunes) y 7 (domingo). split con -1 conserva el valor vacío.
            if (claveValor.length != 2 || dia < 1 || dia > 7) {
                throw new ReglaNegocioException("No se pudo leer el horario. Recarga la página e inténtalo de nuevo.");
            }
            for (String bloque : claveValor[1].split(",")) {
                if (bloque.trim().isEmpty()) {
                    continue;
                }
                // Cada bloque debe ser inicio-fin; la validación de horas y traslapes la hace BloqueHorario/su servicio.
                String[] limites = bloque.trim().split("-");
                if (limites.length != 2) {
                    throw new ReglaNegocioException("No se pudo leer el bloque «" + bloque.trim() + "».");
                }
                semana.get(dia).add(new BloqueHorario(limites[0].trim(), limites[1].trim()));
            }
        }
        return semana;
    }
}
