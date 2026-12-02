package com.nutricion.servicios;

import com.nutricion.entidades.Cita;
import com.nutricion.entidades.Consulta;
import com.nutricion.entidades.EstadoCita;
import com.nutricion.util.ContactoReservaException;
import com.nutricion.util.LimiteIntentos;
import com.nutricion.util.ReglaNegocioException;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Deque;

/** Comprueba sin servidor las reglas de los defectos de QA corregidos el 2-12-2026. */
public class DefectosQaTest {

    private static int correctas;

    public static void main(String[] args) {
        Date ahora = new Date(1_800_000_000_000L);

        // Citas apartadas: el plazo empieza al apartar y se conserva mientras siga apartada.
        Date plazo = CitaFacade.expiracionApartado(EstadoCita.PENDIENTE, null, EstadoCita.APARTADA, ahora, 15);
        verifica(plazo != null && plazo.getTime() - ahora.getTime() == 15 * 60_000L,
                "Apartar una cita fija su plazo 15 minutos después");
        Date despues = new Date(ahora.getTime() + 5 * 60_000L);
        verifica(plazo.equals(CitaFacade.expiracionApartado(EstadoCita.APARTADA, plazo, EstadoCita.APARTADA, despues, 15)),
                "Editar una cita que sigue apartada no reinicia el plazo");
        verifica(CitaFacade.expiracionApartado(EstadoCita.APARTADA, plazo, EstadoCita.CONFIRMADA, despues, 15) == null,
                "Confirmar una cita apartada retira su plazo");
        verifica(CitaFacade.expiracionApartado(EstadoCita.APARTADA, null, EstadoCita.APARTADA, ahora, 30)
                .getTime() - ahora.getTime() == 30 * 60_000L,
                "Una cita apartada sin plazo (esquema anterior) recibe uno al editarla");

        Cita apartada = new Cita();
        apartada.setEstado(EstadoCita.APARTADA);
        apartada.setExpiraApartado(plazo);
        verifica(!CitaFacade.apartadoVencido(apartada, despues, 15), "Antes del plazo la cita apartada sigue ocupando");
        verifica(CitaFacade.apartadoVencido(apartada, plazo, 15), "Al llegar el plazo la cita apartada vence");
        apartada.setExpiraApartado(null);
        apartada.setFechaRegistro(new Date(ahora.getTime() - 20 * 60_000L));
        verifica(CitaFacade.apartadoVencido(apartada, ahora, 15),
                "Una apartada anterior al plazo vence 15 minutos después de registrarse");
        apartada.setFechaRegistro(new Date(ahora.getTime() - 5 * 60_000L));
        verifica(!CitaFacade.apartadoVencido(apartada, ahora, 15), "…y no antes");
        apartada.setFechaRegistro(new Date(ahora.getTime() - 60 * 60_000L));
        apartada.setConsulta(new Consulta());
        verifica(!CitaFacade.apartadoVencido(apartada, ahora, 15), "Una cita con consulta registrada no se libera");
        Cita confirmada = new Cita();
        confirmada.setEstado(EstadoCita.CONFIRMADA);
        verifica(!CitaFacade.apartadoVencido(confirmada, ahora, 15), "Solo vencen las citas apartadas");

        // Consulta sobre una cita: solo activas o ya atendidas.
        verifica(ConsultaFacade.citaAtendible(EstadoCita.PENDIENTE) && ConsultaFacade.citaAtendible(EstadoCita.CONFIRMADA)
                && ConsultaFacade.citaAtendible(EstadoCita.APARTADA) && ConsultaFacade.citaAtendible(EstadoCita.COMPLETADA),
                "Se registra consulta sobre citas pendientes, confirmadas, apartadas o completadas");
        verifica(!ConsultaFacade.citaAtendible(EstadoCita.CANCELADA) && !ConsultaFacade.citaAtendible(EstadoCita.NO_ASISTIO),
                "No se registra consulta sobre una cita cancelada o una ausencia");

        // Reserva pública: mismo mensaje para cualquier contacto rechazado, y límite de intentos.
        ContactoReservaException rechazo = new ContactoReservaException();
        verifica(rechazo instanceof ReglaNegocioException && !rechazo.getMessage().toLowerCase().contains("ya tienes una cita próxima"),
                "El rechazo por contacto es una regla de negocio con mensaje neutro");
        Deque<Long> rechazos = new ArrayDeque<>();
        long t = ahora.getTime();
        for (int i = 0; i < LimiteIntentos.MAXIMO; i++) {
            verifica(LimiteIntentos.permitido(rechazos, t + i * 1000L), "Intento " + (i + 1) + " permitido");
            LimiteIntentos.registrarRechazo(rechazos, t + i * 1000L);
        }
        verifica(!LimiteIntentos.permitido(rechazos, t + 5_000L), "El cuarto intento tras 3 rechazos se bloquea");
        verifica(LimiteIntentos.minutosDeEspera(rechazos, t + 5_000L) == 10, "Se pide esperar 10 minutos");
        verifica(LimiteIntentos.permitido(rechazos, t + LimiteIntentos.VENTANA_MS),
                "Al salir el primer rechazo de la ventana se puede volver a intentar");

        System.out.println(correctas + " comprobaciones de defectos de QA correctas.");
    }

    private static void verifica(boolean condicion, String descripcion) {
        if (!condicion) {
            throw new AssertionError("Falló: " + descripcion);
        }
        correctas++;
        System.out.println("OK  " + descripcion);
    }
}
