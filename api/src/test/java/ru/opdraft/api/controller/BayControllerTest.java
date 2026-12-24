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
import ru.opdraft.api.dto.BayDto;
import ru.opdraft.api.service.BayService;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BayController.class)
@Import(SecurityConfig.class)
class BayControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BayService service;

    @Test
    @WithMockUser(roles = "DISPATCHER")
    void listReturnsPageFilteredBySubstation() throws Exception {
        BayDto dto = new BayDto(10L, 7L, "ОРУ-110", new BigDecimal("110.0"));
        when(service.findAll(0, 20, 7L, null))
                .thenReturn(new PageImpl<>(List.of(dto), PageRequest.of(0, 20), 1));

        mockMvc.perform(get("/bays").param("substationId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(10))
                .andExpect(jsonPath("$.content[0].substationId").value(7))
                .andExpect(jsonPath("$.content[0].name").value("ОРУ-110"))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @WithMockUser(roles = "OPERATOR")
    void listReturnsEmptyPage() throws Exception {
        when(service.findAll(eq(0), eq(20), isNull(), isNull()))
                .thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/bays"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @WithMockUser(roles = "OPERATOR")
    void writeIsForbiddenForOperator() throws Exception {
        mockMvc.perform(post("/bays")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"substationId\":1,\"name\":\"ОРУ-110\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void writeIsAllowedForAdmin() throws Exception {
        when(service.create(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new BayDto(11L, 1L, "ОРУ-110", null));

        mockMvc.perform(post("/bays")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"substationId\":1,\"name\":\"ОРУ-110\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(11));
    }
}
