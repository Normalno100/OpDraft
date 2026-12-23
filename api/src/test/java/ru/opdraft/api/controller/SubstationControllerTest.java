package ru.opdraft.api.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import ru.opdraft.api.config.SecurityConfig;
import ru.opdraft.api.dto.SubstationDto;
import ru.opdraft.api.dto.SubstationRequest;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.service.SubstationService;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SubstationController.class)
@Import(SecurityConfig.class)
class SubstationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SubstationService service;

    @Test
    @WithMockUser(roles = "OPERATOR")
    void listReturnsPage() throws Exception {
        SubstationDto dto = new SubstationDto(1L, "ПС-110 Северная",
                new BigDecimal("110.0"), "Пилотная ПС");
        when(service.findAll(0, 20, null))
                .thenReturn(new PageImpl<>(List.of(dto), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/substations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].name").value("ПС-110 Северная"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @WithMockUser(roles = "OPERATOR")
    void listReturnsEmptyPage() throws Exception {
        when(service.findAll(0, 20, null)).thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/substations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @WithMockUser(roles = "OPERATOR")
    void writeIsForbiddenForOperator() throws Exception {
        mockMvc.perform(post("/substations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ПС-35 Южная\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    @WithMockUser(roles = "ENGINEER")
    void writeIsAllowedForEngineer() throws Exception {
        SubstationDto created = new SubstationDto(2L, "ПС-35 Южная", null, null);
        when(service.create(any(SubstationRequest.class))).thenReturn(created);

        mockMvc.perform(post("/substations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ПС-35 Южная\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.name").value("ПС-35 Южная"));
    }

    @Test
    @WithMockUser(roles = "ENGINEER")
    void notFoundIsRfc7807Problem() throws Exception {
        when(service.update(eq(99L), any(SubstationRequest.class)))
                .thenThrow(new ResourceNotFoundException("Substation", 99L));

        mockMvc.perform(put("/substations/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Нет такой\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void unauthenticatedRequestIsRfc7807Problem() throws Exception {
        mockMvc.perform(get("/substations"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
