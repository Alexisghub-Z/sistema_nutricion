package com.nutricion.servicios;

import com.nutricion.entidades.Consultorio;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.Schedule;
import javax.ejb.Singleton;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

/**
 * Tarea periódica del servidor (temporizador EJB). Un @Singleton garantiza una sola instancia, así que el
 * trabajo no se ejecuta duplicado. NOT_SUPPORTED: este método no abre transacción; cada llamada a las
 * fachadas abre la suya, de modo que el fallo de un consultorio no revierte lo hecho en los demás.
 */
@Singleton
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class ProgramadorRecordatorios {

    private static final Logger LOG = Logger.getLogger(ProgramadorRecordatorios.class.getName());

    // Dependencias que usa cada pasada del temporizador (consultorios activos, recordatorios, citas y WhatsApp).
    @EJB
    private ConsultorioFacade consultorios;

    @EJB
    private RecordatorioFacade recordatorios;

    @EJB
    private CitaFacade citas;

    @EJB
    private AgendaWhatsapp agenda;

    /**
     * Cada minuto publica los recordatorios y libera las citas apartadas cuyo plazo venció.
     * persistent = false: si el servidor estuvo apagado no se recuperan ejecuciones perdidas (la siguiente
     * pasada ya recalcula todo). Cada tarea va en su propio try/catch para que un error no impida la otra
     * ni detenga el recorrido por los demás consultorios; el log solo lleva el id y el tipo de error.
     */
    @Schedule(hour = "*", minute = "*", persistent = false, info = "recordatorios-consulta")
    public void publicar() {
        for (Consultorio consultorio : consultorios.activos()) {
            try {
                recordatorios.publicar(consultorio);
            } catch (RuntimeException e) {
                LOG.warning("No se pudieron preparar los recordatorios del consultorio "
                        + consultorio.getId() + " (" + e.getClass().getSimpleName() + ").");
            }
            // HU-33: recordatorios de 24 h y 1 h por WhatsApp. Un fallo aquí no impide liberar los apartados.
            try {
                agenda.recordatorios(consultorio);
            } catch (RuntimeException e) {
                LOG.warning("No se pudieron enviar los recordatorios por WhatsApp del consultorio "
                        + consultorio.getId() + " (" + e.getClass().getSimpleName() + ").");
            }
            try {
                int liberadas = citas.liberarApartadosVencidos(consultorio);
                if (liberadas > 0) {
                    LOG.info(liberadas + " citas apartadas vencidas se liberaron en el consultorio "
                            + consultorio.getId() + ".");
                }
            } catch (RuntimeException e) {
                LOG.warning("No se pudieron liberar los apartados vencidos del consultorio "
                        + consultorio.getId() + " (" + e.getClass().getSimpleName() + ").");
            }
        }
    }
}
