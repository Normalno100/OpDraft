-- OpDraft: задачи, бланки, операции бланка и журнал событий жизненного цикла.
-- Конвенции аудита: created_by/created_at/updated_at и soft-delete через deleted_at.

CREATE TABLE tasks (
    id            BIGSERIAL    PRIMARY KEY,
    substation_id BIGINT       NOT NULL REFERENCES substations (id),
    text          TEXT         NOT NULL,
    blank_id      BIGINT,
    created_by    VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at    TIMESTAMPTZ
);

CREATE INDEX idx_tasks_substation_id ON tasks (substation_id);

CREATE TABLE blanks (
    id                        BIGSERIAL    PRIMARY KEY,
    task_id                   BIGINT       NOT NULL REFERENCES tasks (id),
    substation_id             BIGINT       NOT NULL REFERENCES substations (id),
    status                    VARCHAR(32)  NOT NULL
                              CHECK (status IN ('DRAFT', 'UNDER_VERIFICATION', 'NEEDS_CORRECTION',
                                                'ON_APPROVAL', 'APPROVED', 'IN_EXECUTION', 'COMPLETED')),
    requires_manual_edit      BOOLEAN      NOT NULL DEFAULT TRUE,
    verification_report_json  JSONB,
    signature                 VARCHAR(8192),
    approved_by               VARCHAR(255),
    approved_at               TIMESTAMPTZ,
    rejection_reason          TEXT,
    submitted_at              TIMESTAMPTZ,
    completed_at              TIMESTAMPTZ,
    created_by                VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at                TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at                TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at                TIMESTAMPTZ
);

CREATE INDEX idx_blanks_task_id ON blanks (task_id);
CREATE INDEX idx_blanks_substation_id ON blanks (substation_id);
CREATE INDEX idx_blanks_status ON blanks (status);

ALTER TABLE tasks
    ADD CONSTRAINT fk_tasks_blank FOREIGN KEY (blank_id) REFERENCES blanks (id);

CREATE TABLE blank_operations (
    id               BIGSERIAL    PRIMARY KEY,
    blank_id         BIGINT       NOT NULL REFERENCES blanks (id),
    sequence_no      INTEGER      NOT NULL,
    operation_id     VARCHAR(64)  NOT NULL,
    type             VARCHAR(64)  NOT NULL,
    target_device_id VARCHAR(255) NOT NULL,
    grounding_id     VARCHAR(255),
    control_place    VARCHAR(16)
                     CHECK (control_place IS NULL OR control_place IN ('LOCAL', 'REMOTE')),
    source           VARCHAR(16)  NOT NULL CHECK (source IN ('AI', 'HUMAN')),
    note             VARCHAR(2000),
    executed         BOOLEAN      NOT NULL DEFAULT FALSE,
    executed_at      TIMESTAMPTZ,
    executed_by      VARCHAR(255),
    execution_comment VARCHAR(1000),
    created_by       VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at       TIMESTAMPTZ
);

CREATE INDEX idx_blank_operations_blank_id ON blank_operations (blank_id);
CREATE UNIQUE INDEX uq_blank_operations_active_id
    ON blank_operations (blank_id, operation_id)
    WHERE deleted_at IS NULL;

CREATE TABLE audit_events (
    id          BIGSERIAL    PRIMARY KEY,
    event_type  VARCHAR(64)  NOT NULL,
    entity_type VARCHAR(64)  NOT NULL,
    entity_id   BIGINT,
    actor       VARCHAR(255) NOT NULL,
    payload_json JSONB,
    occurred_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ
);

CREATE INDEX idx_audit_events_entity ON audit_events (entity_type, entity_id);
CREATE INDEX idx_audit_events_occurred_at ON audit_events (occurred_at);
