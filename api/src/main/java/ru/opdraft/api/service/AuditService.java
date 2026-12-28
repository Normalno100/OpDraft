package ru.opdraft.api.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.opdraft.api.entity.AuditEventEntity;
import ru.opdraft.api.repository.AuditEventRepository;

import java.time.Instant;
import java.util.Map;

/** Запись событий в аудит-журнал (БД). */
@Service
@Transactional
public class AuditService {

    private final AuditEventRepository repository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public void record(String eventType, String entityType, Long entityId, String actor,
                       Map<String, Object> payload) {
        JsonNode payloadJson = payload == null || payload.isEmpty()
                ? null
                : objectMapper.valueToTree(payload);
        AuditEventEntity event = new AuditEventEntity(
                eventType, entityType, entityId, actor, payloadJson, Instant.now());
        event.setCreatedBy(actor);
        repository.save(event);
    }
}
