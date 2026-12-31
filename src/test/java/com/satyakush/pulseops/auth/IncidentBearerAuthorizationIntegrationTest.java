package com.satyakush.pulseops.auth;

import com.satyakush.pulseops.incident.IncidentController;
import com.satyakush.pulseops.incident.IncidentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(IncidentController.class)
@Import({SecurityConfig.class, TokenExtractor.class})
class IncidentBearerAuthorizationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SessionService sessions;

    @MockBean
    private IncidentService incidents;

    @Test
    void viewerCanReadIncidentsWithValidBearerToken() throws Exception {
        when(sessions.authenticate("viewer-token")).thenReturn(
                new AuthenticatedUser(UUID.randomUUID(), "viewer", AuthRole.VIEWER));

        mockMvc.perform(get("/api/v1/incidents")
                        .header("Authorization", "Bearer viewer-token"))
                .andExpect(status().isOk());
    }

    @Test
    void viewerCannotCreateIncidentWithValidBearerToken() throws Exception {
        when(sessions.authenticate("viewer-token")).thenReturn(
                new AuthenticatedUser(UUID.randomUUID(), "viewer", AuthRole.VIEWER));

        mockMvc.perform(post("/api/v1/incidents")
                        .header("Authorization", "Bearer viewer-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceId\":\"00000000-0000-0000-0000-000000000001\","
                                + "\"title\":\"API latency\",\"severity\":\"HIGH\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void operatorCanCreateIncidentWithValidBearerToken() throws Exception {
        when(sessions.authenticate("operator-token")).thenReturn(
                new AuthenticatedUser(UUID.randomUUID(), "operator", AuthRole.OPERATOR));

        mockMvc.perform(post("/api/v1/incidents")
                        .header("Authorization", "Bearer operator-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"serviceId\":\"00000000-0000-0000-0000-000000000001\","
                                + "\"title\":\"API latency\",\"severity\":\"HIGH\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void operatorCanUpdateIncidentStatusWithValidBearerToken() throws Exception {
        when(sessions.authenticate("operator-token")).thenReturn(
                new AuthenticatedUser(UUID.randomUUID(), "operator", AuthRole.OPERATOR));

        mockMvc.perform(patch("/api/v1/incidents/{id}/status",
                        "00000000-0000-0000-0000-000000000001")
                        .header("Authorization", "Bearer operator-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INVESTIGATING\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void anonymousRequestCannotReadIncidents() throws Exception {
        mockMvc.perform(get("/api/v1/incidents"))
                .andExpect(status().isUnauthorized());
    }
}
