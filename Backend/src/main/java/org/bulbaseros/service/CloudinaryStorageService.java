package org.bulbaseros.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.config.CloudinaryConfig;
import org.bulbaseros.service.resilience.CircuitBreaker;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Servicio dedicado a la integración con Cloudinary para la subida y eliminación de imágenes adjuntas.
 * <p>
 * Aplica una verificación previa de credenciales (arranque seguro sin secretos), un timeout explícito
 * por operación y una instancia independiente de {@link CircuitBreaker} para aislar fallos del
 * proveedor externo respecto al resto del backend.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Service
@Slf4j
public class CloudinaryStorageService {

    /**
     * Resultado inmutable de una subida exitosa a Cloudinary.
     *
     * @param secureUrl URL pública segura ({@code https://}) del recurso.
     * @param publicId  Identificador público del recurso en Cloudinary.
     */
    public record CloudinaryUploadResult(String secureUrl, String publicId) {
    }

    private final Cloudinary cloudinary;
    private final CloudinaryConfig cloudinaryConfig;
    private final CircuitBreaker circuitBreaker;

    @Value("${cloudinary.folder:urbanpulse/incidents}")
    private String folder = "urbanpulse/incidents";

    @Value("${cloudinary.timeout-ms:5000}")
    private long timeoutMillis = 5000L;

    public CloudinaryStorageService(
            Cloudinary cloudinary,
            CloudinaryConfig cloudinaryConfig,
            @Qualifier("cloudinaryCircuitBreaker") CircuitBreaker circuitBreaker
    ) {
        this.cloudinary = cloudinary;
        this.cloudinaryConfig = cloudinaryConfig;
        this.circuitBreaker = circuitBreaker;
    }

    /**
     * Indica si las credenciales de Cloudinary están correctamente configuradas.
     *
     * @return {@code true} si el servicio está listo para operar.
     */
    public boolean isConfigured() {
        return cloudinary != null && cloudinaryConfig != null && cloudinaryConfig.hasCredentials();
    }

    /**
     * Sube una imagen a Cloudinary aplicando timeout dedicado y protección con {@link CircuitBreaker}.
     *
     * @param fileBytes   Contenido binario de la imagen.
     * @param fileName    Nombre original del archivo (solo para registro y depuración).
     * @param contentType Tipo MIME validado de la imagen.
     * @return {@link CloudinaryUploadResult} con la URL segura ({@code https://}) y el {@code public_id} remoto.
     * @throws ResponseStatusException {@code 503} si no hay credenciales, el circuito está abierto o Cloudinary falla.
     */
    @SuppressWarnings("unchecked")
    public CloudinaryUploadResult uploadImage(byte[] fileBytes, String fileName, String contentType) {
        ensureAvailable();

        try {
            Map<String, Object> options = ObjectUtils.asMap(
                    "folder", folder,
                    "resource_type", "image"
            );

            Map<String, Object> result = executeWithTimeout(() ->
                    cloudinary.uploader().upload(fileBytes, options)
            );

            String secureUrl = result != null ? asString(result.get("secure_url")) : null;
            String publicId = result != null ? asString(result.get("public_id")) : null;

            if (secureUrl == null || !secureUrl.startsWith("https://") || publicId == null || publicId.isBlank()) {
                circuitBreaker.recordFailure();
                log.error("Cloudinary devolvió una respuesta incompleta o no segura para fileName={}", fileName);
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "El servicio de imágenes devolvió una respuesta inválida. Inténtalo de nuevo más tarde."
                );
            }

            circuitBreaker.recordSuccess();
            log.info("Imagen subida a Cloudinary correctamente: publicId={}, contentType={}", publicId, contentType);
            return new CloudinaryUploadResult(secureUrl, publicId);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (TimeoutException e) {
            circuitBreaker.recordFailure();
            log.warn("Timeout ({} ms) al subir imagen '{}' a Cloudinary", timeoutMillis, fileName);
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio de imágenes tardó demasiado en responder. La incidencia se conserva; reintenta la subida."
            );
        } catch (Exception e) {
            circuitBreaker.recordFailure();
            log.error("Error al subir imagen '{}' a Cloudinary: {}", fileName, e.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo subir la imagen al servicio externo. La incidencia se conserva; reintenta la subida."
            );
        }
    }

    /**
     * Elimina una imagen previamente almacenada en Cloudinary.
     *
     * @param cloudinaryPublicId Identificador público del recurso en Cloudinary.
     * @throws ResponseStatusException {@code 503} si no hay credenciales, el circuito está abierto o falla el borrado remoto.
     */
    @SuppressWarnings("unchecked")
    public void deleteImage(String cloudinaryPublicId) {
        if (cloudinaryPublicId == null || cloudinaryPublicId.isBlank()) {
            return;
        }
        ensureAvailable();

        try {
            Map<String, Object> result = executeWithTimeout(() ->
                    cloudinary.uploader().destroy(cloudinaryPublicId, ObjectUtils.asMap("resource_type", "image"))
            );

            String status = result != null ? asString(result.get("result")) : null;
            if (!"ok".equalsIgnoreCase(status) && !"not found".equalsIgnoreCase(status)) {
                circuitBreaker.recordFailure();
                log.warn("Cloudinary no confirmó la eliminación de publicId={}, result={}", cloudinaryPublicId, status);
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "No se pudo confirmar la eliminación de la imagen en el servicio externo."
                );
            }

            circuitBreaker.recordSuccess();
            log.info("Imagen eliminada de Cloudinary: publicId={}, result={}", cloudinaryPublicId, status);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (TimeoutException e) {
            circuitBreaker.recordFailure();
            log.warn("Timeout ({} ms) al eliminar imagen publicId={} en Cloudinary", timeoutMillis, cloudinaryPublicId);
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio de imágenes tardó demasiado en responder al eliminar la imagen."
            );
        } catch (Exception e) {
            circuitBreaker.recordFailure();
            log.error("Error al eliminar imagen publicId={} en Cloudinary: {}", cloudinaryPublicId, e.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No se pudo eliminar la imagen en el servicio externo."
            );
        }
    }

    private void ensureAvailable() {
        if (!isConfigured()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio de almacenamiento externo de imágenes no está configurado."
            );
        }
        if (!circuitBreaker.allowExecution()) {
            log.warn("CircuitBreaker de Cloudinary en estado OPEN; operación rechazada temporalmente.");
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio de imágenes no está disponible temporalmente. Inténtalo de nuevo más tarde."
            );
        }
    }

    private <T> T executeWithTimeout(Callable<T> task) throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<T> future = executor.submit(task);
        try {
            return future.get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw e;
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception ex) {
                throw ex;
            }
            throw new RuntimeException(cause);
        } finally {
            executor.shutdownNow();
        }
    }

    private String asString(Object value) {
        return value != null ? value.toString() : null;
    }
}
