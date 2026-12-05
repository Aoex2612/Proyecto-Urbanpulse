package org.bulbaseros.externaldata;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Verifica que el contexto de Spring del microservicio carga correctamente.
 *
 * <p>Se excluye la auto-configuración de MongoDB para no requerir un servidor real
 * en esta tarea.</p>
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.mongo.MongoRepositoriesAutoConfiguration"
})
class ExternalDataServiceApplicationTests {

    /**
     * Comprueba que el contexto de la aplicación arranca sin errores.
     */
    @Test
    void contextLoads() {
    }
}
