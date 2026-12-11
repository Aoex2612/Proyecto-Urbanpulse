package org.bulbaseros.externaldata.repository;

import java.util.Optional;
import org.bulbaseros.externaldata.document.AemetWeather;
import org.springframework.data.mongodb.repository.MongoRepository;

/**
 * Repositorio de predicciones meteorológicas de AEMET (un documento por municipio).
 */
public interface AemetWeatherRepository extends MongoRepository<AemetWeather, String> {

    /**
     * Busca la predicción almacenada de un municipio.
     *
     * @param municipalityCode código INE del municipio
     * @return la predicción si existe
     */
    Optional<AemetWeather> findByMunicipalityCode(String municipalityCode);
}
