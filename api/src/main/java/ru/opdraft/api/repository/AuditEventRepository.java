package ru.opdraft.api.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.opdraft.api.entity.AuditEventEntity;

public interface AuditEventRepository extends JpaRepository<AuditEventEntity, Long> {
}
