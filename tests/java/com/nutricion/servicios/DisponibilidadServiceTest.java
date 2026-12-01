package com.nutricion.servicios;

import com.nutricion.entidades.BloqueHorario;
import com.nutricion.entidades.HorarioLaboral;
import com.nutricion.util.ReglaNegocioException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Comprueba los bloques de horario laboral por día (HU-15) sin servidor ni base de datos. */
public class DisponibilidadServiceTest {

    private static int correctas;

    public static void main(String[] args) {
        // Esquema anterior: un bloque por columnas y segundo bloque opcional.
        HorarioLaboral anterior = new HorarioLaboral(1, "09:00", "12:00", true);
        verifica(DisponibilidadService.inicioDeTurnos(anterior, 60).equals(Arrays.asList(540, 600, 660)),
                "Un día guardado con el esquema anterior conserva su bloque 09:00–12:00");
        anterior.setHoraInicio2("16:00");
        anterior.setHoraFin2("18:00");
        verifica(DisponibilidadService.bloques(anterior).size() == 2,
                "El segundo bloque del esquema anterior se sigue leyendo");
        verifica(DisponibilidadService.bloques(new HorarioLaboral(7, "09:00", "19:00", false)).isEmpty(),
                "Un día no laboral no tiene bloques");

        // Varios bloques: 09:00–11:00, 13:00–14:00 y 16:00–18:00.
        HorarioLaboral multiple = new HorarioLaboral(1, "09:00", "19:00", true);
        multiple.reemplazarBloques(DisponibilidadService.normalizarBloques("Lunes", Arrays.asList(
                new BloqueHorario("16:00", "18:00"), new BloqueHorario("09:00", "11:00"), new BloqueHorario("13:00", "14:00"))));
        verifica(multiple.getDescripcionBloques().equals("09:00–11:00, 13:00–14:00 y 16:00–18:00"),
                "Los tres bloques quedan ordenados: " + multiple.getDescripcionBloques());
        verifica(DisponibilidadService.inicioDeTurnos(multiple, 60).equals(Arrays.asList(540, 600, 780, 960, 1020)),
                "Los turnos de 60 minutos caen solo dentro de los tres bloques");
        verifica(DisponibilidadService.citaDentroDeBloques(multiple, 780, 60),
                "Una cita de 13:00 a 14:00 cabe en el bloque intermedio");
        verifica(!DisponibilidadService.citaDentroDeBloques(multiple, 810, 60),
                "Una cita de 13:30 a 14:30 que sale del bloque se rechaza");
        verifica(!DisponibilidadService.citaDentroDeBloques(multiple, 720, 30),
                "Una cita a las 12:00, entre bloques, se rechaza");
        verifica(multiple.isActivo() && multiple.getHoraInicio().equals("09:00") && multiple.getHoraFin().equals("18:00"),
                "Las columnas anteriores guardan el primer inicio y el último fin");

        List<BloqueHorario> tocandose = DisponibilidadService.normalizarBloques("Martes", Arrays.asList(
                new BloqueHorario("13:00", "14:00"), new BloqueHorario("14:00", "15:30")));
        verifica(tocandose.size() == 1 && tocandose.get(0).getFin().equals("15:30"),
                "Dos bloques que se tocan se unen en uno");

        HorarioLaboral vacio = new HorarioLaboral(3, "09:00", "14:00", true);
        vacio.reemplazarBloques(Collections.<BloqueHorario>emptyList());
        verifica(!vacio.isActivo() && DisponibilidadService.bloques(vacio).isEmpty(),
                "Un día sin bloques queda como no laboral");

        rechaza(Arrays.asList(new BloqueHorario("13:00", "15:00"), new BloqueHorario("14:00", "16:00")), "se enciman");
        rechaza(Arrays.asList(new BloqueHorario("18:00", "16:00")), "hora de fin posterior");
        rechaza(Arrays.asList(new BloqueHorario("25:00", "26:00")), "usa HH:mm");
        rechaza(Arrays.asList(new BloqueHorario("9", "10:00")), "usa HH:mm");
        BloqueHorario[] muchos = new BloqueHorario[13];
        for (int i = 0; i < muchos.length; i++) {
            muchos[i] = new BloqueHorario(String.format("%02d:00", i + 6), String.format("%02d:30", i + 6));
        }
        rechaza(Arrays.asList(muchos), "hasta 12 bloques");

        // Texto que intercambia la cuadrícula con el servidor.
        Map<Integer, List<BloqueHorario>> semana = BloquesSemana.parsear("1=09:00-11:00,13:00-14:00,16:00-18:00;2=;7=");
        verifica(semana.size() == 7 && semana.get(1).size() == 3 && semana.get(2).isEmpty() && semana.get(5).isEmpty(),
                "El texto de la cuadrícula se convierte en bloques por día");
        String texto = BloquesSemana.formatear(Arrays.asList(multiple, vacio));
        verifica(texto.equals("1=09:00-11:00,13:00-14:00,16:00-18:00;3="),
                "Los bloques se escriben en el formato de la cuadrícula: " + texto);
        rechazaTexto("8=09:00-10:00");
        rechazaTexto("1=09:00");
        rechazaTexto("lunes=09:00-10:00");

        System.out.println("RESULTADO " + correctas + " comprobaciones de horarios por bloque correctas");
    }

    private static void rechaza(List<BloqueHorario> bloques, String mensaje) {
        try {
            DisponibilidadService.normalizarBloques("Jueves", bloques);
            throw new AssertionError("Se aceptaron bloques inválidos: " + bloques);
        } catch (ReglaNegocioException esperado) {
            if (!esperado.getMessage().contains(mensaje)) {
                throw new AssertionError("Mensaje inesperado: " + esperado.getMessage());
            }
            correctas++;
            System.out.println("PASS rechaza " + bloques + ": " + esperado.getMessage());
        }
    }

    private static void rechazaTexto(String texto) {
        try {
            BloquesSemana.parsear(texto);
            throw new AssertionError("Se aceptó un texto de horario inválido: " + texto);
        } catch (ReglaNegocioException esperado) {
            correctas++;
            System.out.println("PASS rechaza el texto " + texto);
        }
    }

    private static void verifica(boolean condicion, String descripcion) {
        if (!condicion) {
            throw new AssertionError(descripcion);
        }
        correctas++;
        System.out.println("PASS " + descripcion);
    }
}
