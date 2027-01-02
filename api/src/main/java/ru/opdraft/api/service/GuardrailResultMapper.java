package ru.opdraft.api.service;

import ru.opdraft.api.dto.GuardrailAmbiguousEntityDto;
import ru.opdraft.api.dto.GuardrailIssueDto;
import ru.opdraft.api.dto.GuardrailResultDto;
import ru.opdraft.core.guardrails.GuardrailAmbiguousEntity;
import ru.opdraft.core.guardrails.GuardrailIssue;
import ru.opdraft.core.guardrails.GuardrailResult;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Преобразование результата guardrails ядра в REST-DTO и детализацию ошибок. */
public final class GuardrailResultMapper {

    private GuardrailResultMapper() {
    }

    public static GuardrailResultDto toDto(GuardrailResult result) {
        if (result == null) {
            return null;
        }
        List<GuardrailIssueDto> issues = result.issues().stream()
                .map(GuardrailResultMapper::toIssueDto)
                .toList();
        List<GuardrailAmbiguousEntityDto> ambiguous = result.ambiguousEntities().stream()
                .map(GuardrailResultMapper::toAmbiguousDto)
                .toList();
        return new GuardrailResultDto(
                result.accepted(),
                result.requiresManualEdit(),
                result.confidence(),
                issues,
                ambiguous);
    }

    /** Детализация замечаний для {@code errors[]} ответа problem+json. */
    public static List<Map<String, Object>> toProblemErrors(List<GuardrailIssue> issues) {
        List<Map<String, Object>> errors = new ArrayList<>();
        if (issues == null) {
            return errors;
        }
        for (GuardrailIssue issue : issues) {
            Map<String, Object> error = new LinkedHashMap<>();
            String field = issue.operationId() != null
                    ? issue.operationId()
                    : issue.deviceId() != null ? issue.deviceId() : issue.type().name();
            error.put("field", field);
            error.put("type", issue.type().name());
            error.put("message", issue.message());
            error.put("ruleId", issue.ruleId());
            error.put("normativeRef", issue.normativeRef());
            error.put("severity", issue.severity().name());
            if (issue.operationId() != null) {
                error.put("operationId", issue.operationId());
            }
            if (issue.deviceId() != null) {
                error.put("deviceId", issue.deviceId());
            }
            errors.add(error);
        }
        return errors;
    }

    private static GuardrailIssueDto toIssueDto(GuardrailIssue issue) {
        return new GuardrailIssueDto(
                issue.type(),
                issue.operationId(),
                issue.deviceId(),
                issue.message(),
                issue.ruleId(),
                issue.normativeRef(),
                issue.severity());
    }

    private static GuardrailAmbiguousEntityDto toAmbiguousDto(GuardrailAmbiguousEntity entity) {
        return new GuardrailAmbiguousEntityDto(
                entity.text(),
                entity.operationId(),
                entity.reason());
    }
}
