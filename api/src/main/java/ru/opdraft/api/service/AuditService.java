package ru.opdraft.api.service;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.opdraft.api.audit.SiemExporter;
import ru.opdraft.api.entity.AuditEvent;
import ru.opdraft.api.repository.AuditEventRepository;

/**
 * Слушатель событий аудита: сохраняет запись в БД и передаёт её
 * в SIEM-экспортёр. Вызывается синхронно в транзакции мутации.
 */
@Service
public class AuditService {

    private final AuditEventRepository repository;
    private final SiemExporter siemExporter;

    public AuditService(AuditEventRepository repository, SiemExporter siemExporter) {
        this.repository = repository;
        this.siemExporter = siemExporter;
    }

    @EventListener
    @Transactional
    public void onAuditEvent(AuditEvent event) {
        event.setCreatedBy(event.getActor());
        AuditEvent saved = repository.save(event);
        siemExporter.export(saved);
    }
}
