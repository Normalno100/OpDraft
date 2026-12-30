package ru.opdraft.api.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import ru.opdraft.api.entity.AuditEvent;

/**
 * Логирующая реализация {@link SiemExporter} — заглушка до интеграции с SIEM
 * в S11. Не бросает исключений, чтобы не блокировать бизнес-операции.
 */
@Component
public class LoggingSiemExporter implements SiemExporter {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingSiemExporter.class);

    @Override
    public void export(AuditEvent event) {
        LOG.info("SIEM AUDIT action={} entityType={} entityId={} actor={} timestamp={} before={} after={}",
                event.getAction(),
                event.getEntityType(),
                event.getEntityId(),
                event.getActor(),
                event.getTimestamp(),
                event.getBeforeJson(),
                event.getAfterJson());
    }
}
