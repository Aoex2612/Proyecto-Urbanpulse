package org.bulbaseros.integration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ConditionEvaluationResult;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Tests unitarios de {@link ConditionalOnPostgresCondition}. Se inyecta un proveedor de
 * conexiones simulado para verificar la comprobacion real del protocolo sin abrir sockets.
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
class ConditionalOnPostgresConditionTest {

    @Test
    @DisplayName("SELECT 1 correcto habilita el test y cierra conexion, statement y resultset")
    void shouldEnableWhenSelectOneSucceeds() throws SQLException {
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        ResultSet resultSet = mock(ResultSet.class);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery("SELECT 1")).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true);
        AtomicReference<String> url = new AtomicReference<>();
        AtomicReference<String> user = new AtomicReference<>();
        AtomicReference<String> password = new AtomicReference<>();
        ConditionalOnPostgresCondition condition = new ConditionalOnPostgresCondition((jdbcUrl, jdbcUser, jdbcPassword) -> {
            url.set(jdbcUrl);
            user.set(jdbcUser);
            password.set(jdbcPassword);
            return connection;
        });
        int previousTimeout = DriverManager.getLoginTimeout();

        ConditionEvaluationResult result = condition.evaluateExecutionCondition(null);

        assertFalse(result.isDisabled());
        assertTrue(result.getReason().orElse("").contains("SELECT 1"));
        assertEquals("jdbc:postgresql://localhost:5432/urban_pulse_db", url.get());
        assertEquals("admin", user.get());
        assertEquals("database", password.get());
        verify(resultSet).close();
        verify(statement).close();
        verify(connection).close();
        assertEquals(previousTimeout, DriverManager.getLoginTimeout());
    }

    @Test
    @DisplayName("SQLException al conectar deshabilita el test con motivo explicito")
    void shouldDisableWhenConnectionThrowsSQLException() {
        ConditionalOnPostgresCondition condition = new ConditionalOnPostgresCondition(
                (url, user, password) -> {
                    throw new SQLException("EOFException al negociar SSL");
                });

        ConditionEvaluationResult result = condition.evaluateExecutionCondition(null);

        assertTrue(result.isDisabled());
        assertTrue(result.getReason().orElse("").contains("EOFException al negociar SSL"));
    }

    @Test
    @DisplayName("SQLException en SELECT 1 deshabilita el test y cierra los recursos abiertos")
    void shouldDisableWhenSelectOneThrowsSQLException() throws SQLException {
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery("SELECT 1")).thenThrow(new SQLException("Consulta fallida"));
        ConditionalOnPostgresCondition condition = new ConditionalOnPostgresCondition(
                (url, user, password) -> connection);

        ConditionEvaluationResult result = condition.evaluateExecutionCondition(null);

        assertTrue(result.isDisabled());
        assertTrue(result.getReason().orElse("").contains("Consulta fallida"));
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    @DisplayName("SELECT 1 sin filas deshabilita el test aunque la conexion se haya abierto")
    void shouldDisableWhenSelectOneReturnsNoRows() throws SQLException {
        Connection connection = mock(Connection.class);
        Statement statement = mock(Statement.class);
        ResultSet resultSet = mock(ResultSet.class);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery("SELECT 1")).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(false);
        ConditionalOnPostgresCondition condition = new ConditionalOnPostgresCondition(
                (url, user, password) -> connection);

        ConditionEvaluationResult result = condition.evaluateExecutionCondition(null);

        assertTrue(result.isDisabled());
        assertTrue(result.getReason().orElse("").contains("no devolvio filas"));
        verify(resultSet).close();
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    @DisplayName("Error de driver o tiempo de espera deshabilita el test sin propagar excepciones")
    void shouldDisableWhenDriverFailsWithRuntimeException() {
        ConditionalOnPostgresCondition condition = new ConditionalOnPostgresCondition(
                (url, user, password) -> {
                    throw new IllegalStateException("No suitable driver");
                });

        ConditionEvaluationResult result = condition.evaluateExecutionCondition(null);

        assertTrue(result.isDisabled());
        assertTrue(result.getReason().orElse("").contains("No suitable driver"));
    }
}
