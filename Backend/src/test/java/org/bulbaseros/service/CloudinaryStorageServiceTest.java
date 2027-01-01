package org.bulbaseros.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.bulbaseros.config.CloudinaryConfig;
import org.bulbaseros.service.resilience.CircuitBreaker;
import org.bulbaseros.service.resilience.CircuitState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para {@link CloudinaryStorageService}.
 */
@ExtendWith(MockitoExtension.class)
class CloudinaryStorageServiceTest {

    @Mock
    private Cloudinary cloudinary;

    @Mock
    private Uploader uploader;

    @Mock
    private CloudinaryConfig cloudinaryConfig;

    private CircuitBreaker circuitBreaker;
    private SimpleMeterRegistry meterRegistry;
    private CloudinaryStorageService service;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        circuitBreaker = new CircuitBreaker("cloudinary", 2, 0.5, 30_000L, meterRegistry);
        lenient().when(cloudinary.uploader()).thenReturn(uploader);
        lenient().when(cloudinaryConfig.hasCredentials()).thenReturn(true);
        service = new CloudinaryStorageService(cloudinary, cloudinaryConfig, circuitBreaker);
    }

    @Test
    @DisplayName("uploadImage devuelve secure_url HTTPS y public_id cuando Cloudinary responde OK")
    void uploadImage_success() throws Exception {
        when(uploader.upload(any(byte[].class), anyMap())).thenReturn(Map.of(
                "secure_url", "https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/abc.jpg",
                "public_id", "urbanpulse/incidents/abc"
        ));

        CloudinaryStorageService.CloudinaryUploadResult result =
                service.uploadImage("img".getBytes(), "foto.jpg", "image/jpeg");

        assertEquals("https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/abc.jpg", result.secureUrl());
        assertEquals("urbanpulse/incidents/abc", result.publicId());
        assertEquals(CircuitState.CLOSED, circuitBreaker.getState());
    }

    @Test
    @DisplayName("uploadImage devuelve 503 cuando faltan credenciales")
    void uploadImage_notConfigured_returns503() {
        when(cloudinaryConfig.hasCredentials()).thenReturn(false);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.uploadImage("img".getBytes(), "foto.jpg", "image/jpeg")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
    }

    @Test
    @DisplayName("uploadImage devuelve 503 y abre CircuitBreaker tras fallos consecutivos")
    void uploadImage_failuresOpenCircuitBreaker() throws Exception {
        when(uploader.upload(any(byte[].class), anyMap())).thenThrow(new IOException("Cloudinary caído"));

        assertThrows(ResponseStatusException.class, () -> service.uploadImage("1".getBytes(), "a.jpg", "image/jpeg"));
        assertThrows(ResponseStatusException.class, () -> service.uploadImage("2".getBytes(), "b.jpg", "image/jpeg"));

        assertTrue(circuitBreaker.isOpen());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.uploadImage("3".getBytes(), "c.jpg", "image/jpeg")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
        assertTrue(meterRegistry.find("urbanpulse_circuit_breaker_calls_total")
                .tag("dependency", "cloudinary")
                .tag("outcome", "rejected")
                .counter()
                .count() >= 1.0);
    }

    @Test
    @DisplayName("deleteImage invoca destroy en Cloudinary cuando result es ok")
    void deleteImage_success() throws Exception {
        when(uploader.destroy(eq("urbanpulse/incidents/abc"), anyMap())).thenReturn(Map.of("result", "ok"));

        service.deleteImage("urbanpulse/incidents/abc");

        verify(uploader).destroy(eq("urbanpulse/incidents/abc"), anyMap());
    }

    @Test
    @DisplayName("deleteImage lanza 503 cuando Cloudinary no confirma el borrado")
    void deleteImage_remoteFailure_returns503() throws Exception {
        when(uploader.destroy(eq("urbanpulse/incidents/abc"), anyMap())).thenReturn(Map.of("result", "error"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.deleteImage("urbanpulse/incidents/abc")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
    }
}
