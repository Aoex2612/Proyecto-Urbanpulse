package org.bulbaseros.service;

import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.dto.v2.AttachmentMigrationSummary;
import org.bulbaseros.entity.ArchivoAdjunto;
import org.bulbaseros.repository.ArchivoAdjuntoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Servicio de migración bajo demanda e idempotente de adjuntos históricos locales ({@code /uploads/**})
 * hacia Cloudinary.
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Service
@Slf4j
public class AttachmentMigrationService {

    private static final String LOCAL_PREFIX = "/uploads/";

    private final ArchivoAdjuntoRepository archivoAdjuntoRepository;
    private final CloudinaryStorageService cloudinaryStorageService;

    @Value("${app.upload.dir:uploads}")
    private String uploadDir = "uploads";

    public AttachmentMigrationService(
            ArchivoAdjuntoRepository archivoAdjuntoRepository,
            CloudinaryStorageService cloudinaryStorageService
    ) {
        this.archivoAdjuntoRepository = archivoAdjuntoRepository;
        this.cloudinaryStorageService = cloudinaryStorageService;
    }

    /**
     * Ejecuta la migración idempotente de los adjuntos locales pendientes hacia Cloudinary.
     * Los adjuntos ya migrados o no locales se omiten, y cualquier error individual se registra
     * sin interrumpir el resto del lote.
     *
     * @return Resumen {@link AttachmentMigrationSummary} con los contadores y errores.
     */
    @Transactional
    public AttachmentMigrationSummary migrateLocalAttachments() {
        List<ArchivoAdjunto> all = archivoAdjuntoRepository.findAll();
        int migrated = 0;
        int skipped = 0;
        int failed = 0;
        List<String> errors = new ArrayList<>();

        Path baseDir = Paths.get(uploadDir).toAbsolutePath().normalize();

        for (ArchivoAdjunto attachment : all) {
            String url = attachment.getFileUrl();
            boolean alreadyMigrated = url != null
                    && url.startsWith("https://")
                    && attachment.getCloudinaryPublicId() != null
                    && !attachment.getCloudinaryPublicId().isBlank();

            if (alreadyMigrated || url == null || !url.startsWith(LOCAL_PREFIX)) {
                skipped++;
                continue;
            }

            String relativeName = url.substring(LOCAL_PREFIX.length());
            if (relativeName.isBlank() || relativeName.contains("..")) {
                failed++;
                errors.add("Ruta local inválida para adjunto " + attachment.getPublicId() + ": " + url);
                continue;
            }

            Path filePath = baseDir.resolve(relativeName).normalize();
            if (!filePath.startsWith(baseDir) || !Files.exists(filePath)) {
                failed++;
                errors.add("Archivo local no encontrado para adjunto " + attachment.getPublicId() + ": " + relativeName);
                log.warn("Migración: archivo no encontrado para publicId={}, path={}", attachment.getPublicId(), relativeName);
                continue;
            }

            try {
                byte[] bytes = Files.readAllBytes(filePath);
                CloudinaryStorageService.CloudinaryUploadResult result =
                        cloudinaryStorageService.uploadImage(bytes, attachment.getFileName(), attachment.getMimeType());
                attachment.setFileUrl(result.secureUrl());
                attachment.setCloudinaryPublicId(result.publicId());
                archivoAdjuntoRepository.save(attachment);
                migrated++;
                log.info("Migración: adjunto {} migrado a Cloudinary publicId={}", attachment.getPublicId(), result.publicId());
            } catch (Exception e) {
                failed++;
                errors.add("Error migrando adjunto " + attachment.getPublicId() + ": " + e.getMessage());
                log.error("Migración: error al subir adjunto {}: {}", attachment.getPublicId(), e.getMessage());
            }
        }

        return AttachmentMigrationSummary.builder()
                .total(all.size())
                .migrated(migrated)
                .skipped(skipped)
                .failed(failed)
                .errors(errors)
                .build();
    }
}
