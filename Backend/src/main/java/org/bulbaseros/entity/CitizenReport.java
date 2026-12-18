package org.bulbaseros.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.CreationTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Entidad de dominio JPA que representa un reporte ciudadano individual vinculado a una
 * incidencia normalizada (relacion {@code N:1}).
 * <p>
 * Conserva la autoria, el texto descriptivo, las coordenadas, la fecha de envio y el estado
 * de revision de la unificacion. Las fotografias se asocian mediante {@link ArchivoAdjunto}
 * para no perder ninguna evidencia al consolidar reportes duplicados.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Entity
@Table(name = "citizen_reports")
public class CitizenReport {

    /**
     * Identificador unico secuencial del reporte (clave primaria).
     */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Identificador publico universal (UUID v4) del reporte para su exposicion en la API.
     */
    @Column(name = "public_id", nullable = false, unique = true)
    private UUID publicId;

    /**
     * Incidencia normalizada a la que queda vinculado este reporte.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incident_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Incidencia incident;

    /**
     * Ciudadano autor del reporte.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporter_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Usuario reporter;

    /**
     * Descripcion aportada por el ciudadano en este reporte concreto.
     */
    @Column(columnDefinition = "text")
    private String description;

    /**
     * Coordenada de latitud capturada en el momento del reporte.
     */
    @Column(nullable = false)
    private Double latitude;

    /**
     * Coordenada de longitud capturada en el momento del reporte.
     */
    @Column(nullable = false)
    private Double longitude;

    /**
     * Precision estimada de la captura geografica en metros (opcional).
     */
    @Column(name = "accuracy_meters")
    private Double accuracyMeters;

    /**
     * Direccion postal normalizada del reporte.
     */
    @Column(length = 255)
    private String address;

    /**
     * Distrito municipal del reporte.
     */
    @Column(length = 100)
    private String district;

    /**
     * Barrio o vecindario del reporte.
     */
    @Column(length = 100)
    private String neighborhood;

    /**
     * Estado de revision de la unificacion con la incidencia.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 20)
    private CitizenReportReviewStatus reviewStatus;

    /**
     * Marca temporal en que fue registrado el reporte.
     */
    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private OffsetDateTime createdAt;

    /**
     * Metodo callback ejecutado antes de persistir la entidad, asignando valores por defecto.
     */
    @PrePersist
    protected void onCreate() {
        if (this.publicId == null) {
            this.publicId = UUID.randomUUID();
        }
        if (this.createdAt == null) {
            this.createdAt = OffsetDateTime.now();
        }
        if (this.reviewStatus == null) {
            this.reviewStatus = CitizenReportReviewStatus.PENDING;
        }
    }
}
