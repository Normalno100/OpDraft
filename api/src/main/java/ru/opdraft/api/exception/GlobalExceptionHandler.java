package ru.opdraft.api.exception;

import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import ru.opdraft.api.security.CurrentActor;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Централизованные ошибки REST в формате RFC 7807
 * ({@code application/problem+json}).
 *
 * <p>Каждый ответ содержит код ошибки домена в свойстве {@code code};
 * бизнес-исключения ({@link BusinessException}) транслируются в problem
 * с их HTTP-статусом, заголовком, детализацией и списком ошибок по полям.
 * Все ответы 4xx/5xx логируются с идентификатором пользователя.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ProblemDetail> handleBusiness(BusinessException ex, HttpServletRequest request) {
        return problem(ex.getStatus(), ex.getTitle(), ex.getMessage(), ex.getCode(), request,
                ex.getErrors(), ex);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound(ResourceNotFoundException ex,
                                                        HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "Resource not found", ex.getMessage(),
                "RESOURCE_NOT_FOUND", request, null, ex);
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ProblemDetail> handleNoRoute(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.NOT_FOUND, "Resource not found", "Ресурс не найден",
                "RESOURCE_NOT_FOUND", request, null, ex);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex,
                                                          HttpServletRequest request) {
        List<Map<String, Object>> errors = new ArrayList<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.add(Map.of(
                    "field", fieldError.getField(),
                    "message", fieldError.getDefaultMessage() == null ? "invalid value" : fieldError.getDefaultMessage()));
        }
        return problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "Запрос содержит некорректные поля", "VALIDATION_ERROR", request, errors, ex);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ProblemDetail> handleMethodValidation(HandlerMethodValidationException ex,
                                                                HttpServletRequest request) {
        List<Map<String, Object>> errors = new ArrayList<>();
        for (ParameterValidationResult result : ex.getAllValidationResults()) {
            String field = result.getMethodParameter().getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                errors.add(Map.of(
                        "field", field == null ? "parameter" : field,
                        "message", error.getDefaultMessage() == null ? "invalid value" : error.getDefaultMessage()));
            }
        }
        return problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "Некорректные параметры запроса", "VALIDATION_ERROR", request, errors, ex);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex,
                                                                   HttpServletRequest request) {
        List<Map<String, Object>> errors = ex.getConstraintViolations().stream()
                .map(v -> Map.<String, Object>of(
                        "field", v.getPropertyPath().toString(),
                        "message", v.getMessage()))
                .toList();
        return problem(HttpStatus.BAD_REQUEST, "Validation failed",
                "Некорректные параметры запроса", "VALIDATION_ERROR", request, errors, ex);
    }

    @ExceptionHandler({
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class
    })
    public ResponseEntity<ProblemDetail> handleBadRequest(Exception ex, HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "Bad request",
                "Некорректный формат запроса", "INVALID_REQUEST", request, null, ex);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleUnauthenticated(AuthenticationException ex,
                                                               HttpServletRequest request) {
        return problem(HttpStatus.UNAUTHORIZED, "Unauthorized",
                "Требуется аутентификация", "UNAUTHORIZED", request, null, ex);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex,
                                                            HttpServletRequest request) {
        return problem(HttpStatus.FORBIDDEN, "Forbidden",
                "Недостаточно прав для выполнения операции", "ACCESS_DENIED", request, null, ex);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleConflict(DataIntegrityViolationException ex,
                                                        HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "Conflict",
                "Нарушение целостности данных", "DATA_INTEGRITY_VIOLATION", request, null, ex);
    }

    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, OptimisticLockException.class})
    public ResponseEntity<ProblemDetail> handleOptimisticLock(Exception ex,
                                                              HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "Conflict",
                "Бланк изменён другим пользователем; обновите данные и повторите операцию",
                "VERSION_CONFLICT", request, null, ex);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ProblemDetail> handleIllegalArgument(IllegalArgumentException ex,
                                                               HttpServletRequest request) {
        return problem(HttpStatus.BAD_REQUEST, "Bad request",
                ex.getMessage() == null ? "Некорректный запрос" : ex.getMessage(),
                "INVALID_REQUEST", request, null, ex);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex,
                                                                  HttpServletRequest request) {
        return problem(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed",
                "Метод не поддерживается для этого ресурса", "METHOD_NOT_ALLOWED", request, null, ex);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex,
                                                                     HttpServletRequest request) {
        return problem(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type",
                "Неподдерживаемый тип содержимого запроса", "UNSUPPORTED_MEDIA_TYPE", request, null, ex);
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public ResponseEntity<ProblemDetail> handleMediaTypeNotAcceptable(HttpMediaTypeNotAcceptableException ex,
                                                                      HttpServletRequest request) {
        return problem(HttpStatus.NOT_ACCEPTABLE, "Not acceptable",
                "Неподдерживаемый тип ответа", "NOT_ACCEPTABLE", request, null, ex);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        // Детали внутренней ошибки не раскрываются клиенту, но попадают в лог.
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error",
                "Внутренняя ошибка сервера", "INTERNAL_ERROR", request, null, ex);
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status,
                                                         String title,
                                                         String detail,
                                                         String code,
                                                         HttpServletRequest request,
                                                         List<Map<String, Object>> errors,
                                                         Throwable cause) {
        logProblem(status, code, request, detail, cause);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", code);
        if (errors != null && !errors.isEmpty()) {
            problem.setProperty("errors", errors);
        }
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    private static void logProblem(HttpStatus status, String code, HttpServletRequest request,
                                   String detail, Throwable cause) {
        String user = CurrentActor.name();
        String method = request.getMethod();
        String path = request.getRequestURI();
        if (status.is5xxServerError()) {
            LOG.error("HTTP {} {} -> {} code={} user={} detail={}",
                    method, path, status.value(), code, user, detail, cause);
        } else {
            LOG.warn("HTTP {} {} -> {} code={} user={} detail={}",
                    method, path, status.value(), code, user, detail);
        }
    }
}
