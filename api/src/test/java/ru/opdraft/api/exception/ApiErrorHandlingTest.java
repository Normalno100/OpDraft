package ru.opdraft.api.exception;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import ru.opdraft.api.config.SecurityConfig;
import ru.opdraft.api.controller.BlankController;
import ru.opdraft.api.controller.SubstationController;
import ru.opdraft.api.dto.SubmitBlankRequest;
import ru.opdraft.api.dto.SubstationRequest;
import ru.opdraft.api.service.BlankService;
import ru.opdraft.api.service.SubstationService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Проверяет глобальную обработку ошибок RFC 7807: коды домена, структуру
 * ProblemDetail, логирование 4xx/5xx с идентификатором пользователя.
 */
@WebMvcTest({SubstationController.class, BlankController.class})
@Import(SecurityConfig.class)
class ApiErrorHandlingTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SubstationService substationService;

    @MockBean
    private BlankService blankService;

    private Logger handlerLogger;
    private Logger securityLogger;
    private ListAppender<ILoggingEvent> handlerAppender;
    private ListAppender<ILoggingEvent> securityAppender;

    @BeforeEach
    void attachLogAppenders() {
        handlerLogger = (Logger) LoggerFactory.getLogger(
                ru.opdraft.api.exception.GlobalExceptionHandler.class);
        securityLogger = (Logger) LoggerFactory.getLogger(SecurityConfig.class);
        handlerAppender = new ListAppender<>();
        securityAppender = new ListAppender<>();
        handlerAppender.start();
        securityAppender.start();
        handlerLogger.addAppender(handlerAppender);
        securityLogger.addAppender(securityAppender);
    }

    @AfterEach
    void detachLogAppenders() {
        handlerLogger.detachAppender(handlerAppender);
        securityLogger.detachAppender(securityAppender);
    }

    @Test
    @WithMockUser(username = "engineer-1", roles = "ENGINEER")
    void notFoundReturnsProblemWithDomainCodeAndLogsUser() throws Exception {
        when(substationService.update(eq(99L), any(SubstationRequest.class)))
                .thenThrow(new ResourceNotFoundException("Substation", 99L));

        mockMvc.perform(put("/substations/99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Подстанция\"}"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.instance").value("/substations/99"))
                .andExpect(jsonPath("$.detail").value("Substation с идентификатором 99 не найден"));

        assertThat(messages(handlerAppender))
                .anySatisfy(message -> {
                    assertThat(message).contains("HTTP PUT /substations/99 -> 404");
                    assertThat(message).contains("code=RESOURCE_NOT_FOUND");
                    assertThat(message).contains("user=engineer-1");
                });
    }

    @Test
    @WithMockUser(username = "operator-1", roles = "OPERATOR")
    void filterLevelForbiddenReturnsProblemAndLogsUser() throws Exception {
        mockMvc.perform(post("/substations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Подстанция\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.instance").value("/substations"));

        assertThat(messages(securityAppender))
                .anySatisfy(message -> {
                    assertThat(message).contains("HTTP POST /substations -> 403");
                    assertThat(message).contains("code=ACCESS_DENIED");
                    assertThat(message).contains("user=operator-1");
                });
    }

    @Test
    @WithMockUser(username = "operator-1", roles = "OPERATOR")
    void methodLevelForbiddenIsHandledByAdviceAndLogged() throws Exception {
        mockMvc.perform(post("/blanks/1/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signature\":\"sig\"}"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        assertThat(messages(handlerAppender))
                .anySatisfy(message -> {
                    assertThat(message).contains("HTTP POST /blanks/1/approve -> 403");
                    assertThat(message).contains("code=ACCESS_DENIED");
                    assertThat(message).contains("user=operator-1");
                });
    }

    @Test
    @WithMockUser(username = "engineer-1", roles = "ENGINEER")
    void validationViolationReturnsProblemWithFieldErrors() throws Exception {
        mockMvc.perform(post("/substations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("name"));

        assertThat(messages(handlerAppender))
                .anySatisfy(message -> {
                    assertThat(message).contains("HTTP POST /substations -> 400");
                    assertThat(message).contains("code=VALIDATION_ERROR");
                    assertThat(message).contains("user=engineer-1");
                });
    }

    @Test
    @WithMockUser(username = "operator-1", roles = "OPERATOR")
    void statusConflictReturnsProblemWithDomainCode() throws Exception {
        when(blankService.submit(eq(1L), any(SubmitBlankRequest.class)))
                .thenThrow(new DomainException(HttpStatus.CONFLICT, "INVALID_STATUS", "Conflict",
                        "Операция недоступна для бланка в статусе DRAFT"));

        mockMvc.perform(post("/blanks/1/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.title").value("Conflict"))
                .andExpect(jsonPath("$.code").value("INVALID_STATUS"))
                .andExpect(jsonPath("$.detail")
                        .value("Операция недоступна для бланка в статусе DRAFT"))
                .andExpect(jsonPath("$.instance").value("/blanks/1/submit"));

        assertThat(messages(handlerAppender))
                .anySatisfy(message -> {
                    assertThat(message).contains("HTTP POST /blanks/1/submit -> 409");
                    assertThat(message).contains("code=INVALID_STATUS");
                    assertThat(message).contains("user=operator-1");
                });
    }

    @Test
    @WithMockUser(username = "engineer-1", roles = "ENGINEER")
    void businessExceptionIsMappedToProblemDetail() throws Exception {
        when(blankService.submit(eq(7L), any(SubmitBlankRequest.class)))
                .thenThrow(new BusinessException(HttpStatus.CONFLICT, "BLANK_ALREADY_EXISTS",
                        "Conflict", "Для задачи 7 уже создан бланк"));

        mockMvc.perform(post("/blanks/7/submit")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("BLANK_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.detail").value("Для задачи 7 уже создан бланк"));
    }

    @Test
    @WithMockUser(username = "engineer-1", roles = "ENGINEER")
    void unexpectedErrorReturns500ProblemWithoutLeakingDetailsAndLogsError() throws Exception {
        when(substationService.findAll(0, 20, null))
                .thenThrow(new IllegalStateException("секретная причина сбоя"));

        mockMvc.perform(get("/substations"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.title").value("Internal server error"))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("Внутренняя ошибка сервера"));

        assertThat(handlerAppender.list)
                .filteredOn(event -> event.getLevel().toString().equals("ERROR"))
                .anySatisfy(event -> {
                    assertThat(event.getFormattedMessage())
                            .contains("HTTP GET /substations -> 500");
                    assertThat(event.getFormattedMessage()).contains("code=INTERNAL_ERROR");
                    assertThat(event.getFormattedMessage()).contains("user=engineer-1");
                    assertThat(event.getThrowableProxy()).isNotNull();
                });
    }

    private static List<String> messages(ListAppender<ILoggingEvent> appender) {
        return appender.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .toList();
    }
}
