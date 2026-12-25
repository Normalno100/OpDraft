-- OpDraft: правила блокировки как данные (ТЗ 04, раздел 6; AGENTS.md §4 п.6).
-- Формат predicate_json описан в docs/blocking-rules.md.
-- Конвенции аудита: created_by/created_at/updated_at и soft-delete через deleted_at.

CREATE TABLE blocking_rules (
    id             BIGSERIAL    PRIMARY KEY,
    code           VARCHAR(64)  NOT NULL,
    description    TEXT         NOT NULL,
    predicate_json JSONB        NOT NULL
                   CHECK (jsonb_typeof(predicate_json) = 'object'),
    severity       VARCHAR(16)  NOT NULL
                   CHECK (severity IN ('ERROR', 'WARNING')),
    normative_ref  VARCHAR(512) NOT NULL,
    enabled        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by     VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at     TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_blocking_rules_code ON blocking_rules (code);
CREATE INDEX idx_blocking_rules_enabled ON blocking_rules (enabled);
