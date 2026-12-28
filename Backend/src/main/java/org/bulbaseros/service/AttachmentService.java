package org.bulbaseros.service;

import lombok.extern.slf4j.Slf4j;
import org.bulbaseros.dto.AttachmentResponse;
import org.bulbaseros.dto.v2.AttachmentResponseV2;
import org.bulbaseros.entity.ArchivoAdjunto;
import org.bulbaseros.entity.CitizenReport;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.exception.IncidentNotFoundException;
import org.bulbaseros.mappers.AttachmentMapper;
import org.bulbaseros.mappers.AttachmentMapperV2;
import org.bulbaseros.repository.ArchivoAdjuntoRepository;
import org.bulbaseros.repository.CitizenReportRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Servicio de lógica de negocio para la gestión, almacenamiento y validación de archivos multimedia adjuntos a incidencias.
 * <p>
 * Valida formatos permitidos (JPEG y PNG), restricciones de tamaño máximo (5MB),
 * delega el almacenamiento externo a {@link CloudinaryStorageService} y registra
 * los metadatos correspondientes (URL segura e identificador público remoto) en la base de datos.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@Service
@Slf4j
public class AttachmentService {

    /**
     * Conjunto de tipos MIME permitidos para la carga de adjuntos multimedia.
     */
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of("image/jpeg", "image/png", "image/jpg");

    /**
     * Tamaño máximo permitido por archivo adjunto (5 Megabytes = 5.242.880 bytes).
     */
    public static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024;

    private final IncidenciaRepository incidenciaRepository;
    private final ArchivoAdjuntoRepository archivoAdjuntoRepository;
    private final AttachmentMapper attachmentMapper;
    private final AttachmentMapperV2 attachmentMapperV2;
    private final CitizenReportRepository citizenReportRepository;
    private final UserRepository userRepository;
    private final CloudinaryStorageService cloudinaryStorageService;

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    public AttachmentService(
            IncidenciaRepository incidenciaRepository,
            ArchivoAdjuntoRepository archivoAdjuntoRepository,
            AttachmentMapper attachmentMapper
    ) {
        this(incidenciaRepository, archivoAdjuntoRepository, attachmentMapper, new AttachmentMapperV2(), null, null, null);
    }

    public AttachmentService(
            IncidenciaRepository incidenciaRepository,
            ArchivoAdjuntoRepository archivoAdjuntoRepository,
            AttachmentMapper attachmentMapper,
            AttachmentMapperV2 attachmentMapperV2,
            CitizenReportRepository citizenReportRepository,
            UserRepository userRepository
    ) {
        this(incidenciaRepository, archivoAdjuntoRepository, attachmentMapper, attachmentMapperV2, citizenReportRepository, userRepository, null);
    }

    @Autowired
    public AttachmentService(
            IncidenciaRepository incidenciaRepository,
            ArchivoAdjuntoRepository archivoAdjuntoRepository,
            AttachmentMapper attachmentMapper,
            @Autowired(required = false) AttachmentMapperV2 attachmentMapperV2,
            @Autowired(required = false) CitizenReportRepository citizenReportRepository,
            @Autowired(required = false) UserRepository userRepository,
            @Autowired(required = false) CloudinaryStorageService cloudinaryStorageService
    ) {
        this.incidenciaRepository = incidenciaRepository;
        this.archivoAdjuntoRepository = archivoAdjuntoRepository;
        this.attachmentMapper = attachmentMapper;
        this.attachmentMapperV2 = attachmentMapperV2 != null ? attachmentMapperV2 : new AttachmentMapperV2();
        this.citizenReportRepository = citizenReportRepository;
        this.userRepository = userRepository;
        this.cloudinaryStorageService = cloudinaryStorageService;
    }

    /**
     * Almacena un archivo multimedia en disco y registra sus metadatos vinculados a una incidencia.
     *
     * @param incidentId Identificador único de la incidencia receptora del adjunto.
     * @param file       Archivo multipart recibido en la petición HTTP.
     * @return DTO {@link AttachmentResponse} con los datos del archivo almacenado.
     * @throws IncidentNotFoundException Si la incidencia indicada no existe.
     * @throws ResponseStatusException  Si el archivo está vacío, excede el tamaño máximo o posee un formato no permitido.
     */
    @Transactional
    public AttachmentResponse uploadAttachment(Long incidentId, MultipartFile file) {
        return uploadAttachment(incidentId, null, file);
    }

    /**
     * Almacena un archivo multimedia en disco y lo vincula a una incidencia y, opcionalmente,
     * al reporte ciudadano concreto que lo aporto.
     *
     * @param incidentId    Identificador unico de la incidencia receptora.
     * @param reportPublicId Identificador publico del reporte ciudadano (opcional).
     * @param file          Archivo multipart recibido en la peticion HTTP.
     * @return DTO {@link AttachmentResponse} con los datos del archivo almacenado.
     */
    @Transactional
    public AttachmentResponse uploadAttachment(Long incidentId, UUID reportPublicId, MultipartFile file) {
        return uploadAttachment(incidentId, reportPublicId, file, null);
    }

    /**
     * Almacena un archivo multimedia vinculado opcionalmente a un reporte ciudadano, validando
     * que el usuario autenticado sea el autor del reporte salvo que sea operador o administrador.
     *
     * @param incidentId     Identificador unico de la incidencia receptora.
     * @param reportPublicId Identificador publico del reporte ciudadano (opcional).
     * @param file           Archivo multipart recibido en la peticion HTTP.
     * @param userEmail      Correo del usuario autenticado (opcional en flujos internos).
     * @return DTO {@link AttachmentResponse} con los datos del archivo almacenado.
     */
    @Transactional
    public AttachmentResponse uploadAttachment(Long incidentId, UUID reportPublicId, MultipartFile file,
                                               String userEmail) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El archivo adjunto no puede estar vacío.");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_MIME_TYPES.contains(contentType.toLowerCase())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Formato de archivo no permitido. Solo se aceptan imágenes JPEG y PNG."
            );
        }

        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "El archivo supera el tamaño máximo permitido de 5MB."
            );
        }

        Incidencia incident = incidenciaRepository.findById(incidentId)
                .orElseThrow(() -> new IncidentNotFoundException(incidentId));

        CitizenReport citizenReport = null;
        if (reportPublicId != null) {
            if (citizenReportRepository == null) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Servicio de reportes no disponible");
            }
            citizenReport = citizenReportRepository.findByPublicId(reportPublicId)
                    .orElseThrow(() -> new IncidentNotFoundException("Reporte no encontrado con publicId: " + reportPublicId));
            if (citizenReport.getIncident() == null || !incidentId.equals(citizenReport.getIncident().getId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El reporte indicado no pertenece a la incidencia");
            }
            validateReportOwnership(citizenReport, userEmail);
        }

        String originalFilename = file.getOriginalFilename() != null ? StringUtils.cleanPath(file.getOriginalFilename()) : "attachment.jpg";
        if (originalFilename.contains("..")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre del archivo contiene caracteres inválidos.");
        }

        if (cloudinaryStorageService == null) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio de almacenamiento externo de imágenes no está disponible."
            );
        }

        byte[] fileBytes;
        try {
            fileBytes = file.getBytes();
        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Error al leer el archivo multimedia recibido.",
                    e
            );
        }

        CloudinaryStorageService.CloudinaryUploadResult uploadResult =
                cloudinaryStorageService.uploadImage(fileBytes, originalFilename, contentType);

        ArchivoAdjunto attachment = ArchivoAdjunto.builder()
                .incident(incident)
                .citizenReport(citizenReport)
                .fileName(originalFilename)
                .fileUrl(uploadResult.secureUrl())
                .cloudinaryPublicId(uploadResult.publicId())
                .mimeType(contentType)
                .fileSizeBytes(file.getSize())
                .uploadedAt(OffsetDateTime.now())
                .build();

        AtomicBoolean compensated = new AtomicBoolean(false);
        registerRollbackCompensation(uploadResult.publicId(), compensated);

        ArchivoAdjunto saved;
        try {
            saved = archivoAdjuntoRepository.save(attachment);
        } catch (RuntimeException ex) {
            if (compensated.compareAndSet(false, true)) {
                compensateCloudinaryUpload(uploadResult.publicId(), ex);
            }
            throw ex;
        }
        return attachmentMapper.toDto(saved);
    }

    /**
     * Registra una sincronizacion transaccional para compensar la subida en Cloudinary si la
     * transaccion no llega a confirmarse (rollback o fallo al hacer commit).
     *
     * @param publicId    Identificador publico del recurso en Cloudinary.
     * @param compensated Bandera para evitar compensar dos veces el mismo recurso.
     */
    private void registerRollbackCompensation(String publicId, AtomicBoolean compensated) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED && compensated.compareAndSet(false, true)) {
                    compensateCloudinaryUpload(publicId, null);
                }
            }
        });
    }

    /**
     * Intenta eliminar el recurso remoto en Cloudinary cuando falla la persistencia en base de datos
     * tras una subida exitosa, evitando recursos huerfanos. Cualquier fallo secundario se registra
     * en log sin ocultar la excepcion original.
     *
     * @param publicId         Identificador publico del recurso en Cloudinary.
     * @param originalFailure  Excepcion original producida al persistir el adjunto (puede ser {@code null} en rollback).
     */
    private void compensateCloudinaryUpload(String publicId, RuntimeException originalFailure) {
        if (publicId == null || publicId.isBlank() || cloudinaryStorageService == null) {
            return;
        }
        try {
            cloudinaryStorageService.deleteImage(publicId);
            log.warn("Subida compensada en Cloudinary tras fallo de persistencia/commit: publicId={}", publicId);
        } catch (RuntimeException deleteEx) {
            String cause = originalFailure != null ? originalFailure.getMessage() : "transaccion no confirmada";
            log.error(
                    "No se pudo compensar la subida en Cloudinary (publicId={}) tras fallo de persistencia: {}. Causa original: {}",
                    publicId, deleteEx.getMessage(), cause
            );
        }
    }

    /**
     * Comprueba que el usuario autenticado pueda asociar un adjunto al reporte indicado (RF-1b).
     * <p>
     * Solo el autor del reporte o un usuario con rol {@code OPERATOR} o {@code ADMIN} pueden
     * adjuntar evidencias; en caso contrario se rechaza con HTTP 403.
     * </p>
     *
     * @param report    Reporte ciudadano destino del adjunto.
     * @param userEmail Correo del usuario autenticado ({@code null} en flujos internos).
     */
    private void validateReportOwnership(CitizenReport report, String userEmail) {
        if (userEmail == null || userEmail.isBlank()) {
            return;
        }
        Usuario user = userRepository != null
                ? userRepository.findByEmail(userEmail.trim().toLowerCase()).orElse(null)
                : null;
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no autenticado");
        }
        boolean privileged = user.getRole() == RolUsuario.OPERATOR || user.getRole() == RolUsuario.ADMIN;
        boolean isAuthor = report.getReporter() != null && user.getId().equals(report.getReporter().getId());
        if (!privileged && !isAuthor) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "No puedes asociar adjuntos a un reporte de otro ciudadano");
        }
    }

    /**
     * Recupera todos los archivos adjuntos asociados a una incidencia urbana.
     *
     * @param incidentId Identificador único de la incidencia a consultar.
     * @return Lista de {@link AttachmentResponse} asociados a la incidencia en orden cronológico.
     * @throws IncidentNotFoundException Si la incidencia indicada no existe.
     */
    @Transactional(readOnly = true)
    public List<AttachmentResponse> getAttachmentsByIncidentId(Long incidentId) {
        if (!incidenciaRepository.existsById(incidentId)) {
            throw new IncidentNotFoundException(incidentId);
        }

        List<ArchivoAdjunto> attachments = archivoAdjuntoRepository.findByIncidentIdOrderByUploadedAtAsc(incidentId);
        return attachmentMapper.toDtoList(attachments);
    }

    @Transactional
    public AttachmentResponseV2 saveAttachmentV2(UUID incidentPublicId, MultipartFile file) {
        return saveAttachmentV2(incidentPublicId, null, file);
    }

    /**
     * Almacena un adjunto v2 vinculado opcionalmente a un reporte ciudadano.
     *
     * @param incidentPublicId UUID publico de la incidencia.
     * @param reportPublicId   UUID publico del reporte (opcional).
     * @param file             Archivo recibido.
     * @return DTO v2 del adjunto guardado.
     */
    @Transactional
    public AttachmentResponseV2 saveAttachmentV2(UUID incidentPublicId, UUID reportPublicId, MultipartFile file) {
        return saveAttachmentV2(incidentPublicId, reportPublicId, file, null);
    }

    /**
     * Almacena un adjunto v2 vinculado opcionalmente a un reporte ciudadano con control de propiedad.
     *
     * @param incidentPublicId UUID publico de la incidencia.
     * @param reportPublicId   UUID publico del reporte (opcional).
     * @param file             Archivo recibido.
     * @param userEmail        Correo del usuario autenticado.
     * @return DTO v2 del adjunto guardado.
     */
    @Transactional
    public AttachmentResponseV2 saveAttachmentV2(UUID incidentPublicId, UUID reportPublicId, MultipartFile file,
                                                 String userEmail) {
        Incidencia incident = incidenciaRepository.findByPublicId(incidentPublicId)
                .orElseThrow(() -> new IncidentNotFoundException("Incidencia no encontrada con publicId: " + incidentPublicId));

        AttachmentResponse v1Res = uploadAttachment(incident.getId(), reportPublicId, file, userEmail);

        ArchivoAdjunto saved = archivoAdjuntoRepository.findById(v1Res.getId())
                .orElseThrow(() -> new IllegalStateException("Adjunto guardado no encontrado"));
        return attachmentMapperV2.toDto(saved);
    }

    @Transactional(readOnly = true)
    public List<AttachmentResponseV2> getAttachmentsByIncidentPublicId(UUID incidentPublicId) {
        if (!incidenciaRepository.existsByPublicId(incidentPublicId)) {
            throw new IncidentNotFoundException("Incidencia no encontrada con publicId: " + incidentPublicId);
        }

        List<ArchivoAdjunto> attachments = archivoAdjuntoRepository.findByIncidentPublicIdOrderByUploadedAtAsc(incidentPublicId);
        return attachmentMapperV2.toDtoList(attachments);
    }

    /**
     * Elimina un archivo adjunto (en Cloudinary si procede y en base de datos) verificando permisos.
     *
     * @param incidentId   Identificador interno de la incidencia.
     * @param attachmentId Identificador interno del adjunto.
     * @param userEmail    Correo del usuario autenticado.
     */
    @Transactional
    public void deleteAttachment(Long incidentId, Long attachmentId, String userEmail) {
        ArchivoAdjunto attachment = archivoAdjuntoRepository.findById(attachmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Adjunto no encontrado"));
        if (attachment.getIncident() == null || !incidentId.equals(attachment.getIncident().getId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "El adjunto no pertenece a la incidencia indicada");
        }
        deleteAttachmentInternal(attachment, userEmail);
    }

    /**
     * Elimina un archivo adjunto en API v2 usando identificadores públicos UUID.
     *
     * @param incidentPublicId   UUID público de la incidencia.
     * @param attachmentPublicId UUID público del adjunto.
     * @param userEmail          Correo del usuario autenticado.
     */
    @Transactional
    public void deleteAttachmentByPublicId(UUID incidentPublicId, UUID attachmentPublicId, String userEmail) {
        ArchivoAdjunto attachment = archivoAdjuntoRepository.findByPublicId(attachmentPublicId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Adjunto no encontrado"));
        if (attachment.getIncident() == null || !incidentPublicId.equals(attachment.getIncident().getPublicId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "El adjunto no pertenece a la incidencia indicada");
        }
        deleteAttachmentInternal(attachment, userEmail);
    }

    private void deleteAttachmentInternal(ArchivoAdjunto attachment, String userEmail) {
        validateDeletePermission(attachment, userEmail);
        String cloudinaryPublicId = attachment.getCloudinaryPublicId();
        String fileUrl = attachment.getFileUrl();
        boolean isRemote = cloudinaryPublicId != null && !cloudinaryPublicId.isBlank();
        boolean isLocalHistorical = !isRemote && fileUrl != null && fileUrl.startsWith("/uploads/");

        if (isRemote && cloudinaryStorageService == null) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio de almacenamiento externo de imágenes no está disponible."
            );
        }

        archivoAdjuntoRepository.delete(attachment);

        Runnable cleanupAction = () -> {
            if (isRemote) {
                cloudinaryStorageService.deleteImage(cloudinaryPublicId);
            } else if (isLocalHistorical) {
                deleteLocalFileIfPresent(fileUrl);
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cleanupAction.run();
                }
            });
        } else {
            cleanupAction.run();
        }
        log.info("Adjunto eliminado correctamente: publicId={}", attachment.getPublicId());
    }

    /**
     * Elimina de forma idempotente un archivo local historico almacenado bajo {@code /uploads/}.
     * Valida que la ruta resuelta permanezca dentro de {@code uploadDir} para evitar path traversal.
     *
     * @param fileUrl URL relativa del archivo historico (debe comenzar por {@code /uploads/}).
     */
    private void deleteLocalFileIfPresent(String fileUrl) {
        String relativePath = fileUrl.substring("/uploads/".length());
        if (relativePath.isBlank() || relativePath.contains("..")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La ruta del archivo local no es válida.");
        }
        Path baseDir = Paths.get(uploadDir != null && !uploadDir.isBlank() ? uploadDir : "uploads")
                .toAbsolutePath()
                .normalize();
        Path targetPath = baseDir.resolve(relativePath).normalize();
        if (!targetPath.startsWith(baseDir)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La ruta del archivo local no es válida.");
        }
        try {
            boolean deleted = Files.deleteIfExists(targetPath);
            if (deleted) {
                log.info("Archivo local histórico eliminado: {}", targetPath);
            } else {
                log.warn("Archivo local histórico no encontrado en disco (borrado idempotente): {}", targetPath);
            }
        } catch (IOException e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "No se pudo eliminar el archivo local asociado al adjunto.",
                    e
            );
        }
    }

    private void validateDeletePermission(ArchivoAdjunto attachment, String userEmail) {
        if (userEmail == null || userEmail.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no autenticado");
        }
        Usuario user = userRepository != null
                ? userRepository.findByEmail(userEmail.trim().toLowerCase()).orElse(null)
                : null;
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no autenticado");
        }
        boolean privileged = user.getRole() == RolUsuario.OPERATOR || user.getRole() == RolUsuario.ADMIN;
        boolean isReportAuthor = attachment.getCitizenReport() != null
                && attachment.getCitizenReport().getReporter() != null
                && user.getId().equals(attachment.getCitizenReport().getReporter().getId());
        boolean isIncidentAuthor = attachment.getIncident() != null
                && attachment.getIncident().getCitizen() != null
                && user.getId().equals(attachment.getIncident().getCitizen().getId());

        if (!privileged && !isReportAuthor && !isIncidentAuthor) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "No tienes permisos para eliminar este archivo adjunto."
            );
        }
    }
}
