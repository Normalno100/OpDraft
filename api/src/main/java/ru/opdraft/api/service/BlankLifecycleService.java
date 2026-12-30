package ru.opdraft.api.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.opdraft.api.entity.BlankEntity;
import ru.opdraft.api.entity.BlankStatusHistoryEntity;
import ru.opdraft.api.exception.DomainException;
import ru.opdraft.api.repository.BlankStatusHistoryRepository;
import ru.opdraft.api.security.CurrentActor;
import ru.opdraft.core.lifecycle.BlankAction;
import ru.opdraft.core.lifecycle.BlankStatusMachine;
import ru.opdraft.core.lifecycle.Transition;
import ru.opdraft.core.model.BlankRole;
import ru.opdraft.core.model.BlankStatus;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Единственный сервис, выполняющий переходы статуса бланка переключений.
 *
 * <p>Проверяет допустимость перехода по таблице
 * {@link BlankStatusMachine} и права роли текущего пользователя, после чего
 * мутирует статус сущности через capability-токен и публикует событие
 * {@code BLANK_STATUS_CHANGED} в аудит-журнал.
 */
@Service
public class BlankLifecycleService {

    /**
     * Capability-токен: его конструктор закрыт, экземпляр создаёт только
     * {@link BlankLifecycleService}. Без токена {@link BlankEntity} не даёт
     * изменить статус напрямую.
     */
    public static final class TransitionAuthorization {
        private TransitionAuthorization() {
        }
    }

    private static final TransitionAuthorization AUTHORIZATION = new TransitionAuthorization();

    private final AuditPublisher auditPublisher;
    private final BlankStatusHistoryRepository historyRepository;
    private final BlankStatusMachine machine = BlankStatusMachine.defaultMachine();

    public BlankLifecycleService(AuditPublisher auditPublisher,
                                 BlankStatusHistoryRepository historyRepository) {
        this.auditPublisher = auditPublisher;
        this.historyRepository = historyRepository;
    }

    /**
     * Выполняет переход статуса бланка для текущего аутентифицированного
     * пользователя. Бросает 409 {@code INVALID_STATUS}, если переход
     * недопустим из текущего статуса, и 403 {@code ACCESS_DENIED}, если
     * у пользователя нет разрешающей роли.
     */
    @Transactional
    public BlankStatus transition(BlankEntity blank, BlankAction action, String comment) {
        return transition(blank, action, CurrentActor.name(), CurrentActor.roles(), comment);
    }

    BlankStatus transition(BlankEntity blank,
                           BlankAction action,
                           String actor,
                           Set<BlankRole> actorRoles,
                           String comment) {
        Objects.requireNonNull(blank, "blank");
        Objects.requireNonNull(action, "action");
        BlankStatus from = BlankStatus.valueOf(blank.getStatus());
        Transition transition = machine.find(from, action)
                .orElseThrow(() -> DomainException.conflict("INVALID_STATUS",
                        "Операция недоступна для бланка в статусе " + from));

        if (!transition.allowsAny(actorRoles)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Forbidden",
                    "Недостаточно прав для перехода бланка " + from + " -> "
                            + transition.to() + " (" + action + ")");
        }

        blank.applyLifecycleTransition(transition.to(), AUTHORIZATION);

        historyRepository.save(new BlankStatusHistoryEntity(
                blank.getId(),
                from.name(),
                transition.to().name(),
                action.name(),
                comment,
                actor,
                Instant.now()));

        Map<String, Object> before = Map.of("status", from.name());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("status", transition.to().name());
        after.put("transition", action.name());
        if (comment != null) {
            after.put("comment", comment);
        }
        auditPublisher.publish("BLANK_STATUS_CHANGED", "BLANK", blank.getId(),
                actor, before, after);
        return transition.to();
    }
}
