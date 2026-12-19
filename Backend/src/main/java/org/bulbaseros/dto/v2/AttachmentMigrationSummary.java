package org.bulbaseros.dto.v2;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Resumen de ejecución del proceso de migración idempotente de adjuntos históricos locales a Cloudinary.
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttachmentMigrationSummary {

    private int total;
    private int migrated;
    private int skipped;
    private int failed;
    private List<String> errors;
}
