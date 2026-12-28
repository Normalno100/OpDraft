package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.AuditEvent;

import java.util.List;

public interface AuditEventRepository extends JpaRepository<AuditEvent, Long> {

    List<AuditEvent> findByEntityTypeAndEntityIdOrderByTimestampAsc(String entityType, Long entityId);

    List<AuditEvent> findByActionOrderByTimestampAsc(String action);
}
