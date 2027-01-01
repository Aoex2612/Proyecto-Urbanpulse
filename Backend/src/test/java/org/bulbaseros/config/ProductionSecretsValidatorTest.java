package org.bulbaseros.config;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.PropertySourcesPlaceholderConfigurer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pruebas unitarias y de contexto ligero para {@link ProductionSecretsValidator}.
 *
 * <p>Verifican que el perfil {@code prod} rechace el arranque ante secretos ausentes, vacíos o
 * iguales a los defaults de desarrollo, que los mensajes identifiquen la variable de entorno
 * afectada sin exponer el valor, que los valores seguros permitan arrancar y que el bean solo se
 * registre con el perfil {@code prod}.</p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
class ProductionSecretsValidatorTest {

    private static final String SECURE_JWT_SECRET =
            "9f4c1d7a8e2b6f0a3c5d9e1b7a4f6c2d8e0b3a5f7c9d1e2b4a6f8c0d2e4b6a8f";
    private static final String SECURE_DATASOURCE_PASSWORD = "s3cr3t-Pr0d-Db-P4ss!";

    @Nested
    @DisplayName("Validación unitaria de secretos")
    class UnitValidation {

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "   ", "\t\n", ProductionSecretsValidator.DEFAULT_JWT_SECRET,
                "  " + ProductionSecretsValidator.DEFAULT_JWT_SECRET + "  "})
        @DisplayName("Debe rechazar jwt.secret nulo, vacío, en blanco o igual al default de desarrollo")
        void shouldRejectMissingBlankOrDefaultJwtSecret(String jwtSecret) {
            ProductionSecretsValidator validator =
                    new ProductionSecretsValidator(jwtSecret, SECURE_DATASOURCE_PASSWORD);

            IllegalStateException exception = assertThrows(
                    IllegalStateException.class, validator::afterPropertiesSet);

            String message = exception.getMessage();
            assertNotNull(message);
            assertTrue(message.contains(ProductionSecretsValidator.JWT_SECRET_ENV_VAR),
                    "El mensaje debe identificar la variable de entorno JWT_SECRET");
            assertFalse(message.contains(ProductionSecretsValidator.DEFAULT_JWT_SECRET),
                    "El mensaje no debe exponer el valor por defecto del secreto JWT");
            assertFalse(message.contains(ProductionSecretsValidator.DATASOURCE_PASSWORD_ENV_VAR),
                    "El mensaje no debe culpar a la contraseña de base de datos si es segura");
            if (jwtSecret != null && !jwtSecret.isBlank()) {
                assertFalse(message.contains(jwtSecret.trim()),
                        "El mensaje no debe contener el valor recibido del secreto JWT");
            }
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "   ", "\t\n", ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD,
                "  " + ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD + "  "})
        @DisplayName("Debe rechazar spring.datasource.password nula, vacía, en blanco o igual al default de desarrollo")
        void shouldRejectMissingBlankOrDefaultDatasourcePassword(String datasourcePassword) {
            ProductionSecretsValidator validator =
                    new ProductionSecretsValidator(SECURE_JWT_SECRET, datasourcePassword);

            IllegalStateException exception = assertThrows(
                    IllegalStateException.class, validator::afterPropertiesSet);

            String message = exception.getMessage();
            assertNotNull(message);
            assertTrue(message.contains(ProductionSecretsValidator.DATASOURCE_PASSWORD_ENV_VAR),
                    "El mensaje debe identificar la variable de entorno SPRING_DATASOURCE_PASSWORD");
            assertFalse(message.contains(ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD),
                    "El mensaje no debe exponer el valor por defecto de la contraseña de base de datos");
            assertFalse(message.contains(ProductionSecretsValidator.JWT_SECRET_ENV_VAR),
                    "El mensaje no debe culpar al secreto JWT si es seguro");
            if (datasourcePassword != null && !datasourcePassword.isBlank()) {
                assertFalse(message.contains(datasourcePassword.trim()),
                        "El mensaje no debe contener el valor recibido de la contraseña");
            }
        }

        @Test
        @DisplayName("Debe rechazar ambos secretos por defecto e identificarlos sin mostrar sus valores")
        void shouldRejectBothDefaultsWithoutLeakingValues() {
            ProductionSecretsValidator validator = new ProductionSecretsValidator(
                    ProductionSecretsValidator.DEFAULT_JWT_SECRET,
                    ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD);

            IllegalStateException exception = assertThrows(
                    IllegalStateException.class, validator::validateSecrets);

            String message = exception.getMessage();
            assertNotNull(message);
            assertTrue(message.contains(ProductionSecretsValidator.JWT_SECRET_ENV_VAR));
            assertTrue(message.contains(ProductionSecretsValidator.DATASOURCE_PASSWORD_ENV_VAR));
            assertFalse(message.contains(ProductionSecretsValidator.DEFAULT_JWT_SECRET));
            assertFalse(message.contains(ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD));
        }

        @Test
        @DisplayName("Debe permitir el arranque cuando ambos secretos son seguros")
        void shouldAcceptSecureSecrets() {
            ProductionSecretsValidator validator =
                    new ProductionSecretsValidator(SECURE_JWT_SECRET, SECURE_DATASOURCE_PASSWORD);

            assertDoesNotThrow(validator::afterPropertiesSet);
            assertDoesNotThrow(validator::validateSecrets);
        }

        @Test
        @DisplayName("Los defaults centralizados deben estar alineados con application.properties")
        void shouldKeepDefaultsAlignedWithApplicationProperties() throws IOException {
            Path applicationProperties = Path.of("src", "main", "resources", "application.properties");
            assertTrue(Files.exists(applicationProperties),
                    "Debe existir Backend/src/main/resources/application.properties");

            String content = Files.readString(applicationProperties);
            assertTrue(content.contains(
                            "${" + ProductionSecretsValidator.JWT_SECRET_ENV_VAR + ":"
                                    + ProductionSecretsValidator.DEFAULT_JWT_SECRET + "}"),
                    "El default de jwt.secret debe coincidir con DEFAULT_JWT_SECRET");
            assertTrue(content.contains(
                            "${" + ProductionSecretsValidator.DATASOURCE_PASSWORD_ENV_VAR + ":"
                                    + ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD + "}"),
                    "El default de spring.datasource.password debe coincidir con DEFAULT_DATASOURCE_PASSWORD");
        }

        @Test
        @DisplayName("Debe registrar un error identificando variables sin exponer los valores de los secretos")
        void shouldLogErrorWithoutLeakingSecretValues() {
            Logger logger = (Logger) LoggerFactory.getLogger(ProductionSecretsValidator.class);
            ListAppender<ILoggingEvent> appender = new ListAppender<>();
            appender.start();
            logger.addAppender(appender);
            try {
                ProductionSecretsValidator validator = new ProductionSecretsValidator(
                        ProductionSecretsValidator.DEFAULT_JWT_SECRET,
                        ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD);

                assertThrows(IllegalStateException.class, validator::afterPropertiesSet);

                assertFalse(appender.list.isEmpty(), "Debe registrar al menos un evento de log");
                assertTrue(appender.list.stream().allMatch(event -> event.getLevel() == Level.ERROR),
                        "La validación fallida debe registrarse con nivel ERROR");
                String logged = appender.list.stream()
                        .map(ILoggingEvent::getFormattedMessage)
                        .collect(Collectors.joining("\n"));
                assertTrue(logged.contains(ProductionSecretsValidator.JWT_SECRET_ENV_VAR));
                assertTrue(logged.contains(ProductionSecretsValidator.DATASOURCE_PASSWORD_ENV_VAR));
                assertFalse(logged.contains(ProductionSecretsValidator.DEFAULT_JWT_SECRET),
                        "El log no debe contener el valor del secreto JWT");
                assertFalse(logged.contains(ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD),
                        "El log no debe contener el valor de la contraseña de base de datos");
            } finally {
                logger.detachAppender(appender);
                appender.stop();
            }
        }
    }

    @Nested
    @DisplayName("Registro del bean por perfil y arranque del contexto")
    class ProfileRegistration {

        private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
                .withUserConfiguration(PlaceholderConfiguration.class, ProductionSecretsValidator.class);

        @Test
        @DisplayName("No debe registrar el validador ni fallar cuando el perfil prod no está activo")
        void shouldNotRegisterValidatorOutsideProdProfile() {
            contextRunner.run(context -> {
                assertFalse(context.getStartupFailure() != null,
                        "El contexto no debe fallar fuera del perfil prod");
                assertEquals(0, context.getBeanNamesForType(ProductionSecretsValidator.class).length,
                        "El validador no debe registrarse sin perfil prod");
            });
        }

        @Test
        @DisplayName("Debe registrar el validador y arrancar con perfil prod y secretos seguros")
        void shouldRegisterValidatorAndStartWithSecureSecretsInProd() {
            contextRunner
                    .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                    .withPropertyValues(
                            "jwt.secret=" + SECURE_JWT_SECRET,
                            "spring.datasource.password=" + SECURE_DATASOURCE_PASSWORD)
                    .run(context -> {
                        assertFalse(context.getStartupFailure() != null,
                                "El contexto no debe fallar con secretos seguros en prod");
                        assertEquals(1, context.getBeanNamesForType(ProductionSecretsValidator.class).length,
                                "El validador debe estar registrado con perfil prod");
                    });
        }

        @Test
        @DisplayName("Debe rechazar el contexto con perfil prod cuando los secretos no están definidos")
        void shouldFailContextWithProdProfileAndMissingSecrets() {
            contextRunner
                    .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                    .run(context -> {
                        Throwable failure = context.getStartupFailure();
                        assertNotNull(failure, "El arranque debe fallar con secretos por defecto en prod");
                        Throwable rootCause = rootCause(failure);
                        assertTrue(rootCause instanceof IllegalStateException,
                                "La causa raíz debe ser IllegalStateException");
                        String message = rootCause.getMessage();
                        assertNotNull(message);
                        assertTrue(message.contains(ProductionSecretsValidator.JWT_SECRET_ENV_VAR));
                        assertTrue(message.contains(ProductionSecretsValidator.DATASOURCE_PASSWORD_ENV_VAR));
                        assertFalse(message.contains(ProductionSecretsValidator.DEFAULT_JWT_SECRET));
                        assertFalse(message.contains(ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD));
                    });
        }

        @Test
        @DisplayName("Debe rechazar el contexto con perfil prod cuando solo el secreto JWT es de desarrollo")
        void shouldFailContextWithProdProfileAndDefaultJwtSecret() {
            contextRunner
                    .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                    .withPropertyValues(
                            "jwt.secret=" + ProductionSecretsValidator.DEFAULT_JWT_SECRET,
                            "spring.datasource.password=" + SECURE_DATASOURCE_PASSWORD)
                    .run(context -> {
                        Throwable failure = context.getStartupFailure();
                        assertNotNull(failure, "El arranque debe fallar con JWT_SECRET por defecto");
                        Throwable rootCause = rootCause(failure);
                        assertTrue(rootCause instanceof IllegalStateException);
                        String message = rootCause.getMessage();
                        assertNotNull(message);
                        assertTrue(message.contains(ProductionSecretsValidator.JWT_SECRET_ENV_VAR));
                        assertFalse(message.contains(ProductionSecretsValidator.DATASOURCE_PASSWORD_ENV_VAR));
                        assertFalse(message.contains(ProductionSecretsValidator.DEFAULT_JWT_SECRET));
                    });
        }

        @Test
        @DisplayName("Debe rechazar el contexto con perfil prod cuando solo la contraseña de base de datos es de desarrollo")
        void shouldFailContextWithProdProfileAndDefaultDatasourcePassword() {
            contextRunner
                    .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
                    .withPropertyValues(
                            "jwt.secret=" + SECURE_JWT_SECRET,
                            "spring.datasource.password=" + ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD)
                    .run(context -> {
                        Throwable failure = context.getStartupFailure();
                        assertNotNull(failure, "El arranque debe fallar con contraseña de BD por defecto");
                        Throwable rootCause = rootCause(failure);
                        assertTrue(rootCause instanceof IllegalStateException);
                        String message = rootCause.getMessage();
                        assertNotNull(message);
                        assertTrue(message.contains(ProductionSecretsValidator.DATASOURCE_PASSWORD_ENV_VAR));
                        assertFalse(message.contains(ProductionSecretsValidator.JWT_SECRET_ENV_VAR));
                        assertFalse(message.contains(ProductionSecretsValidator.DEFAULT_DATASOURCE_PASSWORD));
                    });
        }

        private Throwable rootCause(Throwable throwable) {
            Throwable current = throwable;
            while (current.getCause() != null && current.getCause() != current) {
                current = current.getCause();
            }
            return current;
        }
    }

    /**
     * Configuración mínima para resolver placeholders {@code ${...}} en {@code @Value} durante
     * las pruebas de contexto ligero sin cargar la aplicación completa.
     */
    @Configuration
    static class PlaceholderConfiguration {

        @Bean
        static PropertySourcesPlaceholderConfigurer propertySourcesPlaceholderConfigurer() {
            return new PropertySourcesPlaceholderConfigurer();
        }
    }
}
