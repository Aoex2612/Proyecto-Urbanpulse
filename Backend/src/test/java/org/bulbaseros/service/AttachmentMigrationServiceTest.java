package org.bulbaseros.service;

import org.bulbaseros.dto.v2.AttachmentMigrationSummary;
import org.bulbaseros.entity.ArchivoAdjunto;
import org.bulbaseros.repository.ArchivoAdjuntoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias para {@link AttachmentMigrationService}.
 */
@ExtendWith(MockitoExtension.class)
class AttachmentMigrationServiceTest {

    @Mock
    private ArchivoAdjuntoRepository archivoAdjuntoRepository;

    @Mock
    private CloudinaryStorageService cloudinaryStorageService;

    @TempDir
    Path tempDir;

    private AttachmentMigrationService service;

    @BeforeEach
    void setUp() {
        service = new AttachmentMigrationService(archivoAdjuntoRepository, cloudinaryStorageService);
        ReflectionTestUtils.setField(service, "uploadDir", tempDir.toString());
    }

    @Test
    @DisplayName("Migra adjuntos locales, omite ya migrados y tolera archivos inexistentes")
    void migrateLocalAttachments_mixedBatch() throws Exception {
        Files.write(tempDir.resolve("ok.jpg"), "img-bytes".getBytes());

        ArchivoAdjunto localOk = ArchivoAdjunto.builder()
                .id(1L)
                .publicId(UUID.randomUUID())
                .fileName("ok.jpg")
                .fileUrl("/uploads/ok.jpg")
                .mimeType("image/jpeg")
                .fileSizeBytes(9L)
                .build();

        ArchivoAdjunto alreadyMigrated = ArchivoAdjunto.builder()
                .id(2L)
                .publicId(UUID.randomUUID())
                .fileName("done.jpg")
                .fileUrl("https://res.cloudinary.com/demo/image/upload/v1/done.jpg")
                .cloudinaryPublicId("urbanpulse/incidents/done")
                .mimeType("image/jpeg")
                .fileSizeBytes(10L)
                .build();

        ArchivoAdjunto missingFile = ArchivoAdjunto.builder()
                .id(3L)
                .publicId(UUID.randomUUID())
                .fileName("missing.jpg")
                .fileUrl("/uploads/missing.jpg")
                .mimeType("image/jpeg")
                .fileSizeBytes(12L)
                .build();

        when(archivoAdjuntoRepository.findAll()).thenReturn(List.of(localOk, alreadyMigrated, missingFile));
        when(cloudinaryStorageService.uploadImage(any(byte[].class), eq("ok.jpg"), eq("image/jpeg")))
                .thenReturn(new CloudinaryStorageService.CloudinaryUploadResult(
                        "https://res.cloudinary.com/demo/image/upload/v1/ok.jpg",
                        "urbanpulse/incidents/ok"
                ));

        AttachmentMigrationSummary summary = service.migrateLocalAttachments();

        assertEquals(3, summary.getTotal());
        assertEquals(1, summary.getMigrated());
        assertEquals(1, summary.getSkipped());
        assertEquals(1, summary.getFailed());
        assertEquals("https://res.cloudinary.com/demo/image/upload/v1/ok.jpg", localOk.getFileUrl());
        assertEquals("urbanpulse/incidents/ok", localOk.getCloudinaryPublicId());
        verify(archivoAdjuntoRepository).save(localOk);
    }
}
