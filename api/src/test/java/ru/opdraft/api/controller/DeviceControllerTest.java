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
import ru.opdraft.api.dto.DeviceDto;
import ru.opdraft.api.service.DeviceService;

import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DeviceController.class)
@Import(SecurityConfig.class)
class DeviceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DeviceService service;

    @Test
    @WithMockUser(roles = "OPERATOR")
    void listReturnsPageFilteredBySubstation() throws Exception {
        DeviceDto dto = new DeviceDto(20L, 10L, 7L, "Л-110-1", "BREAKER",
                "OPEN", List.of("LOCAL"));
        when(service.findAll(0, 20, 7L, null, null))
                .thenReturn(new PageImpl<>(List.of(dto), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/devices").param("substationId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(20))
                .andExpect(jsonPath("$.content[0].substationId").value(7))
                .andExpect(jsonPath("$.content[0].name").value("Л-110-1"))
                .andExpect(jsonPath("$.content[0].controlPlaces[0]").value("LOCAL"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @WithMockUser(roles = "ENGINEER")
    void listReturnsEmptyPage() throws Exception {
        when(service.findAll(eq(0), eq(20), isNull(), isNull(), isNull()))
                .thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/devices"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @WithMockUser(roles = "OPERATOR")
    void updateIsForbiddenForOperator() throws Exception {
        mockMvc.perform(put("/devices/20")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bayId\":10,\"name\":\"Л-110-1\",\"type\":\"BREAKER\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
}
