package com.runloyal.identity;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MeControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void unauthenticatedRequestReturns401() throws Exception {
        mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void resolvesTenantServerSideAndIgnoresSpoofedTenantHeader() throws Exception {
        mockMvc.perform(get("/api/me")
                        .header("X-Tenant-Id", "22222222-2222-2222-2222-222222222222")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value("11111111-1111-1111-1111-111111111111"))
                .andExpect(jsonPath("$.tenantName").value("Happy Paws"))
                .andExpect(jsonPath("$.timezone").value("America/New_York"))
                .andExpect(jsonPath("$.role").value("TENANT_ADMIN"));
    }

    @Test
    void unprovisionedOktaSubjectReturns403() throws Exception {
        mockMvc.perform(get("/api/me")
                        .with(jwt().jwt(j -> j.subject("okta|unknown-user"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalSubjectLookupRequiresMatchingToken() throws Exception {
        mockMvc.perform(get("/internal/users/by-subject/{s}", "okta|happypaws-admin"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/users/by-subject/{s}", "okta|pawsplay-admin")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/internal/users/by-subject/{s}", "okta|happypaws-admin")
                        .with(jwt().jwt(j -> j.subject("okta|happypaws-admin"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tenantId").value("11111111-1111-1111-1111-111111111111"));
    }
}
