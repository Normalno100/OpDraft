-- OpDraft: базовая схема (стартовая точка, расширяется малыми PR).
-- Конвенции Flyway см. AGENTS.md: применённые миграции НЕ изменять,
-- новые изменения — только новым файлом V<n+1>__....sql

CREATE TABLE network_node (
    id          BIGSERIAL PRIMARY KEY,
    external_id VARCHAR(64)  NOT NULL UNIQUE,
    name        VARCHAR(255) NOT NULL,
    voltage_kv  NUMERIC(6, 1),
    deleted_at  TIMESTAMPTZ,                 -- soft-delete обязателен (AGENTS.md)
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE audit_log (
    id         BIGSERIAL PRIMARY KEY,
    actor      VARCHAR(255) NOT NULL,
    action     VARCHAR(128) NOT NULL,
    entity     VARCHAR(128) NOT NULL,
    entity_id  VARCHAR(64),
    details    JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_log_entity ON audit_log (entity, entity_id);
