package ru.opdraft.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.opdraft.core.model.BlankStatus;
import ru.opdraft.api.dto.ApproveBlankRequest;
import ru.opdraft.api.dto.BlankDto;
import ru.opdraft.api.dto.BlankHistoryDto;
import ru.opdraft.api.dto.BlankListItemDto;
import ru.opdraft.api.dto.CancelBlankRequest;
import ru.opdraft.api.dto.ExecutionUpdateRequest;
import ru.opdraft.api.dto.RejectBlankRequest;
import ru.opdraft.api.dto.SaveOperationsRequest;
import ru.opdraft.api.dto.SubmitBlankRequest;
import ru.opdraft.api.dto.VerificationReportDto;
import ru.opdraft.api.service.BlankService;

import java.time.LocalDate;
import java.util.List;

/** Жизненный цикл бланка переключений: правка, верификация, согласование, исполнение. */
@RestController
@RequestMapping("/blanks")
@Tag(name = "Blanks", description = "Черновики, верификация и жизненный цикл бланков переключений.")
public class BlankController {

    private final BlankService service;

    public BlankController(BlankService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('OPERATOR', 'DISPATCHER', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "listBlanks",
            summary = "Список бланков",
            description = "Возвращает краткие карточки бланков для дашборда с фильтрами по автору, "
                    + "подстанции, статусу и дате создания. Доступ — любой аутентифицированный пользователь.")
    public List<BlankListItemDto> list(
            @RequestParam(name = "mine", defaultValue = "false") boolean mine,
            @RequestParam(name = "substationId", required = false) Long substationId,
            @RequestParam(name = "status", required = false) BlankStatus status,
            @RequestParam(name = "dateFrom", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(name = "dateTo", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo) {
        return service.list(mine, substationId, status, dateFrom, dateTo);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('OPERATOR', 'DISPATCHER', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "getBlank",
            summary = "Получить бланк",
            description = "Возвращает бланк с операциями, текущим статусом и последним отчётом верификатора.")
    public BlankDto get(@PathVariable("id") Long id) {
        return service.get(id);
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyRole('OPERATOR', 'DISPATCHER', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "getBlankHistory",
            summary = "История бланка",
            description = "Возвращает ленту переходов статуса с авторами и временем "
                    + "и историю проверок верификатора.")
    public BlankHistoryDto getHistory(@PathVariable("id") Long id) {
        return service.getHistory(id);
    }

    @PostMapping("/{id}/verify")
    @PreAuthorize("hasAnyRole('OPERATOR', 'DISPATCHER', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "verifyBlank",
            summary = "Верифицировать бланк",
            description = "Запускает детерминированный верификатор для текущей версии бланка "
                    + "и сохраняет отчёт. При замечаниях переводит бланк в NEEDS_CORRECTION.")
    public VerificationReportDto verify(@PathVariable("id") Long id) {
        return service.verify(id);
    }

    @PutMapping("/{id}/operations")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "saveBlankOperations",
            summary = "Сохранить операции бланка",
            description = "Заменяет последовательность операций с различением авторства AI/HUMAN; "
                    + "сбрасывает предыдущий отчёт верификатора.")
    public BlankDto saveOperations(@PathVariable("id") Long id,
                                   @Valid @RequestBody SaveOperationsRequest request) {
        return service.saveOperations(id, request);
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "submitBlank",
            summary = "Отправить бланк на согласование",
            description = "Повторно верифицирует бланк и переводит его в статус ON_APPROVAL. "
                    + "При замечаниях ERROR возвращает 409 VERIFICATION_FAILED.")
    public BlankDto submit(@PathVariable("id") Long id,
                           @Valid @RequestBody(required = false) SubmitBlankRequest request) {
        return service.submit(id, request);
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    @Operation(operationId = "approveBlank",
            summary = "Утвердить бланк с ЭП",
            description = "Утверждает бланк в статусе ON_APPROVAL с электронной подписью.")
    public BlankDto approve(@PathVariable("id") Long id,
                            @Valid @RequestBody ApproveBlankRequest request) {
        return service.approve(id, request);
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('DISPATCHER', 'ADMIN')")
    @Operation(operationId = "rejectBlank",
            summary = "Отклонить бланк",
            description = "Отклоняет бланк в статусе ON_APPROVAL с указанием причины "
                    + "и переводит его в NEEDS_CORRECTION.")
    public BlankDto reject(@PathVariable("id") Long id,
                           @Valid @RequestBody RejectBlankRequest request) {
        return service.reject(id, request);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ENGINEER', 'ADMIN')")
    @Operation(operationId = "cancelBlank",
            summary = "Отменить бланк заявителем",
            description = "Отзывает бланк, отправленный на согласование, "
                    + "и возвращает его в статус DRAFT.")
    public BlankDto cancel(@PathVariable("id") Long id,
                           @Valid @RequestBody(required = false) CancelBlankRequest request) {
        return service.cancel(id, request);
    }

    @PatchMapping("/{id}/execution")
    @PreAuthorize("hasAnyRole('OPERATOR', 'ADMIN')")
    @Operation(operationId = "updateExecution",
            summary = "Отметить выполнение операции",
            description = "Обновляет отметку выполнения одной операции утверждённого бланка; "
                    + "после выполнения всех операций переводит бланк в COMPLETED.")
    public BlankDto updateExecution(@PathVariable("id") Long id,
                                    @Valid @RequestBody ExecutionUpdateRequest request) {
        return service.updateExecution(id, request);
    }
}
