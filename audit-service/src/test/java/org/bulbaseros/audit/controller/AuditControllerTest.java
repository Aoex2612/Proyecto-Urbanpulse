package org.bulbaseros.audit.controller;

import org.bulbaseros.audit.config.SecurityConfig;
import org.bulbaseros.audit.dto.AuditEventDto;
import org.bulbaseros.audit.dto.AuditSummaryDto;
import org.bulbaseros.audit.security.JwtAuthenticationFilter;
import org.bulbaseros.audit.service.AuditQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas MockMvc de seguridad RBAC y endpoints REST de solo lectura en {@link AuditController}.
 */
@WebMvcTest(AuditController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
@TestPropertySource(properties = {
        "app.jwt.secret=test-secret-key-with-at-least-32-characters-long"
})
class AuditControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuditQueryService auditQueryService;

    @Test
    void getEvents_sinToken_devuelve401() throws Exception {
        mockMvc.perform(get("/api/v2/audit/events"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "CITIZEN")
    void getEvents_rolCitizen_devuelve403() throws Exception {
        mockMvc.perform(get("/api/v2/audit/events"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "AUDITOR")
    void getEvents_rolAuditor_devuelve200() throws Exception {
        AuditEventDto dto = AuditEventDto.builder()
                .eventId(UUID.randomUUID().toString())
                .incidentPublicId(UUID.randomUUID().toString())
                .eventType("INCIDENT_CREATED")
                .actorEmail("admin@urbanpulse.es")
                .occurredAt(Instant.now())
                .build();

        when(auditQueryService.findEvents(any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(dto)));

        mockMvc.perform(get("/api/v2/audit/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].eventType").value("INCIDENT_CREATED"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getSummary_rolAdmin_devuelve200() throws Exception {
        when(auditQueryService.getSummary())
                .thenReturn(AuditSummaryDto.builder()
                        .total(5L)
                        .byEventType(Map.of("INCIDENT_CREATED", 5L))
                        .build());

        mockMvc.perform(get("/api/v2/audit/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(5));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void escritura_postYDelete_denegados() throws Exception {
        mockMvc.perform(post("/api/v2/audit/events"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v2/audit/events/123"))
                .andExpect(status().isForbidden());
    }
}
