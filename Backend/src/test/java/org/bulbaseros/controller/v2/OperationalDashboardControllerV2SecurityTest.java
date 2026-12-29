package org.bulbaseros.controller.v2;

import org.bulbaseros.dto.PageResponse;
import org.bulbaseros.dto.v2.IncidentMapClustersResponseV2;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.dto.v2.OperationalDashboardKpisResponseV2;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.security.JwtService;
import org.bulbaseros.service.AnalyticsService;
import org.bulbaseros.service.IntelligentRecommendationService;
import org.bulbaseros.service.OperationalDashboardService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración de seguridad RBAC y contratos REST para {@link OperationalDashboardControllerV2}.
 * <p>
 * Verifica:
 * <ul>
 *   <li>HTTP 200 para {@code OPERATOR}, {@code TECHNICIAN} y {@code ADMIN} en {@code /kpis},
 *       {@code /map/clusters}, {@code /incidents} e {@code /incidents/{id}}.</li>
 *   <li>HTTP 403 para {@code CITIZEN} y {@code ANALYST} en los cuatro endpoints.</li>
 *   <li>HTTP 401 para peticiones sin autenticación.</li>
 *   <li>HTTP 403 para {@code TECHNICIAN} al consultar {@code /incidents/{foreignId}}.</li>
 *   <li>No regresión explícita: HTTP 403 para {@code TECHNICIAN} sobre {@code GET /api/v2/analytics/summary}.</li>
 *   <li>HTTP 400 ante {@code status} inválido o rango de fechas invertido.</li>
 * </ul>
 * </p>
 *
 * @author UrbanPulse Team
 * @version 2.0
 */
@SpringBootTest
@AutoConfigureMockMvc
class OperationalDashboardControllerV2SecurityTest {

    private static final String BASE_URL = "/api/v2/dashboard/operational";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OperationalDashboardService operationalDashboardService;

    @MockitoBean
    private AnalyticsService analyticsService;

    @MockitoBean
    private IntelligentRecommendationService intelligentRecommendationService;

    @MockitoBean
    private JwtService jwtService;

    private UUID authorizedIncidentId;
    private UUID foreignIncidentId;

    @BeforeEach
    void setUp() {
        authorizedIncidentId = UUID.randomUUID();
        foreignIncidentId = UUID.randomUUID();

        OperationalDashboardKpisResponseV2 sampleKpis = OperationalDashboardKpisResponseV2.builder()
                .activeIncidents(5L)
                .pendingValidation(1L)
                .assignedOrInProgress(3L)
                .criticalOrSlaAtRisk(2L)
                .recentlyResolved(4L)
                .slaComplianceRate(85.0)
                .evaluableSlaCount(10L)
                .totalFilteredIncidents(9L)
                .generatedAt(OffsetDateTime.now())
                .build();

        IncidentMapClustersResponseV2 sampleClusters = IncidentMapClustersResponseV2.builder()
                .mode("MARKERS")
                .totalElements(1L)
                .clusters(List.of())
                .incidents(List.of())
                .truncated(false)
                .build();

        IncidentResponseV2 sampleIncident = IncidentResponseV2.builder()
                .id(authorizedIncidentId.toString())
                .title("Farola apagada en Alameda")
                .category("ALUMBRADO")
                .status(EstadoIncidencia.ASSIGNED)
                .priority(PrioridadIncidencia.HIGH)
                .latitude(36.7213)
                .longitude(-4.4214)
                .createdAt(OffsetDateTime.now())
                .build();

        PageResponse<IncidentResponseV2> samplePage = new PageResponse<>(List.of(sampleIncident), 1L, 1, 0, 10);

        when(operationalDashboardService.getOperationalKpis(
                any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(), any()))
                .thenReturn(sampleKpis);

        when(operationalDashboardService.getOperationalMapClusters(
                any(), any(), any(), any(), any(),
                any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(), any()))
                .thenReturn(sampleClusters);

        when(operationalDashboardService.getOperationalIncidentsPage(
                any(), any(), any(), any(), any(), any(), any(), any(), anyBoolean(), any(), any(), any()))
                .thenReturn(samplePage);

        when(operationalDashboardService.getOperationalIncidentDetail(eq(authorizedIncidentId), any()))
                .thenReturn(sampleIncident);

        when(operationalDashboardService.getOperationalIncidentDetail(eq(foreignIncidentId), eq("tecnico@malaga.es")))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Acceso denegado: la incidencia no tiene una asignación activa para este técnico"));
    }

    @Test
    @DisplayName("Peticiones sin autenticacion deben responder 401 en los cuatro endpoints operativos")
    void unauthenticatedRequests_shouldReturn401() throws Exception {
        mockMvc.perform(get(BASE_URL + "/kpis"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(BASE_URL + "/map/clusters")
                        .param("minLat", "36.70").param("maxLat", "36.75")
                        .param("minLng", "-4.45").param("maxLng", "-4.40"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(BASE_URL + "/incidents"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(BASE_URL + "/incidents/" + authorizedIncidentId))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("CITIZEN debe recibir 403 en los cuatro endpoints operativos")
    void citizenRole_shouldReturn403OnAllEndpoints() throws Exception {
        assertForbiddenOnAllOperationalEndpoints();
    }

    @Test
    @WithMockUser(username = "analista@malaga.es", roles = "ANALYST")
    @DisplayName("ANALYST debe recibir 403 en los cuatro endpoints operativos")
    void analystRole_shouldReturn403OnAllEndpoints() throws Exception {
        assertForbiddenOnAllOperationalEndpoints();
    }

    @Test
    @WithMockUser(username = "operador@malaga.es", roles = "OPERATOR")
    @DisplayName("OPERATOR debe recibir 200 en los cuatro endpoints operativos")
    void operatorRole_shouldReturn200OnAllEndpoints() throws Exception {
        assertOkOnAllOperationalEndpoints();
    }

    @Test
    @WithMockUser(username = "admin@malaga.es", roles = "ADMIN")
    @DisplayName("ADMIN debe recibir 200 en los cuatro endpoints operativos")
    void adminRole_shouldReturn200OnAllEndpoints() throws Exception {
        assertOkOnAllOperationalEndpoints();
    }

    @Test
    @WithMockUser(username = "tecnico@malaga.es", roles = "TECHNICIAN")
    @DisplayName("TECHNICIAN debe recibir 200 en los cuatro endpoints operativos para incidencia autorizada")
    void technicianRole_shouldReturn200OnAuthorizedEndpoints() throws Exception {
        assertOkOnAllOperationalEndpoints();
    }

    @Test
    @WithMockUser(username = "tecnico@malaga.es", roles = "TECHNICIAN")
    @DisplayName("TECHNICIAN debe recibir 403 al consultar detalle de incidencia ajena sin asignacion activa")
    void technicianRole_onForeignIncident_shouldReturn403() throws Exception {
        mockMvc.perform(get(BASE_URL + "/incidents/" + foreignIncidentId))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "tecnico@malaga.es", roles = "TECHNICIAN")
    @DisplayName("No regresion RF-4: TECHNICIAN debe recibir 403 en GET /api/v2/analytics/summary")
    void technicianRole_onAnalyticsSummaryV2_shouldReturn403() throws Exception {
        mockMvc.perform(get("/api/v2/analytics/summary"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "operador@malaga.es", roles = "OPERATOR")
    @DisplayName("Parametro status invalido debe responder 400 Bad Request")
    void invalidStatusParam_shouldReturn400() throws Exception {
        mockMvc.perform(get(BASE_URL + "/kpis")
                        .param("status", "ESTADO_INEXISTENTE"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(BASE_URL + "/map/clusters")
                        .param("minLat", "36.70").param("maxLat", "36.75")
                        .param("minLng", "-4.45").param("maxLng", "-4.40")
                        .param("status", "INVALID"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(BASE_URL + "/incidents")
                        .param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "operador@malaga.es", roles = "OPERATOR")
    @DisplayName("Rango de fechas invertido debe responder 400 Bad Request")
    void invertedDateRange_shouldReturn400() throws Exception {
        OffsetDateTime start = OffsetDateTime.parse("2026-06-10T00:00:00Z");
        OffsetDateTime end = OffsetDateTime.parse("2026-06-01T23:59:59Z");

        when(operationalDashboardService.getOperationalKpis(
                any(), any(), eq(start), eq(end), any(), any(), any(), any(), anyBoolean(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La fecha de inicio no puede ser posterior a la fecha de fin"));

        when(operationalDashboardService.getOperationalMapClusters(
                any(), any(), any(), any(), any(),
                any(), any(), eq(start), eq(end), any(), any(), any(), any(), anyBoolean(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La fecha de inicio no puede ser posterior a la fecha de fin"));

        when(operationalDashboardService.getOperationalIncidentsPage(
                any(), any(), eq(start), eq(end), any(), any(), any(), any(), anyBoolean(), any(), any(), any()))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La fecha de inicio no puede ser posterior a la fecha de fin"));

        mockMvc.perform(get(BASE_URL + "/kpis")
                        .param("start", "2026-06-10T00:00:00Z")
                        .param("end", "2026-06-01T23:59:59Z"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(BASE_URL + "/map/clusters")
                        .param("minLat", "36.70").param("maxLat", "36.75")
                        .param("minLng", "-4.45").param("maxLng", "-4.40")
                        .param("start", "2026-06-10T00:00:00Z")
                        .param("end", "2026-06-01T23:59:59Z"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(BASE_URL + "/incidents")
                        .param("start", "2026-06-10T00:00:00Z")
                        .param("end", "2026-06-01T23:59:59Z"))
                .andExpect(status().isBadRequest());
    }

    private void assertForbiddenOnAllOperationalEndpoints() throws Exception {
        mockMvc.perform(get(BASE_URL + "/kpis"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(BASE_URL + "/map/clusters")
                        .param("minLat", "36.70").param("maxLat", "36.75")
                        .param("minLng", "-4.45").param("maxLng", "-4.40"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(BASE_URL + "/incidents"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get(BASE_URL + "/incidents/" + authorizedIncidentId))
                .andExpect(status().isForbidden());
    }

    private void assertOkOnAllOperationalEndpoints() throws Exception {
        mockMvc.perform(get(BASE_URL + "/kpis"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeIncidents").value(5))
                .andExpect(jsonPath("$.slaComplianceRate").value(85.0));

        mockMvc.perform(get(BASE_URL + "/map/clusters")
                        .param("minLat", "36.70").param("maxLat", "36.75")
                        .param("minLng", "-4.45").param("maxLng", "-4.40")
                        .param("zoom", "14"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("MARKERS"))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get(BASE_URL + "/incidents")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(authorizedIncidentId.toString()))
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(get(BASE_URL + "/incidents/" + authorizedIncidentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(authorizedIncidentId.toString()))
                .andExpect(jsonPath("$.title").value("Farola apagada en Alameda"));
    }
}
