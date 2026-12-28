package ru.opdraft.api.exception;

import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

/** Доменная ошибка REST-слоя с кодом и HTTP-статусом (RFC 7807). */
public class DomainException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final String title;
    private final List<Map<String, Object>> errors;

    public DomainException(HttpStatus status, String code, String title, String detail) {
        this(status, code, title, detail, null);
    }

    public DomainException(HttpStatus status, String code, String title, String detail,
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

    public static DomainException conflict(String code, String detail) {
        return new DomainException(HttpStatus.CONFLICT, code, "Conflict", detail);
    }

    public static DomainException badRequest(String code, String detail) {
        return new DomainException(HttpStatus.BAD_REQUEST, code, "Bad request", detail);
    }

    public static DomainException verificationFailed(String detail, List<Map<String, Object>> errors) {
        return new DomainException(HttpStatus.CONFLICT, "VERIFICATION_FAILED", "Verification failed", detail, errors);
    }
}
