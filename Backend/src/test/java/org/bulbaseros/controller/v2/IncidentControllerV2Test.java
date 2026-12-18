package org.bulbaseros.controller.v2;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.bulbaseros.dto.CreateIncidentRequest;
import org.bulbaseros.dto.MyIncidentDTO;
import org.bulbaseros.dto.PageResponse;
import org.bulbaseros.dto.external.EmtBlock;
import org.bulbaseros.dto.external.IncidentExternalContextResponse;
import org.bulbaseros.dto.external.WeatherSnapshot;
import org.bulbaseros.dto.v2.IncidentMapClustersResponseV2;
import org.bulbaseros.dto.v2.IncidentMapResponseV2;
import org.bulbaseros.dto.v2.IncidentResponseV2;
import org.bulbaseros.dto.v2.MapClusterResponseV2;
import org.bulbaseros.entity.EstadoIncidencia;
import org.bulbaseros.entity.PrioridadIncidencia;
import org.bulbaseros.exception.IncidentNotFoundException;
import org.bulbaseros.security.JwtService;
import org.bulbaseros.service.AssignmentService;
import org.bulbaseros.service.AttachmentService;
import org.bulbaseros.service.CommentService;
import org.bulbaseros.service.ExternalContextQueryService;
import org.bulbaseros.service.ExternalContextService;
import org.bulbaseros.service.IncidentService;
import org.bulbaseros.service.IntelligentRecommendationService;
import org.bulbaseros.service.UrbanAssetService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class IncidentControllerV2Test {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private IncidentService incidentService;

    @MockitoBean
    private UrbanAssetService urbanAssetService;

    @MockitoBean
    private ExternalContextService externalContextService;

    @MockitoBean
    private ExternalContextQueryService externalContextQueryService;

    @MockitoBean
    private AssignmentService assignmentService;

    @MockitoBean
    private CommentService commentService;

    @MockitoBean
    private AttachmentService attachmentService;

    @MockitoBean
    private IntelligentRecommendationService recommendationService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private org.bulbaseros.service.CitizenReportService citizenReportService;

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents debe retornar lista de incidentes con id UUID")
    void getActiveIncidents_shouldReturnListWithUuid() throws Exception {
        UUID publicId = UUID.randomUUID();
        IncidentResponseV2 incident = IncidentResponseV2.builder()
                .id(publicId.toString())
                .title("Farola rota")
                .description("Farola apagada en calle Larios")
                .category("ALUMBRADO")
                .latitude(36.7213)
                .longitude(-4.4214)
                .address("Calle Marques de Larios, 5")
                .status(EstadoIncidencia.REPORTED)
                .priority(PrioridadIncidencia.MEDIUM)
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();

        when(incidentService.getActiveIncidentsV2(null, null))
                .thenReturn(new PageResponse<>(List.of(incident), 1L, 1, 0, 20));

        mockMvc.perform(get("/api/v2/incidents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(publicId.toString()))
                .andExpect(jsonPath("$.content[0].title").value("Farola rota"))
                .andExpect(jsonPath("$.content[0].status").value("REPORTED"));
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents con page y size debe retornar una respuesta paginada")
    void getActiveIncidents_withPagination_shouldReturnPageResponse() throws Exception {
        UUID publicId = UUID.randomUUID();
        IncidentResponseV2 incident = IncidentResponseV2.builder()
                .id(publicId.toString())
                .title("Farola rota")
                .category("ALUMBRADO")
                .latitude(36.7213)
                .longitude(-4.4214)
                .status(EstadoIncidencia.REPORTED)
                .priority(PrioridadIncidencia.MEDIUM)
                .createdAt(OffsetDateTime.now())
                .build();
        PageResponse<IncidentResponseV2> pageResponse = new PageResponse<>(List.of(incident), 1L, 1, 0, 10);

        when(incidentService.getActiveIncidentsV2(0, 10)).thenReturn(pageResponse);

        mockMvc.perform(get("/api/v2/incidents")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(publicId.toString()))
                .andExpect(jsonPath("$.content[0].title").value("Farola rota"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10));
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents con size invalido debe responder 400 con ErrorResponse")
    void getActiveIncidents_withInvalidSize_shouldReturnBadRequest() throws Exception {
        when(incidentService.getActiveIncidentsV2(0, 0)).thenThrow(
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "El parametro size debe estar entre 1 y 100"));

        mockMvc.perform(get("/api/v2/incidents")
                        .param("page", "0")
                        .param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("400 BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("El parametro size debe estar entre 1 y 100"));
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents con page negativa debe responder 400")
    void getActiveIncidents_withNegativePage_shouldReturnBadRequest() throws Exception {
        when(incidentService.getActiveIncidentsV2(-1, 10)).thenThrow(
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "El parametro page debe ser mayor o igual que 0"));

        mockMvc.perform(get("/api/v2/incidents")
                        .param("page", "-1")
                        .param("size", "10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/map debe retornar el DTO ligero sin datos personales")
    void getActiveIncidentsMap_shouldReturnLightDtoWithoutPii() throws Exception {
        IncidentMapResponseV2 lightIncident = IncidentMapResponseV2.builder()
                .id("L1sO4F7a9b2e4c3d8e5f6a7b")
                .title("Farola rota")
                .category("AL")
                .latitude(36.7213)
                .longitude(-4.4214)
                .status("R")
                .priority("M")
                .createdAt("2026-11-26")
                .build();

        when(incidentService.getActiveIncidentsMapV2(
                eq(36.7), eq(36.8), eq(-4.5), eq(-4.4), any(), any(),
                any(), any(), any(), any(), any(), any(), any(), any(), eq(false), any()))
                .thenReturn(new PageResponse<>(List.of(lightIncident), 1L, 1, 0, 100));

        mockMvc.perform(get("/api/v2/incidents/map")
                        .param("minLat", "36.7")
                        .param("maxLat", "36.8")
                        .param("minLng", "-4.5")
                        .param("maxLng", "-4.4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value("L1sO4F7a9b2e4c3d8e5f6a7b"))
                .andExpect(jsonPath("$.content[0].title").value("Farola rota"))
                .andExpect(jsonPath("$.content[0].latitude").value(36.7213))
                .andExpect(jsonPath("$.content[0].longitude").value(-4.4214))
                .andExpect(jsonPath("$.content[0].status").value("R"))
                .andExpect(jsonPath("$.content[0].priority").value("M"))
                .andExpect(jsonPath("$.content[0].category").value("AL"))
                .andExpect(jsonPath("$.content[0].createdAt").value("2026-11-26"))
                .andExpect(jsonPath("$.content[0].citizenEmail").doesNotExist())
                .andExpect(jsonPath("$.content[0].citizenName").doesNotExist())
                .andExpect(jsonPath("$.content[0].citizenId").doesNotExist())
                .andExpect(jsonPath("$.content[0].description").doesNotExist())
                .andExpect(jsonPath("$.content[0].urbanAssets").doesNotExist())
                .andExpect(jsonPath("$.content[0].urbanContext").doesNotExist())
                .andExpect(jsonPath("$.content[0].activeAssignments").doesNotExist())
                .andExpect(jsonPath("$.content[0].address").doesNotExist())
                .andExpect(jsonPath("$.content[0].district").doesNotExist())
                .andExpect(jsonPath("$.content[0].neighborhood").doesNotExist());
    }

    @Test
    @WithMockUser(username = "operador@malaga.es", roles = "OPERATOR")
    @DisplayName("GET /api/v2/incidents/map con filtros debe usar el DTO ligero sin PII")
    void getActiveIncidentsMap_withFilters_shouldReturnLightDtoWithoutPii() throws Exception {
        IncidentMapResponseV2 lightIncident = IncidentMapResponseV2.builder()
                .id("L1sO4F7a9b2e4c3d8e5f6a7b")
                .title("Farola filtrada")
                .category("AL")
                .latitude(36.7213)
                .longitude(-4.4214)
                .status("R")
                .priority("M")
                .createdAt("2026-11-26")
                .build();

        when(incidentService.getActiveIncidentsMapV2(
                eq(36.7), eq(36.8), eq(-4.5), eq(-4.4), any(), any(),
                any(), eq("Alumbrado"), any(), any(), any(), eq("Centro"),
                any(), any(), eq(false), eq("operador@malaga.es")))
                .thenReturn(new PageResponse<>(List.of(lightIncident), 1L, 1, 0, 100));

        mockMvc.perform(get("/api/v2/incidents/map")
                        .param("minLat", "36.7")
                        .param("maxLat", "36.8")
                        .param("minLng", "-4.5")
                        .param("maxLng", "-4.4")
                        .param("category", "Alumbrado")
                        .param("district", "Centro"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Farola filtrada"))
                .andExpect(jsonPath("$.content[0].category").value("AL"))
                .andExpect(jsonPath("$.content[0].citizenEmail").doesNotExist())
                .andExpect(jsonPath("$.content[0].citizenName").doesNotExist())
                .andExpect(jsonPath("$.content[0].citizenId").doesNotExist())
                .andExpect(jsonPath("$.content[0].description").doesNotExist())
                .andExpect(jsonPath("$.content[0].urbanAssets").doesNotExist())
                .andExpect(jsonPath("$.content[0].urbanContext").doesNotExist())
                .andExpect(jsonPath("$.content[0].activeAssignments").doesNotExist());

        verify(incidentService).getActiveIncidentsMapV2(
                eq(36.7), eq(36.8), eq(-4.5), eq(-4.4), any(), any(),
                any(), eq("Alumbrado"), any(), any(), any(), eq("Centro"),
                any(), any(), eq(false), eq("operador@malaga.es"));
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/{id} con UUID valido debe retornar detalle")
    void getIncidentByPublicId_whenExists_shouldReturnIncident() throws Exception {
        UUID publicId = UUID.randomUUID();
        IncidentResponseV2 incident = IncidentResponseV2.builder()
                .id(publicId.toString())
                .title("Bache en asfalto")
                .description("Bache profundo en calzada")
                .category("VIAS_PUBLICAS")
                .latitude(36.7200)
                .longitude(-4.4200)
                .address("Calle Granada, 10")
                .status(EstadoIncidencia.VALIDATED)
                .priority(PrioridadIncidencia.HIGH)
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();

        when(incidentService.getIncidentByPublicId(publicId)).thenReturn(incident);

        mockMvc.perform(get("/api/v2/incidents/" + publicId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(publicId.toString()))
                .andExpect(jsonPath("$.title").value("Bache en asfalto"))
                .andExpect(jsonPath("$.priority").value("HIGH"));
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/{id} con UUID inexistente debe responder 404")
    void getIncidentByPublicId_whenNotFound_shouldReturn404() throws Exception {
        UUID nonExistentId = UUID.randomUUID();
        when(incidentService.getIncidentByPublicId(nonExistentId))
                .thenThrow(new IncidentNotFoundException("Incidencia no encontrada con identificador publico: " + nonExistentId));

        mockMvc.perform(get("/api/v2/incidents/" + nonExistentId))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/{id} con formato UUID invalido debe responder 400 Bad Request")
    void getIncidentByPublicId_whenMalformedUuid_shouldReturn400() throws Exception {
        mockMvc.perform(get("/api/v2/incidents/identificador-no-uuid-invalido"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/{id}/external-context con datos debe retornar contexto compuesto")
    void getIncidentExternalContext_whenDataAvailable_shouldReturnComposedContext() throws Exception {
        UUID publicId = UUID.randomUUID();
        IncidentExternalContextResponse context = IncidentExternalContextResponse.builder()
                .weather(WeatherSnapshot.builder()
                        .temperature(21.5)
                        .precipitation(0.0)
                        .windSpeed(12.0)
                        .skyState("Despejado")
                        .build())
                .emt(EmtBlock.builder().stops(List.of()).build())
                .district("Centro")
                .neighborhood("Soho")
                .build();

        when(externalContextQueryService.getExternalContext(publicId)).thenReturn(context);

        mockMvc.perform(get("/api/v2/incidents/" + publicId + "/external-context"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weather.temperature").value(21.5))
                .andExpect(jsonPath("$.weather.skyState").value("Despejado"))
                .andExpect(jsonPath("$.district").value("Centro"))
                .andExpect(jsonPath("$.neighborhood").value("Soho"));
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/{id}/external-context sin datos externos debe degradar a bloques vacios")
    void getIncidentExternalContext_whenNoData_shouldReturnEmptyBlocks() throws Exception {
        UUID publicId = UUID.randomUUID();
        IncidentExternalContextResponse context = IncidentExternalContextResponse.builder()
                .emt(EmtBlock.builder().stops(List.of()).build())
                .build();

        when(externalContextQueryService.getExternalContext(publicId)).thenReturn(context);

        mockMvc.perform(get("/api/v2/incidents/" + publicId + "/external-context"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weather").doesNotExist())
                .andExpect(jsonPath("$.emt.stops").isEmpty())
                .andExpect(jsonPath("$.district").doesNotExist());
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/{id}/external-context con UUID inexistente debe responder 404")
    void getIncidentExternalContext_whenNotFound_shouldReturn404() throws Exception {
        UUID nonExistentId = UUID.randomUUID();
        when(externalContextQueryService.getExternalContext(nonExistentId))
                .thenThrow(new IncidentNotFoundException("Incidencia no encontrada con identificador publico: " + nonExistentId));

        mockMvc.perform(get("/api/v2/incidents/" + nonExistentId + "/external-context"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("GET /api/v2/incidents/{id}/external-context sin autenticacion debe responder 401")
    void getIncidentExternalContext_whenUnauthenticated_shouldReturn401() throws Exception {
        mockMvc.perform(get("/api/v2/incidents/" + UUID.randomUUID() + "/external-context"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("POST /api/v2/incidents debe crear incidencia y retornar DTO con UUID")
    void createIncident_shouldReturnCreatedIncidentWithUuid() throws Exception {
        UUID publicId = UUID.randomUUID();
        CreateIncidentRequest request = new CreateIncidentRequest(
                "Semaforo apagado",
                "Semaforo en cruce principal no funciona",
                "TRAFICO",
                36.7150,
                -4.4250
        );

        IncidentResponseV2 created = IncidentResponseV2.builder()
                .id(publicId.toString())
                .title(request.getTitle())
                .description(request.getDescription())
                .category(request.getCategory())
                .latitude(request.getLatitude())
                .longitude(request.getLongitude())
                .status(EstadoIncidencia.REPORTED)
                .priority(PrioridadIncidencia.MEDIUM)
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();

        when(incidentService.createIncidentV2(any(CreateIncidentRequest.class), any())).thenReturn(created);

        mockMvc.perform(post("/api/v2/incidents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(publicId.toString()))
                .andExpect(jsonPath("$.title").value("Semaforo apagado"));
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es")
    @DisplayName("GET /api/v2/incidents/my-incidents debe responder 200 con paginacion")
    void getMyIncidents_shouldReturnPageOfIncidents() throws Exception {
        UUID publicId = UUID.randomUUID();
        MyIncidentDTO incident = MyIncidentDTO.builder()
                .id(publicId.toString())
                .title("Contenedor desbordado")
                .category("LIMPIEZA")
                .latitude(36.7100)
                .longitude(-4.4300)
                .address("Calle Marmoles, 1")
                .status(EstadoIncidencia.REPORTED)
                .priority(PrioridadIncidencia.LOW)
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();

        PageResponse<MyIncidentDTO> pageResponse = new PageResponse<>(
                List.of(incident), 1L, 1, 0, 10
        );

        when(incidentService.getMyIncidentsV2(anyInt(), anyInt(), any(), eq("ciudadano@malaga.es")))
                .thenReturn(pageResponse);

        mockMvc.perform(get("/api/v2/incidents/my-incidents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(publicId.toString()))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @WithMockUser(username = "operador@urbanpulse.es", roles = "OPERATOR")
    @DisplayName("GET /api/v2/incidents/search con OPERATOR debe delegar filtros avanzados y UUID de departamento")
    void searchIncidents_withOperator_shouldDelegateAdvancedFilters() throws Exception {
        UUID departmentId = UUID.randomUUID();
        UUID publicId = UUID.randomUUID();
        IncidentResponseV2 incident = IncidentResponseV2.builder()
                .id(publicId.toString())
                .title("Farola critica")
                .status(EstadoIncidencia.REPORTED)
                .priority(PrioridadIncidencia.CRITICAL)
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();

        when(incidentService.searchIncidentsV2(any(), any(), any(), any(), any(), any(), any(), any(),
                eq(false), eq("operador@urbanpulse.es")))
                .thenReturn(List.of(incident));

        when(incidentService.searchIncidentsV2(any(), any(), any(), any(), any(), any(), any(), any(),
                eq(false), eq("operador@urbanpulse.es"), isNull(), isNull()))
                .thenReturn(new PageResponse<>(List.of(incident), 1L, 1, 0, 20));

        mockMvc.perform(get("/api/v2/incidents/search")
                        .param("priority", "CRITICAL")
                        .param("district", "Centro")
                        .param("departmentId", departmentId.toString())
                        .param("unassignedDepartment", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(publicId.toString()));

        verify(incidentService).searchIncidentsV2(isNull(), isNull(), isNull(), isNull(), isNull(),
                eq("Centro"), eq(PrioridadIncidencia.CRITICAL), eq(departmentId), eq(false),
                eq("operador@urbanpulse.es"), isNull(), isNull());
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/search con CITIZEN debe pasar los parametros y su email al servicio")
    void searchIncidents_withCitizen_shouldPassCitizenEmail() throws Exception {
        UUID departmentId = UUID.randomUUID();
        UUID publicId = UUID.randomUUID();
        IncidentResponseV2 incident = IncidentResponseV2.builder()
                .id(publicId.toString())
                .title("Bache calzada")
                .status(EstadoIncidencia.REPORTED)
                .priority(PrioridadIncidencia.LOW)
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();

        when(incidentService.searchIncidentsV2(any(), any(), any(), any(), any(), any(), any(), any(),
                eq(false), eq("ciudadano@malaga.es"), isNull(), isNull()))
                .thenReturn(new PageResponse<>(List.of(incident), 1L, 1, 0, 20));

        mockMvc.perform(get("/api/v2/incidents/search")
                        .param("text", "bache")
                        .param("priority", "HIGH")
                        .param("district", "Centro")
                        .param("departmentId", departmentId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(publicId.toString()));

        verify(incidentService).searchIncidentsV2(eq("bache"), any(), any(), any(), any(), eq("Centro"),
                eq(PrioridadIncidencia.HIGH), eq(departmentId), eq(false), eq("ciudadano@malaga.es"), isNull(), isNull());
    }

    @Test
    @WithMockUser(username = "operador@urbanpulse.es", roles = "OPERATOR")
    @DisplayName("GET /api/v2/incidents/search con UUID de departamento inexistente debe responder 200 con lista vacia (C-4)")
    void searchIncidents_withUnknownDepartment_shouldReturnEmptyList() throws Exception {
        UUID missingDepartmentId = UUID.randomUUID();
        when(incidentService.searchIncidentsV2(any(), any(), any(), any(), any(), any(), any(),
                eq(missingDepartmentId), eq(false), eq("operador@urbanpulse.es"), isNull(), isNull()))
                .thenReturn(new PageResponse<>(List.of(), 0L, 0, 0, 20));

        mockMvc.perform(get("/api/v2/incidents/search")
                        .param("departmentId", missingDepartmentId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    @WithMockUser(username = "operador@urbanpulse.es", roles = "OPERATOR")
    @DisplayName("GET /api/v2/incidents/search con status invalido debe responder 400 Bad Request")
    void searchIncidents_withInvalidStatus_shouldReturn400() throws Exception {
        mockMvc.perform(get("/api/v2/incidents/search")
                        .param("status", "ESTADO_INEXISTENTE"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "operador@urbanpulse.es", roles = "OPERATOR")
    @DisplayName("GET /api/v2/incidents/search con page y size debe retornar una respuesta paginada")
    void searchIncidents_withPagination_shouldReturnPageResponse() throws Exception {
        UUID publicId = UUID.randomUUID();
        IncidentResponseV2 incident = IncidentResponseV2.builder()
                .id(publicId.toString())
                .title("Farola rota")
                .category("ALUMBRADO")
                .latitude(36.7213)
                .longitude(-4.4214)
                .status(EstadoIncidencia.REPORTED)
                .priority(PrioridadIncidencia.MEDIUM)
                .createdAt(OffsetDateTime.now())
                .build();
        PageResponse<IncidentResponseV2> pageResponse = new PageResponse<>(List.of(incident), 1L, 1, 0, 10);

        when(incidentService.searchIncidentsV2(any(), any(), any(), any(), any(), any(), any(), any(),
                eq(false), eq("operador@urbanpulse.es"), eq(0), eq(10)))
                .thenReturn(pageResponse);

        mockMvc.perform(get("/api/v2/incidents/search")
                        .param("category", "ALUMBRADO")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(publicId.toString()))
                .andExpect(jsonPath("$.content[0].title").value("Farola rota"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10));
    }

    @Test
    @WithMockUser(username = "operador@urbanpulse.es", roles = "OPERATOR")
    @DisplayName("GET /api/v2/incidents/search con size invalido debe responder 400 con ErrorResponse")
    void searchIncidents_withInvalidSize_shouldReturnBadRequest() throws Exception {
        when(incidentService.searchIncidentsV2(any(), any(), any(), any(), any(), any(), any(), any(),
                eq(false), eq("operador@urbanpulse.es"), eq(0), eq(0)))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El parametro size debe estar entre 1 y 100"));

        mockMvc.perform(get("/api/v2/incidents/search")
                        .param("page", "0")
                        .param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("El parametro size debe estar entre 1 y 100"));
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/map/clusters debe retornar 200 con clusters y marcadores ligeros sin PII")
    void getMapClusters_authenticated_shouldReturn200WithClustersAndMarkers() throws Exception {
        MapClusterResponseV2 cluster = MapClusterResponseV2.builder()
                .latitude(36.7213)
                .longitude(-4.4214)
                .count(18L)
                .maxPriority("CRITICAL")
                .minLat(36.715)
                .maxLat(36.725)
                .minLng(-4.425)
                .maxLng(-4.415)
                .build();
        IncidentMapResponseV2 singleIncident = IncidentMapResponseV2.builder()
                .id("L1sO4F7a9b2e4c3d8e5f6a7b")
                .title("Farola aislada")
                .category("AL")
                .latitude(36.731)
                .longitude(-4.431)
                .status("R")
                .priority("M")
                .createdAt("2026-12-16")
                .build();
        IncidentMapClustersResponseV2 response = IncidentMapClustersResponseV2.builder()
                .mode("CLUSTERS")
                .totalElements(19L)
                .clusters(List.of(cluster))
                .incidents(List.of(singleIncident))
                .truncated(false)
                .build();

        when(incidentService.getMapClustersV2(
                eq(36.6), eq(36.8), eq(-4.5), eq(-4.3), eq(13),
                any(), any(), any(), any(), any(), any(), any(), any(), eq(false), eq("ciudadano@malaga.es")))
                .thenReturn(response);

        mockMvc.perform(get("/api/v2/incidents/map/clusters")
                        .param("minLat", "36.6")
                        .param("maxLat", "36.8")
                        .param("minLng", "-4.5")
                        .param("maxLng", "-4.3")
                        .param("zoom", "13"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("CLUSTERS"))
                .andExpect(jsonPath("$.totalElements").value(19))
                .andExpect(jsonPath("$.truncated").value(false))
                .andExpect(jsonPath("$.clusters[0].count").value(18))
                .andExpect(jsonPath("$.clusters[0].maxPriority").value("CRITICAL"))
                .andExpect(jsonPath("$.incidents[0].id").value("L1sO4F7a9b2e4c3d8e5f6a7b"))
                .andExpect(jsonPath("$.incidents[0].citizenEmail").doesNotExist())
                .andExpect(jsonPath("$.incidents[0].description").doesNotExist());
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/map/clusters con parametros invalidos debe retornar 400")
    void getMapClusters_invalidParams_shouldReturn400() throws Exception {
        when(incidentService.getMapClustersV2(
                eq(36.6), eq(36.8), eq(-4.5), eq(-4.3), eq(25),
                any(), any(), any(), any(), any(), any(), any(), any(), eq(false), eq("ciudadano@malaga.es")))
                .thenThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "El parametro zoom debe estar entre 0 y 22"));

        mockMvc.perform(get("/api/v2/incidents/map/clusters")
                        .param("minLat", "36.6")
                        .param("maxLat", "36.8")
                        .param("minLng", "-4.5")
                        .param("maxLng", "-4.3")
                        .param("zoom", "25"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("El parametro zoom debe estar entre 0 y 22"));
    }

    @Test
    @DisplayName("GET /api/v2/incidents/map/clusters sin autenticacion debe retornar 401")
    void getMapClusters_unauthenticated_shouldReturn401() throws Exception {
        mockMvc.perform(get("/api/v2/incidents/map/clusters")
                        .param("minLat", "36.6")
                        .param("maxLat", "36.8")
                        .param("minLng", "-4.5")
                        .param("maxLng", "-4.3")
                        .param("zoom", "13"))
                .andExpect(status().isUnauthorized());
    }

    private org.bulbaseros.dto.CitizenReportDTO sampleReport(UUID incidentId, String reportId) {
        return org.bulbaseros.dto.CitizenReportDTO.builder()
                .id(reportId)
                .incidentId(incidentId.toString())
                .reporterName("Juan Perez")
                .description("Farola apagada")
                .latitude(36.7213)
                .longitude(-4.4214)
                .reviewStatus(org.bulbaseros.entity.CitizenReportReviewStatus.PENDING)
                .build();
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("GET /api/v2/incidents/{id}/reports con CITIZEN debe responder 403")
    void getIncidentReports_withCitizen_shouldReturn403() throws Exception {
        mockMvc.perform(get("/api/v2/incidents/" + UUID.randomUUID() + "/reports"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("POST /api/v2/incidents/{id}/reports/{reportId}/confirm con CITIZEN debe responder 403")
    void confirmReport_withCitizen_shouldReturn403() throws Exception {
        mockMvc.perform(post("/api/v2/incidents/" + UUID.randomUUID() + "/reports/" + UUID.randomUUID() + "/confirm"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "ciudadano@malaga.es", roles = "CITIZEN")
    @DisplayName("POST /api/v2/incidents/{id}/reports/{reportId}/unlink con CITIZEN debe responder 403")
    void unlinkReport_withCitizen_shouldReturn403() throws Exception {
        mockMvc.perform(post("/api/v2/incidents/" + UUID.randomUUID() + "/reports/" + UUID.randomUUID() + "/unlink"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "operador@urbanpulse.es", roles = "OPERATOR")
    @DisplayName("GET /api/v2/incidents/{id}/reports con OPERATOR debe devolver la pagina de reportes")
    void getIncidentReports_withOperator_shouldReturnPage() throws Exception {
        UUID incidentId = UUID.randomUUID();
        String reportId = UUID.randomUUID().toString();
        when(citizenReportService.getReportsByIncident(incidentId, 0, 10))
                .thenReturn(new PageResponse<>(List.of(sampleReport(incidentId, reportId)), 1L, 1, 0, 10));

        mockMvc.perform(get("/api/v2/incidents/" + incidentId + "/reports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(reportId))
                .andExpect(jsonPath("$.content[0].reporterName").value("Juan Perez"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @WithMockUser(username = "operador@urbanpulse.es", roles = "OPERATOR")
    @DisplayName("GET /api/v2/incidents/{id}/reports con incidencia inexistente debe responder 404")
    void getIncidentReports_whenNotFound_shouldReturn404() throws Exception {
        UUID incidentId = UUID.randomUUID();
        when(citizenReportService.getReportsByIncident(incidentId, 0, 10))
                .thenThrow(new IncidentNotFoundException("Incidencia no encontrada con publicId: " + incidentId));

        mockMvc.perform(get("/api/v2/incidents/" + incidentId + "/reports"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "operador@urbanpulse.es", roles = "OPERATOR")
    @DisplayName("POST /api/v2/incidents/{id}/reports/{reportId}/confirm con OPERATOR debe confirmar")
    void confirmReport_withOperator_shouldReturnConfirmedReport() throws Exception {
        UUID incidentId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        when(citizenReportService.confirmReport(incidentId, reportId, "operador@urbanpulse.es"))
                .thenReturn(sampleReport(incidentId, reportId.toString()));

        mockMvc.perform(post("/api/v2/incidents/" + incidentId + "/reports/" + reportId + "/confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reportId.toString()));
    }

    @Test
    @WithMockUser(username = "operador@urbanpulse.es", roles = "OPERATOR")
    @DisplayName("POST /api/v2/incidents/{id}/reports/{reportId}/unlink con OPERATOR debe desvincular")
    void unlinkReport_withOperator_shouldReturnUnlinkedReport() throws Exception {
        UUID incidentId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        when(citizenReportService.unlinkReport(incidentId, reportId, targetId, "operador@urbanpulse.es"))
                .thenReturn(sampleReport(targetId, reportId.toString()));

        mockMvc.perform(post("/api/v2/incidents/" + incidentId + "/reports/" + reportId + "/unlink")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                java.util.Map.of("targetIncidentId", targetId.toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incidentId").value(targetId.toString()));
    }
}
