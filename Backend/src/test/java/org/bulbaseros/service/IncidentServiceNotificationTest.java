package org.bulbaseros.service;

import org.bulbaseros.dto.UpdateIncidentStatusRequest;
import org.bulbaseros.entity.CitizenReport;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.Incidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.entity.RolUsuario;
import org.bulbaseros.entity.Usuario;
import org.bulbaseros.mappers.IncidentMapper;
import org.bulbaseros.mappers.StatusChangeMapper;
import org.bulbaseros.repository.CambiosEstadoRepository;
import org.bulbaseros.repository.CitizenReportRepository;
import org.bulbaseros.repository.IncidenciaRepository;
import org.bulbaseros.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Pruebas unitarias de las notificaciones de cambio de estado emitidas por {@link IncidentService}
 * a los reportantes de una incidencia unificada (RF-10).
 * <p>
 * Verifica que cada ciudadano recibe un unico aviso aunque tenga varios reportes vinculados y que
 * los demas reportantes distintos tambien son notificados.
 * </p>
 *
 * @author UrbanPulse Team
 * @version 1.0
 */
@ExtendWith(MockitoExtension.class)
class IncidentServiceNotificationTest {

    @Mock
    private IncidenciaRepository incidenciaRepository;

    @Mock
    private CambiosEstadoRepository cambiosEstadoRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private MalagaOpenDataService malagaOpenDataService;

    @Mock
    private NotificationService notificationService;

    @Mock
    private CitizenReportRepository citizenReportRepository;

    private IncidentService incidentService;

    private Usuario testCitizen;
    private Usuario testOperator;
    private Usuario otherCitizen;

    /**
     * Inicializa el servicio con los repositorios mockeados y los usuarios de prueba.
     */
    @BeforeEach
    void setUp() {
        incidentService = new IncidentService(incidenciaRepository, cambiosEstadoRepository, userRepository,
                new IncidentMapper(), new StatusChangeMapper(), malagaOpenDataService,
                null, null, null, notificationService, null, null, null, null, null,
                citizenReportRepository, null);

        testCitizen = new Usuario("ciudadano@urbanpulse.es", "hash", "Juan Perez", RolUsuario.CITIZEN);
        testCitizen.setId(10L);
        testCitizen.setPublicId(UUID.randomUUID());

        testOperator = new Usuario("operador@urbanpulse.es", "hash", "Maria Lopez", RolUsuario.OPERATOR);
        testOperator.setId(20L);

        otherCitizen = new Usuario("otro@urbanpulse.es", "hash", "Ana Ruiz", RolUsuario.CITIZEN);
        otherCitizen.setId(30L);
        otherCitizen.setPublicId(UUID.randomUUID());
    }

    private CitizenReport buildReport(Long id, Incidencia incident, Usuario reporter) {
        return CitizenReport.builder()
                .id(id)
                .publicId(UUID.randomUUID())
                .incident(incident)
                .reporter(reporter)
                .description("Farola apagada")
                .latitude(36.7213)
                .longitude(-4.4214)
                .build();
    }

    @Test
    @DisplayName("updateIncidentStatus: un ciudadano con dos reportes recibe una sola notificación y los demás también son avisados")
    void updateIncidentStatus_notifiesEachReporterOnce() {
        Incidencia incident = new Incidencia("Farola rota", "Farola apagada en calle Larios", "Alumbrado",
                36.7213, -4.4214, testCitizen);
        incident.setId(1L);
        incident.setStatus(EstadoIncidencia.REPORTED);
        incident.setPriority(PrioridadIncidencia.MEDIUM);
        incident.setCreatedAt(OffsetDateTime.now());
        incident.setUpdatedAt(OffsetDateTime.now());

        when(incidenciaRepository.findById(1L)).thenReturn(Optional.of(incident));
        when(userRepository.findByEmail("operador@urbanpulse.es")).thenReturn(Optional.of(testOperator));
        when(incidenciaRepository.save(any(Incidencia.class))).thenReturn(incident);
        when(citizenReportRepository.findByIncidentId(1L)).thenReturn(List.of(
                buildReport(100L, incident, testCitizen),
                buildReport(101L, incident, testCitizen),
                buildReport(102L, incident, otherCitizen)
        ));

        incidentService.updateIncidentStatus(1L,
                new UpdateIncidentStatusRequest(EstadoIncidencia.VALIDATED, "Validacion correcta"),
                "operador@urbanpulse.es");

        verify(notificationService, times(1)).createNotification(eq(testCitizen), eq(incident),
                eq("STATUS_CHANGE"), contains("actualizada"), anyString());
        verify(notificationService, times(1)).createNotification(eq(otherCitizen), eq(incident),
                eq("STATUS_CHANGE"), contains("actualizada"), anyString());
        verify(notificationService, times(2)).createNotification(any(), any(), anyString(), anyString(), anyString());
    }
}
