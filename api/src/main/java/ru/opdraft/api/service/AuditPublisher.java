package ru.opdraft.api.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import ru.opdraft.api.entity.AuditEvent;
import ru.opdraft.api.security.CurrentActor;

import java.time.Instant;

/**
 * Публикует события аудита через Spring Events. Слушатель
 * {@link AuditService} синхронно сохраняет событие в БД в той же
 * транзакции и передаёт его в {@code SiemExporter}.
 */
@Service
public class AuditPublisher {

    private final ApplicationEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public AuditPublisher(ApplicationEventPublisher eventPublisher, ObjectMapper objectMapper) {
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    public void publish(String action, String entityType, Long entityId, Object before, Object after) {
        publish(action, entityType, entityId, CurrentActor.name(), before, after);
    }

    public void publish(String action, String entityType, Long entityId, String actor,
                        Object before, Object after) {
        AuditEvent event = new AuditEvent(
                action,
                entityType,
                entityId,
                actor,
                toJson(before),
                toJson(after),
                Instant.now());
        eventPublisher.publishEvent(event);
    }

    private JsonNode toJson(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof JsonNode node) {
            return node;
        }
        return objectMapper.valueToTree(value);
    }
}
