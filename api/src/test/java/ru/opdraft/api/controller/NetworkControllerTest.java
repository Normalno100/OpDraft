package ru.opdraft.api.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import ru.opdraft.api.config.SecurityConfig;
import ru.opdraft.api.dto.NetworkViewDto;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.service.NetworkViewService;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NetworkController.class)
@Import(SecurityConfig.class)
class NetworkControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NetworkViewService service;

    private static final NetworkViewDto VIEW = new NetworkViewDto(
            "ps:ПС-10 «Пилотная»", "ПС-10 «Пилотная»", List.of(), List.of(), List.of(), List.of(), List.of());

    @ParameterizedTest
    @ValueSource(strings = {"OPERATOR", "DISPATCHER", "ENGINEER", "ADMIN"})
    void readIsAllowedForOperatorAndAbove(String role) throws Exception {
        when(service.get("1")).thenReturn(VIEW);

        mockMvc.perform(get("/network/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.substationId").value("ps:ПС-10 «Пилотная»"))
                .andExpect(jsonPath("$.substationName").value("ПС-10 «Пилотная»"))
                .andExpect(jsonPath("$.nodes").isArray())
                .andExpect(jsonPath("$.devices").isArray())
                .andExpect(jsonPath("$.activeGroundings").isArray())
                .andExpect(jsonPath("$.topologyEdges").isArray())
                .andExpect(jsonPath("$.energizedSourceIds").isArray());
    }

    @Test
    void unknownRoleIsForbidden() throws Exception {
        mockMvc.perform(get("/network/1")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_GUEST"))))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void unauthenticatedRequestIsUnauthorized() throws Exception {
        mockMvc.perform(get("/network/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void unknownSubstationIsRfc7807Problem() throws Exception {
        when(service.get("999")).thenThrow(new ResourceNotFoundException("Substation", 999L));

        mockMvc.perform(get("/network/999")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_OPERATOR"))))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }
}
