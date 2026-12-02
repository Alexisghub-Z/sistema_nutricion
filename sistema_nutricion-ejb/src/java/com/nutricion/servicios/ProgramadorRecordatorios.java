package com.nutricion.servicios;

import com.nutricion.entidades.Consultorio;
import java.util.logging.Logger;
import javax.ejb.EJB;
import javax.ejb.Schedule;
import javax.ejb.Singleton;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

@Singleton
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class ProgramadorRecordatorios {

    private static final Logger LOG = Logger.getLogger(ProgramadorRecordatorios.class.getName());

    @EJB
    private ConsultorioFacade consultorios;

    @EJB
    private RecordatorioFacade recordatorios;

    @EJB
    private CitaFacade citas;

    /** Cada minuto publica los recordatorios y libera las citas apartadas cuyo plazo venció. */
    @Schedule(hour = "*", minute = "*", persistent = false, info = "recordatorios-consulta")
    public void publicar() {
        for (Consultorio consultorio : consultorios.activos()) {
            try {
                recordatorios.publicar(consultorio);
            } catch (RuntimeException e) {
                LOG.warning("No se pudieron preparar los recordatorios del consultorio "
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
