package org.bulbaseros.service;

import org.bulbaseros.dto.AttachmentResponse;
import org.bulbaseros.entity.ArchivoAdjunto;
import org.bulbaseros.entity.CitizenReport;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.exception.IncidentNotFoundException;
import org.bulbaseros.mappers.AttachmentMapper;
import org.bulbaseros.repository.ArchivoAdjuntoRepository;
import org.bulbaseros.repository.CitizenReportRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Pruebas unitarias para {@link AttachmentService}.
 * <p>
 * Verifica la validación de archivos multimedia (MIME y tamaño), almacenamiento físico,
 * gestión de persistencia de metadatos y tratamiento de errores.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@ExtendWith(MockitoExtension.class)
class AttachmentServiceTest {

    @Mock
    private IncidenciaRepository incidenciaRepository;

    @Mock
    private ArchivoAdjuntoRepository archivoAdjuntoRepository;

    @Spy
    private AttachmentMapper attachmentMapper = new AttachmentMapper();

    @Mock
    private CitizenReportRepository citizenReportRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private CloudinaryStorageService cloudinaryStorageService;

    @InjectMocks
    private AttachmentService attachmentService;

    @TempDir
    Path tempUploadDir;

    private Incidencia testIncident;

    @BeforeEach
    void setUp() {
        testIncident = new Incidencia();
        testIncident.setId(100L);
        testIncident.setTitle("Farola rota");

        ReflectionTestUtils.setField(attachmentService, "uploadDir", tempUploadDir.toString());
    }

    @Test
    @DisplayName("Debería subir y almacenar exitosamente una imagen JPEG válida")
    void shouldUploadJpegSuccessfully() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "foto_farola.jpg",
                "image/jpeg",
                "contenido-de-prueba-imagen".getBytes()
        );

        when(incidenciaRepository.findById(100L)).thenReturn(Optional.of(testIncident));
        when(cloudinaryStorageService.uploadImage(any(byte[].class), eq("foto_farola.jpg"), eq("image/jpeg")))
                .thenReturn(new CloudinaryStorageService.CloudinaryUploadResult(
                        "https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/farola.jpg",
                        "urbanpulse/incidents/farola"
                ));
        when(archivoAdjuntoRepository.save(any(ArchivoAdjunto.class))).thenAnswer(invocation -> {
            ArchivoAdjunto a = invocation.getArgument(0);
            a.setId(1L);
            return a;
        });

        AttachmentResponse response = attachmentService.uploadAttachment(100L, file);

        assertNotNull(response);
        assertEquals(1L, response.getId());
        assertEquals(100L, response.getIncidentId());
        assertEquals("foto_farola.jpg", response.getFileName());
        assertEquals("image/jpeg", response.getMimeType());
        assertEquals("https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/farola.jpg", response.getFileUrl());

        ArgumentCaptor<ArchivoAdjunto> captor = ArgumentCaptor.forClass(ArchivoAdjunto.class);
        verify(archivoAdjuntoRepository).save(captor.capture());
        ArchivoAdjunto savedEntity = captor.getValue();
        assertEquals(testIncident, savedEntity.getIncident());
        assertEquals("foto_farola.jpg", savedEntity.getFileName());
        assertEquals("urbanpulse/incidents/farola", savedEntity.getCloudinaryPublicId());
    }

    @Test
    @DisplayName("Debería subir y almacenar exitosamente una imagen PNG válida")
    void shouldUploadPngSuccessfully() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "captura.png",
                "image/png",
                "bytes-png".getBytes()
        );

        when(incidenciaRepository.findById(100L)).thenReturn(Optional.of(testIncident));
        when(cloudinaryStorageService.uploadImage(any(byte[].class), eq("captura.png"), eq("image/png")))
                .thenReturn(new CloudinaryStorageService.CloudinaryUploadResult(
                        "https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/captura.png",
                        "urbanpulse/incidents/captura"
                ));
        when(archivoAdjuntoRepository.save(any(ArchivoAdjunto.class))).thenAnswer(invocation -> {
            ArchivoAdjunto a = invocation.getArgument(0);
            a.setId(2L);
            return a;
        });

        AttachmentResponse response = attachmentService.uploadAttachment(100L, file);

        assertNotNull(response);
        assertEquals("captura.png", response.getFileName());
        assertEquals("image/png", response.getMimeType());
        assertTrue(response.getFileUrl().endsWith(".png"));
    }

    @Test
    @DisplayName("Debería lanzar error 400 Bad Request si el archivo está vacío o es nulo")
    void shouldRejectEmptyOrNullFile() {
        MockMultipartFile emptyFile = new MockMultipartFile(
                "file",
                "vacio.jpg",
                "image/jpeg",
                new byte[0]
        );

        ResponseStatusException ex1 = assertThrows(
                ResponseStatusException.class,
                () -> attachmentService.uploadAttachment(100L, emptyFile)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex1.getStatusCode());

        ResponseStatusException ex2 = assertThrows(
                ResponseStatusException.class,
                () -> attachmentService.uploadAttachment(100L, null)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex2.getStatusCode());
    }

    @Test
    @DisplayName("Debería lanzar error 400 Bad Request si el tipo MIME no es JPEG ni PNG")
    void shouldRejectUnsupportedMimeType() {
        MockMultipartFile pdfFile = new MockMultipartFile(
                "file",
                "documento.pdf",
                "application/pdf",
                "fake-pdf".getBytes()
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> attachmentService.uploadAttachment(100L, pdfFile)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("Solo se aceptan imágenes JPEG y PNG"));
    }

    @Test
    @DisplayName("Debería lanzar error 400 Bad Request si el archivo supera el límite de 5MB")
    void shouldRejectOversizedFile() {
        byte[] oversizedBytes = new byte[(int) AttachmentService.MAX_FILE_SIZE_BYTES + 10];
        MockMultipartFile largeFile = new MockMultipartFile(
                "file",
                "pesada.jpg",
                "image/jpeg",
                oversizedBytes
        );

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> attachmentService.uploadAttachment(100L, largeFile)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason().contains("5MB"));
    }

    @Test
    @DisplayName("Debería lanzar IncidentNotFoundException si la incidencia no existe")
    void shouldThrowWhenIncidentNotFound() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "foto.jpg",
                "image/jpeg",
                "bytes".getBytes()
        );

        when(incidenciaRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(IncidentNotFoundException.class, () -> attachmentService.uploadAttachment(999L, file));
    }

    @Test
    @DisplayName("Debería rechazar nombres de archivo con path traversal (..)")
    void shouldRejectPathTraversal() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "../../etc/passwd",
                "image/jpeg",
                "bytes".getBytes()
        );

        when(incidenciaRepository.findById(100L)).thenReturn(Optional.of(testIncident));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> attachmentService.uploadAttachment(100L, file)
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    @DisplayName("Debería recuperar los archivos adjuntos de una incidencia existente")
    void shouldGetAttachmentsByIncidentId() {
        when(incidenciaRepository.existsById(100L)).thenReturn(true);

        ArchivoAdjunto a1 = ArchivoAdjunto.builder()
                .id(1L)
                .incident(testIncident)
                .fileName("foto1.jpg")
                .fileUrl("/uploads/foto1.jpg")
                .mimeType("image/jpeg")
                .fileSizeBytes(5000L)
                .build();

        when(archivoAdjuntoRepository.findByIncidentIdOrderByUploadedAtAsc(100L))
                .thenReturn(List.of(a1));

        List<AttachmentResponse> result = attachmentService.getAttachmentsByIncidentId(100L);

        assertEquals(1, result.size());
        assertEquals("foto1.jpg", result.get(0).getFileName());
    }

    @Test
    @DisplayName("Debería lanzar IncidentNotFoundException al consultar adjuntos de una incidencia inexistente")
    void shouldThrowWhenGettingAttachmentsOfNonExistentIncident() {
        when(incidenciaRepository.existsById(888L)).thenReturn(false);

        assertThrows(IncidentNotFoundException.class, () -> attachmentService.getAttachmentsByIncidentId(888L));
    }

    @Test
    @DisplayName("Debería rechazar con 403 un adjunto asociado al reporte de otro ciudadano")
    void shouldRejectAttachmentOnForeignReport() {
        MockMultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", "bytes".getBytes());
        Usuario author = buildUser(5L, "autor@urbanpulse.es", RolUsuario.CITIZEN);
        Usuario intruder = buildUser(6L, "intruso@urbanpulse.es", RolUsuario.CITIZEN);
        CitizenReport report = buildReport(author);

        when(incidenciaRepository.findById(100L)).thenReturn(Optional.of(testIncident));
        when(citizenReportRepository.findByPublicId(report.getPublicId())).thenReturn(Optional.of(report));
        when(userRepository.findByEmail("intruso@urbanpulse.es")).thenReturn(Optional.of(intruder));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> attachmentService.uploadAttachment(100L, report.getPublicId(), file, "intruso@urbanpulse.es"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(archivoAdjuntoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Debería permitir a un operador asociar un adjunto a un reporte ajeno")
    void shouldAllowOperatorToAttachOnForeignReport() {
        MockMultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", "bytes".getBytes());
        Usuario author = buildUser(5L, "autor@urbanpulse.es", RolUsuario.CITIZEN);
        Usuario operator = buildUser(7L, "operador@urbanpulse.es", RolUsuario.OPERATOR);
        CitizenReport report = buildReport(author);

        when(incidenciaRepository.findById(100L)).thenReturn(Optional.of(testIncident));
        when(citizenReportRepository.findByPublicId(report.getPublicId())).thenReturn(Optional.of(report));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));
        when(cloudinaryStorageService.uploadImage(any(byte[].class), eq("foto.jpg"), eq("image/jpeg")))
                .thenReturn(new CloudinaryStorageService.CloudinaryUploadResult(
                        "https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/op-foto.jpg",
                        "urbanpulse/incidents/op-foto"
                ));
        when(archivoAdjuntoRepository.save(any(ArchivoAdjunto.class))).thenAnswer(invocation -> {
            ArchivoAdjunto a = invocation.getArgument(0);
            a.setId(9L);
            return a;
        });

        AttachmentResponse response = attachmentService.uploadAttachment(100L, report.getPublicId(), file,
                "operador@urbanpulse.es");

        assertEquals(9L, response.getId());
        verify(archivoAdjuntoRepository).save(any(ArchivoAdjunto.class));
    }

    @Test
    @DisplayName("Debería compensar en Cloudinary si falla la persistencia tras la subida")
    void shouldCompensateCloudinaryUploadWhenSaveFails() {
        MockMultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", "bytes".getBytes());
        RuntimeException dbError = new RuntimeException("Fallo de base de datos");

        when(incidenciaRepository.findById(100L)).thenReturn(Optional.of(testIncident));
        when(cloudinaryStorageService.uploadImage(any(byte[].class), eq("foto.jpg"), eq("image/jpeg")))
                .thenReturn(new CloudinaryStorageService.CloudinaryUploadResult(
                        "https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/huerfana.jpg",
                        "urbanpulse/incidents/huerfana"
                ));
        when(archivoAdjuntoRepository.save(any(ArchivoAdjunto.class))).thenThrow(dbError);

        RuntimeException thrown = assertThrows(RuntimeException.class,
                () -> attachmentService.uploadAttachment(100L, file));

        assertSame(dbError, thrown);
        verify(cloudinaryStorageService).deleteImage("urbanpulse/incidents/huerfana");
    }

    @Test
    @DisplayName("Debería propagar el error original aunque falle el borrado compensatorio en Cloudinary")
    void shouldPreserveOriginalErrorWhenCompensationFails() {
        MockMultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", "bytes".getBytes());
        RuntimeException dbError = new RuntimeException("Fallo de persistencia original");

        when(incidenciaRepository.findById(100L)).thenReturn(Optional.of(testIncident));
        when(cloudinaryStorageService.uploadImage(any(byte[].class), eq("foto.jpg"), eq("image/jpeg")))
                .thenReturn(new CloudinaryStorageService.CloudinaryUploadResult(
                        "https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/huerfana2.jpg",
                        "urbanpulse/incidents/huerfana2"
                ));
        when(archivoAdjuntoRepository.save(any(ArchivoAdjunto.class))).thenThrow(dbError);
        doThrow(new RuntimeException("Fallo en Cloudinary"))
                .when(cloudinaryStorageService).deleteImage("urbanpulse/incidents/huerfana2");

        RuntimeException thrown = assertThrows(RuntimeException.class,
                () -> attachmentService.uploadAttachment(100L, file));

        assertSame(dbError, thrown);
        verify(cloudinaryStorageService).deleteImage("urbanpulse/incidents/huerfana2");
    }

    @Test
    @DisplayName("Debería eliminar recurso remoto en Cloudinary y registro en BBDD")
    void shouldDeleteRemoteAttachment() {
        Usuario operator = buildUser(7L, "operador@urbanpulse.es", RolUsuario.OPERATOR);
        UUID incidentPublicId = UUID.randomUUID();
        UUID attachmentPublicId = UUID.randomUUID();
        testIncident.setPublicId(incidentPublicId);

        ArchivoAdjunto attachment = ArchivoAdjunto.builder()
                .id(11L)
                .publicId(attachmentPublicId)
                .incident(testIncident)
                .fileName("remota.jpg")
                .fileUrl("https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/remota.jpg")
                .cloudinaryPublicId("urbanpulse/incidents/remota")
                .build();

        when(archivoAdjuntoRepository.findByPublicId(attachmentPublicId)).thenReturn(Optional.of(attachment));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));

        attachmentService.deleteAttachmentByPublicId(incidentPublicId, attachmentPublicId, "operador@urbanpulse.es");

        verify(cloudinaryStorageService).deleteImage("urbanpulse/incidents/remota");
        verify(archivoAdjuntoRepository).delete(attachment);
    }

    @Test
    @DisplayName("Debería eliminar archivo local histórico en /uploads y su registro en BBDD")
    void shouldDeleteLocalHistoricalAttachment() throws IOException {
        Usuario operator = buildUser(7L, "operador@urbanpulse.es", RolUsuario.OPERATOR);
        UUID incidentPublicId = UUID.randomUUID();
        UUID attachmentPublicId = UUID.randomUUID();
        testIncident.setPublicId(incidentPublicId);

        Path localFile = tempUploadDir.resolve("historico.jpg");
        Files.writeString(localFile, "contenido-historico");
        assertTrue(Files.exists(localFile));

        ArchivoAdjunto attachment = ArchivoAdjunto.builder()
                .id(12L)
                .publicId(attachmentPublicId)
                .incident(testIncident)
                .fileName("historico.jpg")
                .fileUrl("/uploads/historico.jpg")
                .cloudinaryPublicId(null)
                .build();

        when(archivoAdjuntoRepository.findByPublicId(attachmentPublicId)).thenReturn(Optional.of(attachment));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));

        attachmentService.deleteAttachmentByPublicId(incidentPublicId, attachmentPublicId, "operador@urbanpulse.es");

        assertFalse(Files.exists(localFile));
        verify(cloudinaryStorageService, never()).deleteImage(any());
        verify(archivoAdjuntoRepository).delete(attachment);
    }

    @Test
    @DisplayName("Debería compensar en Cloudinary si la transacción hace rollback tras guardar")
    void shouldCompensateCloudinaryUploadOnTransactionRollback() {
        MockMultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", "bytes".getBytes());

        when(incidenciaRepository.findById(100L)).thenReturn(Optional.of(testIncident));
        when(cloudinaryStorageService.uploadImage(any(byte[].class), eq("foto.jpg"), eq("image/jpeg")))
                .thenReturn(new CloudinaryStorageService.CloudinaryUploadResult(
                        "https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/rollback.jpg",
                        "urbanpulse/incidents/rollback"
                ));
        when(archivoAdjuntoRepository.save(any(ArchivoAdjunto.class))).thenAnswer(invocation -> {
            ArchivoAdjunto a = invocation.getArgument(0);
            a.setId(15L);
            return a;
        });

        TransactionSynchronizationManager.initSynchronization();
        try {
            attachmentService.uploadAttachment(100L, file);
            verify(cloudinaryStorageService, never()).deleteImage(any());

            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
            verify(cloudinaryStorageService).deleteImage("urbanpulse/incidents/rollback");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("No debería eliminar el recurso remoto si falla el borrado del registro en BBDD")
    void shouldNotDeleteRemoteFileWhenRepositoryDeleteFails() {
        Usuario operator = buildUser(7L, "operador@urbanpulse.es", RolUsuario.OPERATOR);
        UUID incidentPublicId = UUID.randomUUID();
        UUID attachmentPublicId = UUID.randomUUID();
        testIncident.setPublicId(incidentPublicId);

        ArchivoAdjunto attachment = ArchivoAdjunto.builder()
                .id(14L)
                .publicId(attachmentPublicId)
                .incident(testIncident)
                .fileName("remota-fallo.jpg")
                .fileUrl("https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/remota-fallo.jpg")
                .cloudinaryPublicId("urbanpulse/incidents/remota-fallo")
                .build();

        when(archivoAdjuntoRepository.findByPublicId(attachmentPublicId)).thenReturn(Optional.of(attachment));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));
        doThrow(new RuntimeException("Error al borrar en BBDD"))
                .when(archivoAdjuntoRepository).delete(attachment);

        assertThrows(RuntimeException.class,
                () -> attachmentService.deleteAttachmentByPublicId(incidentPublicId, attachmentPublicId, "operador@urbanpulse.es"));

        verify(cloudinaryStorageService, never()).deleteImage(any());
    }

    @Test
    @DisplayName("Debería eliminar de forma idempotente un adjunto local histórico cuyo archivo ya no existe")
    void shouldDeleteLocalHistoricalAttachmentIdempotentlyWhenMissing() {
        Usuario operator = buildUser(7L, "operador@urbanpulse.es", RolUsuario.OPERATOR);
        UUID incidentPublicId = UUID.randomUUID();
        UUID attachmentPublicId = UUID.randomUUID();
        testIncident.setPublicId(incidentPublicId);

        ArchivoAdjunto attachment = ArchivoAdjunto.builder()
                .id(13L)
                .publicId(attachmentPublicId)
                .incident(testIncident)
                .fileName("ausente.jpg")
                .fileUrl("/uploads/ausente.jpg")
                .cloudinaryPublicId(null)
                .build();

        when(archivoAdjuntoRepository.findByPublicId(attachmentPublicId)).thenReturn(Optional.of(attachment));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));

        attachmentService.deleteAttachmentByPublicId(incidentPublicId, attachmentPublicId, "operador@urbanpulse.es");

        verify(cloudinaryStorageService, never()).deleteImage(any());
        verify(archivoAdjuntoRepository).delete(attachment);
    }

    @Test
    @DisplayName("Debería compensar en Cloudinary si la transacción hace rollback tras guardar")
    void shouldCompensateCloudinaryUploadOnTransactionRollback() {
        MockMultipartFile file = new MockMultipartFile("file", "foto.jpg", "image/jpeg", "bytes".getBytes());

        when(incidenciaRepository.findById(100L)).thenReturn(Optional.of(testIncident));
        when(cloudinaryStorageService.uploadImage(any(byte[].class), eq("foto.jpg"), eq("image/jpeg")))
                .thenReturn(new CloudinaryStorageService.CloudinaryUploadResult(
                        "https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/rollback.jpg",
                        "urbanpulse/incidents/rollback"
                ));
        when(archivoAdjuntoRepository.save(any(ArchivoAdjunto.class))).thenAnswer(invocation -> {
            ArchivoAdjunto a = invocation.getArgument(0);
            a.setId(15L);
            return a;
        });

        TransactionSynchronizationManager.initSynchronization();
        try {
            attachmentService.uploadAttachment(100L, file);
            verify(cloudinaryStorageService, never()).deleteImage(any());

            for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
                sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
            verify(cloudinaryStorageService).deleteImage("urbanpulse/incidents/rollback");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    @DisplayName("No debería eliminar el recurso remoto si falla el borrado del registro en BBDD")
    void shouldNotDeleteRemoteFileWhenRepositoryDeleteFails() {
        Usuario operator = buildUser(7L, "operador@urbanpulse.es", RolUsuario.OPERATOR);
        UUID incidentPublicId = UUID.randomUUID();
        UUID attachmentPublicId = UUID.randomUUID();
        testIncident.setPublicId(incidentPublicId);

        ArchivoAdjunto attachment = ArchivoAdjunto.builder()
                .id(14L)
                .publicId(attachmentPublicId)
                .incident(testIncident)
                .fileName("remota-fallo.jpg")
                .fileUrl("https://res.cloudinary.com/demo/image/upload/v1/urbanpulse/incidents/remota-fallo.jpg")
                .cloudinaryPublicId("urbanpulse/incidents/remota-fallo")
                .build();

        when(archivoAdjuntoRepository.findByPublicId(attachmentPublicId)).thenReturn(Optional.of(attachment));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(operator));
        doThrow(new RuntimeException("Error al borrar en BBDD"))
                .when(archivoAdjuntoRepository).delete(attachment);

        assertThrows(RuntimeException.class,
                () -> attachmentService.deleteAttachmentByPublicId(incidentPublicId, attachmentPublicId, "operador@urbanpulse.es"));

        verify(cloudinaryStorageService, never()).deleteImage(any());
    }

    private Usuario buildUser(Long id, String email, RolUsuario role) {
        Usuario user = new Usuario(email, "hash", "Usuario Test", role);
        user.setId(id);
        return user;
    }

    private CitizenReport buildReport(Usuario author) {
        return CitizenReport.builder()
                .id(30L)
                .publicId(java.util.UUID.randomUUID())
                .incident(testIncident)
                .reporter(author)
                .latitude(36.7213)
                .longitude(-4.4214)
                .build();
    }
}
