package org.bulbaseros.externaldata;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Punto de entrada del microservicio de datos externos de UrbanPulse.
 *
 * <p>Gestiona la ingesta programada de AEMET y EMT y expone su contexto por REST.</p>
 */
@SpringBootApplication
@EnableScheduling
public class ExternalDataServiceApplication {

    /**
     * Arranca la aplicación Spring Boot.
     *
     * @param args argumentos de línea de comandos
     */
    public static void main(String[] args) {
        SpringApplication.run(ExternalDataServiceApplication.class, args);
    }
}
