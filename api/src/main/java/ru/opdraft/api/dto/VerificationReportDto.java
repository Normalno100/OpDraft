package ru.opdraft.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** Отчёт детерминированного верификатора по текущей версии бланка. */
@Schema(description = "Отчёт детерминированного верификатора по текущей версии бланка.")
public record VerificationReportDto(
        @Schema(description = "Истина, если замечаний нет.", requiredMode = Schema.RequiredMode.REQUIRED)
        boolean valid,
        @Schema(description = "Список замечаний верификатора.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        List<VerificationIssueDto> issues,
        @Schema(description = "Предсказанное конечное состояние изменённых аппаратов.")
        List<DeviceStateChangeDto> predictedState) {
}
