package org.bulbaseros.integration;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Condicion de ejecucion de JUnit 5 que comprueba si PostgreSQL esta realmente disponible
 * antes de ejecutar los tests de integracion.
 * <p>
 * No basta con que el puerto 5432 este abierto: se abre una conexion JDBC con el driver de
 * PostgreSQL, con un {@code loginTimeout} corto, y se ejecuta {@code SELECT 1}. Solo se
 * habilita el test si la consulta devuelve al menos una fila; cualquier fallo de conexion,
 * autenticacion, negociacion SSL o consulta desactiva el test de forma limpia, sin penalizar
 * la validacion. El proveedor de conexiones es inyectable para poder probar la condicion con
 * mocks sin abrir sockets reales.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
public class ConditionalOnPostgresCondition implements ExecutionCondition {

    /** URL JDBC de la base de datos de integracion, segun application-postgres.properties. */
    static final String JDBC_URL = "jdbc:postgresql://localhost:5432/urban_pulse_db";
    /** Usuario de la base de datos de integracion. */
    static final String DB_USER = "admin";
    /** Password de la base de datos de integracion. */
    static final String DB_PASSWORD = "database";
    /** Consulta minima para verificar que el servidor habla el protocolo PostgreSQL. */
    static final String PROBE_SQL = "SELECT 1";
    /** Tiempo maximo de espera al iniciar sesion, en segundos. */
    static final int LOGIN_TIMEOUT_SECONDS = 2;

    /**
     * Proveedor de conexiones JDBC. Permite sustituir {@link DriverManager#getConnection} en
     * los tests unitarios para no depender de una base de datos ni de sockets reales.
     */
    @FunctionalInterface
    interface ConnectionProvider {
        /**
         * Abre una conexion JDBC con los parametros indicados.
         *
         * @param url URL JDBC de la base de datos
         * @param user usuario de la base de datos
         * @param password password de la base de datos
         * @return conexion abierta
         * @throws SQLException si la conexion no puede establecerse
         */
        Connection connect(String url, String user, String password) throws SQLException;
    }

    private final ConnectionProvider connectionProvider;

    /** Crea la condicion usando {@link DriverManager} como proveedor de conexiones real. */
    public ConditionalOnPostgresCondition() {
        this(DriverManager::getConnection);
    }

    /**
     * Crea la condicion con un proveedor de conexiones inyectado.
     *
     * @param connectionProvider proveedor de conexiones JDBC
     */
    ConditionalOnPostgresCondition(ConnectionProvider connectionProvider) {
        this.connectionProvider = connectionProvider;
    }

    /**
     * Evalua la condicion de ejecucion comprobando el protocolo PostgreSQL.
     *
     * @param context contexto de ejecucion de JUnit (no utilizado por esta condicion)
     * @return {@code enabled} solo si {@code SELECT 1} tiene exito; {@code disabled} en caso contrario
     */
    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        return comprobarDisponibilidadPostgres();
    }

    /**
     * Abre una conexion JDBC contra PostgreSQL, ejecuta {@code SELECT 1} y cierra correctamente
     * {@link ResultSet}, {@link Statement} y {@link Connection}. Restaura el {@code loginTimeout}
     * previo al terminar para no afectar a otros tests.
     *
     * @return resultado de la condicion con un motivo explicito de habilitacion o omision
     */
    protected ConditionEvaluationResult comprobarDisponibilidadPostgres() {
        int previousTimeout = DriverManager.getLoginTimeout();
        try {
            DriverManager.setLoginTimeout(LOGIN_TIMEOUT_SECONDS);
            try (Connection connection = connectionProvider.connect(JDBC_URL, DB_USER, DB_PASSWORD);
                 Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery(PROBE_SQL)) {
                if (resultSet.next()) {
                    return ConditionEvaluationResult.enabled(
                            "PostgreSQL responde SELECT 1 en localhost:5432. Ejecutando test de integracion.");
                }
                return ConditionEvaluationResult.disabled(
                        "PostgreSQL no devolvio filas para SELECT 1 en localhost:5432. "
                                + "Omitiendo test de integracion sin penalizar la validacion.");
            }
        } catch (SQLException | RuntimeException e) {
            return ConditionEvaluationResult.disabled(
                    "PostgreSQL no acepta una conexion JDBC valida en localhost:5432 ("
                            + e.getClass().getSimpleName() + ": " + e.getMessage()
                            + "). Omitiendo test de integracion sin penalizar la validacion.");
        } finally {
            DriverManager.setLoginTimeout(previousTimeout);
        }
    }
}
