package ru.opdraft.api.exception;

import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;

/** Доменная ошибка REST-слоя с кодом и HTTP-статусом (RFC 7807). */
public class DomainException extends BusinessException {

    public DomainException(HttpStatus status, String code, String title, String detail) {
        super(status, code, title, detail);
    }

    public DomainException(HttpStatus status, String code, String title, String detail,
                           List<Map<String, Object>> errors) {
        super(status, code, title, detail, errors);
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

    public static DomainException serviceUnavailable(String code, String detail) {
        return new DomainException(HttpStatus.SERVICE_UNAVAILABLE, code, "Service unavailable", detail);
    }
}
