package com.lela.refreshtokensession;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lela.auth.JwtService;
import com.lela.common.exception.GlobalException;
import com.lela.refreshtokensession.dto.RefreshTokenSessionCreateRequest;
import com.lela.refreshtokensession.dto.RefreshTokenSessionPatchRequest;
import com.lela.refreshtokensession.dto.RefreshTokenSessionResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RefreshTokenSessionController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({RefreshTokenSessionControllerSecurityTest.MethodSecurityTestConfig.class, GlobalException.class})
class RefreshTokenSessionControllerSecurityTest {

    @TestConfiguration
    @EnableMethodSecurity
    static class MethodSecurityTestConfig {
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RefreshTokenSessionService sessionService;

    @MockitoBean
    private JwtService jwtService;

    private RefreshTokenSessionCreateRequest validCreateRequest() {
        RefreshTokenSessionCreateRequest createRequest = new RefreshTokenSessionCreateRequest();
        createRequest.setUserId(1L);
        createRequest.setTokenHash("hash");
        createRequest.setTokenFamilyId("family");
        createRequest.setDeviceName("Chrome");
        createRequest.setIpAddress("127.0.0.1");
        createRequest.setUserAgent("Mozilla/5.0");
        createRequest.setExpiresAt(LocalDateTime.now().plusDays(1));
        createRequest.setLastUsedAt(LocalDateTime.now());
        return createRequest;
    }

    @Test
    @WithMockUser(username = "learner1", roles = {"LEARNER"})
    void learnerIsForbiddenFromAllRefreshTokenSessionEndpoints() throws Exception {
        RefreshTokenSessionCreateRequest createRequest = validCreateRequest();

        RefreshTokenSessionPatchRequest patchRequest = new RefreshTokenSessionPatchRequest();
        patchRequest.setDeviceName("other");

        mockMvc.perform(get("/refresh-token-sessions"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/refresh-token-sessions/1"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/refresh-token-sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest)))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/refresh-token-sessions/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(patchRequest)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/refresh-token-sessions/1"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(sessionService);
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void adminCanAccessRefreshTokenSessionEndpoints() throws Exception {
        RefreshTokenSessionResponse response = new RefreshTokenSessionResponse();
        response.setId(1L);
        when(sessionService.findAll()).thenReturn(List.of(response));
        when(sessionService.findById(1L)).thenReturn(Optional.of(response));
        when(sessionService.create(any(RefreshTokenSessionCreateRequest.class))).thenReturn(response);
        when(sessionService.patch(eq(1L), any(RefreshTokenSessionPatchRequest.class))).thenReturn(response);

        RefreshTokenSessionCreateRequest createRequest = validCreateRequest();

        RefreshTokenSessionPatchRequest patchRequest = new RefreshTokenSessionPatchRequest();
        patchRequest.setDeviceName("admin-device");

        mockMvc.perform(get("/refresh-token-sessions"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/refresh-token-sessions/1"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/refresh-token-sessions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest)))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/refresh-token-sessions/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(patchRequest)))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/refresh-token-sessions/1"))
                .andExpect(status().isNoContent());
    }
}
