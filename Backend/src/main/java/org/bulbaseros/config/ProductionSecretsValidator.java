package org.bulbaseros.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Validador de arranque de secretos sensibles para el perfil de producción ({@code prod}).
 *
 * <p>Este componente solo se registra cuando el perfil activo es {@code prod}. Durante la
 * inicialización del contexto comprueba que {@code jwt.secret} y
 * {@code spring.datasource.password} hayan sido definidos con valores distintos de los defaults
 * de desarrollo. Si alguno está ausente, vacío, compuesto solo por espacios o coincide con el
 * valor por defecto, lanza una {@link IllegalStateException} que impide el arranque de la
 * aplicación e identifica la variable de entorno afectada ({@code JWT_SECRET} o
 * {@code SPRING_DATASOURCE_PASSWORD}) sin exponer nunca su valor en el mensaje ni en los logs.</p>
 *
 * <p>Los defaults de desarrollo se centralizan en las constantes públicas de esta clase y deben
 * mantenerse alineados con {@code application.properties}:</p>
 * <ul>
 *   <li>{@code jwt.secret=${JWT_SECRET:change-me-jwt-secret-min-32-chars}}</li>
 *   <li>{@code spring.datasource.password=${SPRING_DATASOURCE_PASSWORD:database}}</li>
 * </ul>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Component
@Profile("prod")
public class ProductionSecretsValidator implements InitializingBean {

    /** Nombre de la variable de entorno del secreto JWT. */
    public static final String JWT_SECRET_ENV_VAR = "JWT_SECRET";

    /** Nombre de la variable de entorno de la contraseña de base de datos. */
    public static final String DATASOURCE_PASSWORD_ENV_VAR = "SPRING_DATASOURCE_PASSWORD";

    /** Propiedad de Spring que contiene el secreto JWT. */
    public static final String JWT_SECRET_PROPERTY = "jwt.secret";

    /** Propiedad de Spring que contiene la contraseña de la base de datos. */
    public static final String DATASOURCE_PASSWORD_PROPERTY = "spring.datasource.password";

    /** Valor por defecto de desarrollo de {@code jwt.secret}; debe coincidir con {@code application.properties}. */
    public static final String DEFAULT_JWT_SECRET = "change-me-jwt-secret-min-32-chars";

    /** Valor por defecto de desarrollo de {@code spring.datasource.password}; debe coincidir con {@code application.properties}. */
    public static final String DEFAULT_DATASOURCE_PASSWORD = "database";

    private static final Logger LOG = LoggerFactory.getLogger(ProductionSecretsValidator.class);

    private final String jwtSecret;
    private final String datasourcePassword;

    /**
     * Construye el validador con los valores resueltos de las propiedades sensibles de la
     * aplicación. Los defaults de {@code @Value} coinciden deliberadamente con los de
     * {@code application.properties} para que el caso de variable ausente también sea rechazado
     * en producción.
     *
     * @param jwtSecret valor de la propiedad {@code jwt.secret}.
     * @param datasourcePassword valor de la propiedad {@code spring.datasource.password}.
     */
    public ProductionSecretsValidator(
            @Value("${" + JWT_SECRET_PROPERTY + ":" + DEFAULT_JWT_SECRET + "}") String jwtSecret,
            @Value("${" + DATASOURCE_PASSWORD_PROPERTY + ":" + DEFAULT_DATASOURCE_PASSWORD + "}") String datasourcePassword) {
        this.jwtSecret = jwtSecret;
        this.datasourcePassword = datasourcePassword;
    }

    /**
     * Ejecuta la validación de secretos al inicializar el bean, durante el arranque del contexto.
     *
     * @throws IllegalStateException si algún secreto está vacío o usa el valor por defecto de desarrollo.
     */
    @Override
    public void afterPropertiesSet() {
        validateSecrets();
    }

    /**
     * Valida que los secretos de producción no estén vacíos ni coincidan con los valores por
     * defecto de desarrollo. Registra un error e impide el arranque si la validación falla; el
     * mensaje identifica las variables de entorno afectadas sin incluir sus valores.
     *
     * @throws IllegalStateException si alguno de los secretos es inválido para producción.
     */
    public void validateSecrets() {
        List<String> failures = new ArrayList<>();

        if (isBlankOrDefault(jwtSecret, DEFAULT_JWT_SECRET)) {
            failures.add("La variable de entorno " + JWT_SECRET_ENV_VAR
                    + " (propiedad " + JWT_SECRET_PROPERTY + ") no está definida, está vacía"
                    + " o coincide con el valor por defecto de desarrollo.");
        }

        if (isBlankOrDefault(datasourcePassword, DEFAULT_DATASOURCE_PASSWORD)) {
            failures.add("La variable de entorno " + DATASOURCE_PASSWORD_ENV_VAR
                    + " (propiedad " + DATASOURCE_PASSWORD_PROPERTY + ") no está definida, está vacía"
                    + " o coincide con el valor por defecto de desarrollo.");
        }

        if (!failures.isEmpty()) {
            String message = "Configuración insegura para el perfil de producción: "
                    + String.join(" ", failures);
            LOG.error(message);
            throw new IllegalStateException(message);
        }

        LOG.info("Secretos de producción validados correctamente para {} y {}.",
                JWT_SECRET_PROPERTY, DATASOURCE_PASSWORD_PROPERTY);
    }

    /**
     * Comprueba si un valor es nulo, está vacío o compuesto solo por espacios, o coincide con el
     * default de desarrollo una vez recortados los espacios extremos.
     *
     * @param value valor a comprobar.
     * @param defaultValue valor por defecto de desarrollo.
     * @return {@code true} si el valor no es seguro para producción.
     */
    private boolean isBlankOrDefault(String value, String defaultValue) {
        return value == null || value.isBlank() || defaultValue.equals(value.trim());
    }
}
