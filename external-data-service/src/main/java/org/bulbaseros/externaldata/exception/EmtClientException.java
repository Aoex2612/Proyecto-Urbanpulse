package org.bulbaseros.externaldata.exception;

/**
 * Error al comunicarse con el portal de datos abiertos o la API de EMT Málaga.
 *
 * <p>La ingesta captura esta excepción para conservar la última copia válida
 * almacenada en lugar de sobrescribirla con datos incompletos.</p>
 */
public class EmtClientException extends RuntimeException {

    /**
     * Crea la excepción con un mensaje descriptivo.
     *
     * @param message detalle del fallo
     */
    public EmtClientException(String message) {
        super(message);
    }

    /**
     * Crea la excepción con un mensaje y la causa original.
     *
     * @param message detalle del fallo
     * @param cause   causa original
     */
    public EmtClientException(String message, Throwable cause) {
        super(message, cause);
    }
}
