package ru.opdraft.api.audit;

import ru.opdraft.api.entity.AuditEvent;

/**
 * Экспорт событий аудит-журнала во внешнюю SIEM.
 *
 * <p>В текущей итерации подключена только логирующая заглушка
 * {@link LoggingSiemExporter}; реальная интеграция выполняется в S11.
 */
public interface SiemExporter {

    void export(AuditEvent event);
}
