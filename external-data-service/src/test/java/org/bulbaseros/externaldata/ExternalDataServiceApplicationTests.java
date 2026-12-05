package org.bulbaseros.externaldata;

import org.bulbaseros.externaldata.client.AemetClient;
import org.bulbaseros.externaldata.client.EmtClient;
import org.bulbaseros.externaldata.repository.AemetWeatherRepository;
import org.bulbaseros.externaldata.repository.EmtArrivalRepository;
import org.bulbaseros.externaldata.repository.EmtStopRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Verifica que el contexto de Spring del microservicio carga correctamente.
 *
 * <p>Se excluye la auto-configuración de MongoDB para no requerir un servidor real
 * en esta tarea. Los clientes y repositorios se sustituyen por mocks para que las
 * tareas programadas no hagan llamadas de red al arrancar el contexto.</p>
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.autoconfigure.mongo.MongoAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.mongo.MongoDataAutoConfiguration,"
                + "org.springframework.boot.autoconfigure.data.mongo.MongoRepositoriesAutoConfiguration"
})
class ExternalDataServiceApplicationTests {

    @MockitoBean
    private AemetClient aemetClient;

    @MockitoBean
    private EmtClient emtClient;

    @MockitoBean
    private AemetWeatherRepository aemetWeatherRepository;

    @MockitoBean
    private EmtStopRepository emtStopRepository;

    @MockitoBean
    private EmtArrivalRepository emtArrivalRepository;

    /**
     * Comprueba que el contexto de la aplicación arranca sin errores.
     */
    @Test
    void contextLoads() {
    }
}
