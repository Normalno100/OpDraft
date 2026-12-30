package ru.opdraft.api.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import ru.opdraft.api.entity.BlankEntity;
import ru.opdraft.api.entity.BlankStatusHistoryEntity;
import ru.opdraft.api.exception.DomainException;
import ru.opdraft.api.repository.BlankStatusHistoryRepository;
import ru.opdraft.core.lifecycle.BlankAction;
import ru.opdraft.core.lifecycle.BlankStatusMachine;
import ru.opdraft.core.lifecycle.Transition;
import ru.opdraft.core.model.BlankRole;
import ru.opdraft.core.model.BlankStatus;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Проверяет {@link BlankLifecycleService} по всей матрице
 * «переход × роль»: допустимые переходы меняют статус и пишут аудит,
 * запрещённые роли получают 403, недопустимые переходы — 409.
 */
class BlankLifecycleServiceTest {

    private final BlankStatusMachine machine = BlankStatusMachine.defaultMachine();

    @Test
    void everyAllowedTransitionSucceedsForEachAllowedRoleAndIsAudited() {
        for (BlankStatus from : BlankStatus.values()) {
            for (Transition transition : machine.transitionsFrom(from)) {
                for (BlankRole role : BlankRole.values()) {
                    if (!transition.allows(role)) {
                        continue;
                    }
                    RecordingAuditPublisher publisher = new RecordingAuditPublisher();
                    BlankLifecycleService local = new BlankLifecycleService(publisher, historyRepository());
                    BlankEntity blank = blank(from);

                    BlankStatus result = local.transition(blank, transition.action(),
                            "actor-" + role, Set.of(role), "комментарий");

                    assertThat(result).isEqualTo(transition.to());
                    assertThat(blank.getStatus()).isEqualTo(transition.to().name());
                    assertThat(publisher.events).containsExactly(new PublishedEvent(
                            "BLANK_STATUS_CHANGED",
                            "BLANK",
                            null,
                            "actor-" + role,
                            Map.of("status", from.name()),
                            Map.of(
                                    "status", transition.to().name(),
                                    "transition", transition.action().name(),
                                    "comment", "комментарий")));
                }
            }
        }
    }

    @Test
    void everyTransitionIsForbiddenForRolesNotListedForIt() {
        for (BlankStatus from : BlankStatus.values()) {
            for (Transition transition : machine.transitionsFrom(from)) {
                for (BlankRole role : BlankRole.values()) {
                    if (transition.allows(role)) {
                        continue;
                    }
                    RecordingAuditPublisher publisher = new RecordingAuditPublisher();
                    BlankLifecycleService local = new BlankLifecycleService(publisher, historyRepository());
                    BlankEntity blank = blank(from);

                    assertThatThrownBy(() -> local.transition(blank, transition.action(),
                            "actor-" + role, Set.of(role), null))
                            .isInstanceOfSatisfying(DomainException.class, ex -> {
                                assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                                assertThat(ex.getCode()).isEqualTo("ACCESS_DENIED");
                            })
                            .hasMessageContaining(from.name())
                            .hasMessageContaining(transition.to().name());
                    assertThat(blank.getStatus()).isEqualTo(from.name());
                    assertThat(publisher.events).isEmpty();
                }
            }
        }
    }

    @Test
    void everyUndefinedTransitionIsRejectedForEveryRole() {
        for (BlankStatus from : BlankStatus.values()) {
            for (BlankAction action : BlankAction.values()) {
                if (machine.find(from, action).isPresent()) {
                    continue;
                }
                for (BlankRole role : BlankRole.values()) {
                    RecordingAuditPublisher publisher = new RecordingAuditPublisher();
                    BlankLifecycleService local = new BlankLifecycleService(publisher, historyRepository());
                    BlankEntity blank = blank(from);

                    assertThatThrownBy(() -> local.transition(blank, action,
                            "actor-" + role, Set.of(role), null))
                            .isInstanceOfSatisfying(DomainException.class, ex -> {
                                assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                                assertThat(ex.getCode()).isEqualTo("INVALID_STATUS");
                            })
                            .hasMessageContaining(from.name());
                    assertThat(blank.getStatus()).isEqualTo(from.name());
                    assertThat(publisher.events).isEmpty();
                }
            }
        }
    }

    @Test
    void noRolesCannotPerformTransition() {
        RecordingAuditPublisher publisher = new RecordingAuditPublisher();
        BlankLifecycleService local = new BlankLifecycleService(publisher, historyRepository());
        BlankEntity blank = blank(BlankStatus.ON_APPROVAL);

        assertThatThrownBy(() -> local.transition(blank, BlankAction.APPROVE,
                "guest", Set.of(), null))
                .isInstanceOfSatisfying(DomainException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThat(blank.getStatus()).isEqualTo(BlankStatus.ON_APPROVAL.name());
        assertThat(publisher.events).isEmpty();
    }

    @Test
    void publicTransitionUsesCurrentAuthenticatedActorAndRoles() {
        RecordingAuditPublisher publisher = new RecordingAuditPublisher();
        List<BlankStatusHistoryEntity> recordedHistory = new ArrayList<>();
        BlankLifecycleService local = new BlankLifecycleService(publisher, historyRepository(recordedHistory));
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("dispatcher-1", "n/a", "ROLE_DISPATCHER"));
        try {
            BlankEntity blank = blank(BlankStatus.ON_APPROVAL);

            local.transition(blank, BlankAction.APPROVE, "Согласовано");

            assertThat(blank.getStatus()).isEqualTo(BlankStatus.APPROVED.name());
            assertThat(publisher.events).containsExactly(new PublishedEvent(
                    "BLANK_STATUS_CHANGED",
                    "BLANK",
                    null,
                    "dispatcher-1",
                    Map.of("status", "ON_APPROVAL"),
                    Map.of("status", "APPROVED", "transition", "APPROVE",
                            "comment", "Согласовано")));
            assertThat(recordedHistory).hasSize(1);
            BlankStatusHistoryEntity history = recordedHistory.get(0);
            assertThat(history.getFromStatus()).isEqualTo("ON_APPROVAL");
            assertThat(history.getToStatus()).isEqualTo("APPROVED");
            assertThat(history.getTransition()).isEqualTo("APPROVE");
            assertThat(history.getComment()).isEqualTo("Согласовано");
            assertThat(history.getChangedBy()).isEqualTo("dispatcher-1");
            assertThat(history.getChangedAt()).isNotNull();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void directStatusMutationWithoutServiceCapabilityIsForbidden() {
        BlankEntity blank = blank(BlankStatus.DRAFT);

        assertThatThrownBy(() -> blank.applyLifecycleTransition(BlankStatus.APPROVED, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BlankLifecycleService");
        assertThat(blank.getStatus()).isEqualTo(BlankStatus.DRAFT.name());
    }

    @Test
    void entityHasNoPublicStatusSetter() {
        boolean hasPublicSetter = Arrays.stream(BlankEntity.class.getMethods())
                .map(Method::getName)
                .anyMatch("setStatus"::equals);

        assertThat(hasPublicSetter).isFalse();
    }

    @ParameterizedTest
    @EnumSource(BlankStatus.class)
    void terminalOrInitialStatesHaveExpectedOutgoingTransitions(BlankStatus status) {
        Set<Transition> outgoing = machine.transitionsFrom(status);
        switch (status) {
            case DRAFT -> assertThat(outgoing).hasSize(4);
            case UNDER_VERIFICATION -> assertThat(outgoing).hasSize(4);
            case NEEDS_CORRECTION -> assertThat(outgoing).hasSize(3);
            case ON_APPROVAL -> assertThat(outgoing).hasSize(3);
            case APPROVED -> assertThat(outgoing).hasSize(1);
            case IN_EXECUTION -> assertThat(outgoing).hasSize(1);
            case COMPLETED -> assertThat(outgoing).isEmpty();
        }
    }

    private static BlankEntity blank(BlankStatus status) {
        return new BlankEntity(1L, 1L, status.name());
    }

    private static BlankStatusHistoryRepository historyRepository() {
        return historyRepository(new ArrayList<>());
    }

    /** Динамический прокси-заглушка репозитория истории без Mockito. */
    private static BlankStatusHistoryRepository historyRepository(List<BlankStatusHistoryEntity> sink) {
        return (BlankStatusHistoryRepository) Proxy.newProxyInstance(
                BlankStatusHistoryRepository.class.getClassLoader(),
                new Class<?>[]{BlankStatusHistoryRepository.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "save" -> {
                            @SuppressWarnings("unchecked")
                            BlankStatusHistoryEntity entity = (BlankStatusHistoryEntity) args[0];
                            sink.add(entity);
                            return entity;
                        }
                        case "toString" -> {
                            return "InMemoryBlankStatusHistoryRepository";
                        }
                        case "hashCode" -> {
                            return System.identityHashCode(proxy);
                        }
                        case "equals" -> {
                            return proxy == args[0];
                        }
                        default -> {
                            return null;
                        }
                    }
                });
    }

    private record PublishedEvent(String action, String entityType, Long entityId,
                                  String actor, Object before, Object after) {
    }

    /** Простая запись аудит-событий для юнит-теста без Mockito. */
    private static final class RecordingAuditPublisher extends AuditPublisher {

        private final List<PublishedEvent> events = new ArrayList<>();

        private RecordingAuditPublisher() {
            super(null, null);
        }

        @Override
        public void publish(String action, String entityType, Long entityId,
                            Object before, Object after) {
            events.add(new PublishedEvent(action, entityType, entityId,
                    "system", before, after));
        }

        @Override
        public void publish(String action, String entityType, Long entityId, String actor,
                            Object before, Object after) {
            events.add(new PublishedEvent(action, entityType, entityId, actor, before, after));
        }
    }
}
