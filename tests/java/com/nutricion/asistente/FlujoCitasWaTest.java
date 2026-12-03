package com.nutricion.asistente;

import com.nutricion.asistente.FlujoCitasWa.Intencion;

/** Pruebas de las reglas puras del flujo de citas por WhatsApp (HU-30 a HU-34). Sin base de datos ni red. */
public class FlujoCitasWaTest {

    private static int total;

    public static void main(String[] args) {
        // ---- qué quiere el paciente
        comprobar(FlujoCitasWa.intencion("quiero agendar una cita") == Intencion.AGENDAR, "Agendar");
        comprobar(FlujoCitasWa.intencion("necesito una cita para el martes") == Intencion.AGENDAR, "Necesito una cita");
        comprobar(FlujoCitasWa.intencion("necesito cancelar mi cita") == Intencion.CANCELAR, "Cancelar");
        comprobar(FlujoCitasWa.intencion("quiero cambiar mi cita de horario") == Intencion.REAGENDAR, "Cambiar de horario");
        comprobar(FlujoCitasWa.intencion("puedo reprogramar?") == Intencion.REAGENDAR, "Reprogramar");
        comprobar(FlujoCitasWa.intencion("hola, ¿a qué hora abren?") == Intencion.NINGUNA, "Pregunta normal no es cita");
        comprobar(FlujoCitasWa.intencion("agendaria mas tarde") == Intencion.NINGUNA, "Palabra parecida no activa el flujo");
        // cambiar gana sobre cancelar y agendar: «cambiar mi cita» no es una cita nueva
        comprobar(FlujoCitasWa.intencion("quiero agendar otra cita o cambiar mi cita") == Intencion.REAGENDAR,
                "Reagendar tiene prioridad");

        // ---- lo clínico se revisa antes que el flujo: nunca debe colarse por agendar
        comprobar(DetectorTemasClinicos.esClinico("quiero agendar porque me duele la cabeza"),
                "Un mensaje clínico sigue siendo clínico aunque pida cita");
        comprobar(DetectorTemasClinicos.pidePersona("quiero hablar con alguien para agendar"),
                "Pedir persona sigue siendo pedir persona");

        // ---- respuestas cortas
        comprobar(FlujoCitasWa.esSi("Sí"), "Sí con acento");
        comprobar(FlujoCitasWa.esSi("si"), "si sin acento");
        comprobar(FlujoCitasWa.esSi(" OK "), "OK con espacios");
        comprobar(!FlujoCitasWa.esSi("no"), "No no es sí");
        comprobar(FlujoCitasWa.esNo("NO"), "NO mayúsculas");
        comprobar(FlujoCitasWa.esNo("n"), "n es no");
        comprobar(!FlujoCitasWa.esNo("sí"), "Sí no es no");
        comprobar(!FlujoCitasWa.esSi("quizá"), "Una respuesta ambigua no confirma");

        // ---- elección de opción numerada
        comprobar(FlujoCitasWa.opcion("2", 5) == 2, "Opción 2 de 5");
        comprobar(FlujoCitasWa.opcion(" 3 ", 5) == 3, "Opción con espacios");
        comprobar(FlujoCitasWa.opcion("1", 1) == 1, "Única opción");
        comprobar(FlujoCitasWa.opcion("0", 5) == -1, "Cero no es opción");
        comprobar(FlujoCitasWa.opcion("6", 5) == -1, "Fuera de rango");
        comprobar(FlujoCitasWa.opcion("dos", 5) == -1, "Texto no es opción");
        comprobar(FlujoCitasWa.opcion("2 de lunes", 5) == -1, "Número con texto no es opción");
        comprobar(FlujoCitasWa.opcion("123", 500) == -1, "Más de dos dígitos no es opción");

        System.out.println("RESULTADO " + total + " comprobaciones del flujo de citas por WhatsApp correctas");
    }

    private static void comprobar(boolean correcto, String caso) {
        if (!correcto) {
            throw new AssertionError(caso);
        }
        total++;
    }
}
