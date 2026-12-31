package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** История бланка переключений: статусы и проверки верификатора. */
@Schema(description = "История бланка переключений: статусы и проверки верификатора.")
public record BlankHistoryDto(
        @Schema(description = "Лента переходов статуса бланка.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<BlankStatusHistoryDto> statusHistory,
        @Schema(description = "История проверок верификатора.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<BlankVerificationHistoryDto> verificationHistory) {
}
