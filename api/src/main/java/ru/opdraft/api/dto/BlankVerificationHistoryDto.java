package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

/** Запись истории проверки бланка верификатором. */
@Schema(description = "Запись истории проверки бланка верификатором.")
public record BlankVerificationHistoryDto(
        @Schema(description = "Идентификатор записи проверки.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Long id,
        @Schema(description = "Пользователь, выполнивший проверку.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String verifiedBy,
        @Schema(description = "Время выполнения проверки.", format = "date-time",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Instant verifiedAt,
        @Schema(description = "Отчёт верификатора.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        VerificationReportDto report) {
}
