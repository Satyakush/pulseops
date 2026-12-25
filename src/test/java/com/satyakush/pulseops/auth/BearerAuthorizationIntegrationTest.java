package com.satyakush.pulseops.auth;

import com.satyakush.pulseops.service.ServiceController;
import com.satyakush.pulseops.service.ServiceService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ServiceController.class)
@Import({SecurityConfig.class, TokenExtractor.class})
class BearerAuthorizationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SessionService sessions;

    @MockBean
    private ServiceService services;

    @Test
    void viewerCanReadServicesWithValidBearerToken() throws Exception {
        when(sessions.authenticate("viewer-token")).thenReturn(
                new AuthenticatedUser(UUID.randomUUID(), "viewer", AuthRole.VIEWER));

        mockMvc.perform(get("/api/v1/services")
                        .header("Authorization", "Bearer viewer-token"))
                .andExpect(status().isOk());
    }

    @Test
    void viewerCannotCreateServiceWithValidBearerToken() throws Exception {
        when(sessions.authenticate("viewer-token")).thenReturn(
                new AuthenticatedUser(UUID.randomUUID(), "viewer", AuthRole.VIEWER));

        mockMvc.perform(post("/api/v1/services")
                        .header("Authorization", "Bearer viewer-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"payments-api\",\"description\":\"Payments\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void operatorCanCreateServiceWithValidBearerToken() throws Exception {
        when(sessions.authenticate("operator-token")).thenReturn(
                new AuthenticatedUser(UUID.randomUUID(), "operator", AuthRole.OPERATOR));

        mockMvc.perform(post("/api/v1/services")
                        .header("Authorization", "Bearer operator-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\\"name\\":\\"orders-api\\",\\"description\\":\\"Order processing\\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void adminCanDeleteServiceWithValidBearerToken() throws Exception {
        when(sessions.authenticate("admin-token")).thenReturn(
                new AuthenticatedUser(UUID.randomUUID(), "admin", AuthRole.ADMIN));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                        "/api/v1/services/00000000-0000-0000-0000-000000000001")
                        .header("Authorization", "Bearer admin-token"))
                .andExpect(status().isNoContent());
    }

    @Test
    void expiredOrRevokedBearerTokenIsRejectedBeforeControllerExecution() throws Exception {
        when(sessions.authenticate("expired-token")).thenThrow(new SessionNotFoundException());

        mockMvc.perform(get("/api/v1/services")
                        .header("Authorization", "Bearer expired-token"))
                .andExpect(status().isUnauthorized());
    }
}
