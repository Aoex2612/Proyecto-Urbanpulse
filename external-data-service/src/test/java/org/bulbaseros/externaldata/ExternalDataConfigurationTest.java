package org.bulbaseros.externaldata;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.InputStream;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Verifica que la configuración del microservicio está externalizada mediante
 * placeholders {@code ${VARIABLE:default}} y que los defaults del perfil
 * {@code dev} están alineados con la configuración principal.
 */
class ExternalDataConfigurationTest {

    /**
     * Carga un archivo YAML de recursos como mapa anidado.
     *
     * @param resource ruta del recurso en el classpath
     * @return contenido del YAML como mapa
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> loadYaml(String resource) {
        try (InputStream stream = getClass().getClassLoader().getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("No se encontró el recurso " + resource);
            }
            return new Yaml().load(stream);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("No se pudo leer el recurso " + resource, e);
        }
    }

    /**
     * Navega por un mapa anidado usando una ruta separada por puntos.
     *
     * @param root mapa raíz
     * @param path ruta de claves separadas por puntos
     * @return valor encontrado
     */
    @SuppressWarnings("unchecked")
    private Object valueAt(Map<String, Object> root, String path) {
        Object current = root;
        for (String key : path.split("\\.")) {
            current = ((Map<String, Object>) current).get(key);
        }
        return current;
    }

    /**
     * Comprueba que todas las propiedades dependientes del entorno usan
     * placeholders con sus variables y defaults de desarrollo.
     */
    @Test
    void shouldExternalizeAllEnvironmentPropertiesWithDefaults() {
        Map<String, Object> config = loadYaml("application.yml");

        assertEquals("${SERVER_PORT:8081}", valueAt(config, "server.port"));

        String mongoUri = (String) valueAt(config, "spring.data.mongodb.uri");
        assertEquals("${EXTERNAL_DATA_MONGO_URI:mongodb://localhost:27017/urbanpulse_external}",
                mongoUri);

        assertEquals("${EXTERNAL_INTERNAL_API_KEY:}",
                valueAt(config, "external-data.internal-api-key"));
        assertEquals("${AEMET_API_KEY:}",
                valueAt(config, "external-data.aemet.api-key"));
        assertEquals("${AEMET_MUNICIPIO:29067}",
                valueAt(config, "external-data.aemet.municipio"));
        assertEquals("${AEMET_BASE_URL:https://opendata.aemet.es/opendata}",
                valueAt(config, "external-data.aemet.base-url"));
        assertEquals("${AEMET_CONNECT_TIMEOUT_MS:3000}",
                valueAt(config, "external-data.aemet.connect-timeout-ms"));
        assertEquals("${AEMET_READ_TIMEOUT_MS:3000}",
                valueAt(config, "external-data.aemet.read-timeout-ms"));
        assertEquals("${AEMET_REFRESH_MS:3600000}",
                valueAt(config, "external-data.aemet.refresh-ms"));

        assertEquals("${EMT_CATALOG_URL:https://datosabiertos.malaga.eu/recursos/transporte/EMT/EMTlineasYParadas/lineasyparadas.geojson}",
                valueAt(config, "external-data.emt.catalog-url"));
        assertEquals("${EMT_ARRIVALS_URL:https://www.emtmalaga.es/emt-no-oficial-api/api/GetEstimacionesByStopCode?stopCode={stopCode}}",
                valueAt(config, "external-data.emt.arrivals-url"));
        assertEquals("${EMT_CONNECT_TIMEOUT_MS:3000}",
                valueAt(config, "external-data.emt.connect-timeout-ms"));
        assertEquals("${EMT_READ_TIMEOUT_MS:3000}",
                valueAt(config, "external-data.emt.read-timeout-ms"));
        assertEquals("${EMT_REFRESH_MS:180000}",
                valueAt(config, "external-data.emt.refresh-ms"));
        assertEquals("${EMT_MAX_AGE_MS:300000}",
                valueAt(config, "external-data.emt.max-age-ms"));
        assertEquals("${EMT_MAX_CONCURRENCY:4}",
                valueAt(config, "external-data.emt.max-concurrency"));

        assertEquals("${CONTEXT_DEFAULT_RADIUS_METERS:1000}",
                valueAt(config, "external-data.context.default-radius-meters"));
    }

    /**
     * Comprueba que el perfil {@code dev} mantiene el mismo default de MongoDB
     * que la configuración principal.
     */
    @Test
    void shouldKeepDevProfileMongoDefaultAlignedWithMainConfig() {
        Map<String, Object> mainConfig = loadYaml("application.yml");
        Map<String, Object> devConfig = loadYaml("application-dev.yml");

        assertEquals(valueAt(mainConfig, "spring.data.mongodb.uri"),
                valueAt(devConfig, "spring.data.mongodb.uri"));
    }
}
