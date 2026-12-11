package org.bulbaseros.externaldata.exception;

/**
 * Error al comunicarse con AEMET OpenData o al interpretar su respuesta.
 *
 * <p>La ingesta captura esta excepción para conservar la última predicción
 * válida almacenada en lugar de sobrescribirla con datos incompletos.</p>
 */
public class AemetClientException extends RuntimeException {

    /**
     * Crea la excepción con un mensaje descriptivo.
     *
     * @param message detalle del fallo
     */
    public AemetClientException(String message) {
        super(message);
    }

    /**
     * Crea la excepción con un mensaje y la causa original.
     *
     * @param message detalle del fallo
     * @param cause   causa original
     */
    public AemetClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
