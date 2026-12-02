package com.nutricion.servicios;

import java.util.logging.Level;
import java.util.logging.Logger;
import javax.annotation.PostConstruct;
import javax.ejb.DependsOn;
import javax.ejb.EJB;
import javax.ejb.Singleton;
import javax.ejb.Startup;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;

/** Al desplegar, registra en la tabla de pagos los cobros de consultas anteriores a ella. */
@Singleton
@Startup
@DependsOn("InicioDatos")
// La fachada abre su propia transacción; un fallo se registra sin bloquear el arranque.
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class MigracionPagos {

    private static final Logger LOG = Logger.getLogger(MigracionPagos.class.getName());

    @EJB
    private PagoFacade pagoFacade;

    @PostConstruct
    void completar() {
        try {
            int parciales = pagoFacade.retirarEstadoParcial();
            if (parciales > 0) {
                LOG.log(Level.INFO, "{0} cobros parciales pasaron a pendientes.", parciales);
            }
            int creados = pagoFacade.completarHistoricos();
            if (creados > 0) {
                LOG.log(Level.INFO, "Se registraron {0} pagos de consultas anteriores.", creados);
            }
        } catch (RuntimeException e) {
            // Un fallo aquí no debe impedir el despliegue; los ingresos quedarían sin los cobros históricos.
            LOG.log(Level.WARNING, "No se completaron los pagos históricos.", e);
        }
    }
}
