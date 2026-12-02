package com.nutricion.servicios;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import javax.ejb.DependsOn;
import javax.ejb.EJB;
import javax.ejb.Singleton;
import javax.ejb.Startup;
import javax.ejb.TransactionAttribute;
import javax.ejb.TransactionAttributeType;
import javax.sql.DataSource;

/**
 * Al desplegar, registra en la tabla de pagos los cobros de consultas anteriores a ella y permite que un cobro
 * sobreviva a la eliminación de su paciente (paciente y consulta opcionales, fecha de consulta copiada).
 */
@Singleton
@Startup
@DependsOn("InicioDatos")
// La fachada abre su propia transacción; un fallo se registra sin bloquear el arranque.
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class MigracionPagos {

    private static final Logger LOG = Logger.getLogger(MigracionPagos.class.getName());

    @EJB
    // @DependsOn("InicioDatos") asegura que este arranque corra después de crear los datos iniciales.
    private PagoFacade pagoFacade;

    @Resource(lookup = "jdbc/nutricion")
    private DataSource base;

    @PostConstruct
    // @PostConstruct: el contenedor ejecuta este método una vez, al desplegar la aplicación (@Startup).
    void completar() {
        try {
            permitirPagosSinPaciente();
        } catch (SQLException | RuntimeException e) {
            // Sin este cambio, eliminar un paciente con cobros fallaría por la restricción NOT NULL.
            LOG.log(Level.WARNING, "No se pudo permitir que los pagos conserven su registro sin paciente.", e);
        }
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

    /** EclipseLink amplía tablas pero no retira un NOT NULL existente: se hace aquí, una sola vez. */
    private void permitirPagosSinPaciente() throws SQLException {
        // Se consulta el catálogo INFORMATION_SCHEMA de MySQL para saber si las columnas aún son NOT NULL; si ya se cambiaron, no se hace nada (idempotente).
        try (Connection conexion = base.getConnection(); Statement sql = conexion.createStatement()) {
            List<String> cambios = new ArrayList<>();
            try (ResultSet filas = sql.executeQuery("SELECT COLUMN_NAME, COLUMN_TYPE FROM INFORMATION_SCHEMA.COLUMNS "
                    + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'pagos' "
                    + "AND COLUMN_NAME IN ('paciente_id', 'consulta_id') AND IS_NULLABLE = 'NO'")) {
                while (filas.next()) {
                    cambios.add("MODIFY `" + filas.getString(1) + "` " + filas.getString(2) + " NULL");
                }
            }
            if (!cambios.isEmpty()) {
                sql.executeUpdate("ALTER TABLE pagos " + String.join(", ", cambios));
                LOG.info("Los pagos ahora conservan su registro aunque se elimine el paciente.");
            }
            // Copia la fecha de la consulta al pago para conservarla aunque luego se elimine la consulta.
            int copiadas = sql.executeUpdate("UPDATE pagos p JOIN consultas c ON c.id = p.consulta_id "
                    + "SET p.fecha_consulta = c.fecha WHERE p.fecha_consulta IS NULL");
            if (copiadas > 0) {
                LOG.log(Level.INFO, "Se copió la fecha de consulta en {0} pagos.", copiadas);
            }
        }
    }
}
