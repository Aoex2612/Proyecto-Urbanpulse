package org.bulbaseros.controller.v2;

import lombok.RequiredArgsConstructor;
import org.bulbaseros.dto.v2.AttachmentMigrationSummary;
import org.bulbaseros.service.AttachmentMigrationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controlador REST administrativo para ejecutar la migración idempotente de adjuntos históricos a Cloudinary.
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@RestController
@RequestMapping("/api/v2/admin/attachments")
@RequiredArgsConstructor
public class AdminAttachmentControllerV2 {

    private final AttachmentMigrationService attachmentMigrationService;

    /**
     * Lanza la migración bajo demanda de adjuntos locales ({@code /uploads/**}) hacia Cloudinary.
     * Solo accesible para usuarios con rol {@code ADMIN}.
     *
     * @return Resumen de la migración con contadores de migrados, omitidos y fallidos.
     */
    @PostMapping("/migrate")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<AttachmentMigrationSummary> migrateAttachments() {
        return ResponseEntity.ok(attachmentMigrationService.migrateLocalAttachments());
    }
}
