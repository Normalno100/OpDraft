package ru.opdraft.api.exception;

import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

/**
 * Бизнес-ошибка REST-слоя с HTTP-статусом, кодом домена и человекочитаемым
 * описанием. Глобальный обработчик транслирует её в RFC 7807
 * ({@code application/problem+json}).
 */
public class BusinessException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final String title;
    private final List<Map<String, Object>> errors;

    public BusinessException(HttpStatus status, String code, String title, String detail) {
        this(status, code, title, detail, null);
    }

    public BusinessException(HttpStatus status, String code, String title, String detail,
                             List<Map<String, Object>> errors) {
        super(detail);
        this.status = status;
        this.code = code;
        this.title = title;
        this.errors = errors == null ? List.of() : List.copyOf(errors);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getTitle() {
        return title;
    }

    public List<Map<String, Object>> getErrors() {
        return errors;
    }

    public static BusinessException conflict(String code, String detail) {
        return new BusinessException(HttpStatus.CONFLICT, code, "Conflict", detail);
    }

    public static BusinessException badRequest(String code, String detail) {
        return new BusinessException(HttpStatus.BAD_REQUEST, code, "Bad request", detail);
    }

    public static BusinessException verificationFailed(String detail, List<Map<String, Object>> errors) {
        return new BusinessException(HttpStatus.CONFLICT, "VERIFICATION_FAILED",
                "Verification failed", detail, errors);
    }
}
