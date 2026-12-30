-- OpDraft (задача 5.2): версионирование бланка (optimistic lock),
-- jsonb-представление операции по контракту Operation и журнал
-- изменений статусов бланка.

ALTER TABLE blanks
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE blank_operations
    ADD COLUMN operation_json JSONB;

UPDATE blank_operations
SET operation_json = jsonb_build_object(
        'id', operation_id,
        'type', type,
        'targetDeviceId', target_device_id,
        'groundingId', grounding_id,
        'controlPlace', control_place);

ALTER TABLE blank_operations
    ALTER COLUMN operation_json SET NOT NULL;

CREATE TABLE blank_status_history (
    id          BIGSERIAL    PRIMARY KEY,
    blank_id    BIGINT       NOT NULL REFERENCES blanks (id),
    from_status VARCHAR(32),
    to_status   VARCHAR(32)  NOT NULL,
    transition  VARCHAR(64)  NOT NULL,
    comment     TEXT,
    changed_by  VARCHAR(255) NOT NULL,
    changed_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ
);

CREATE INDEX idx_blank_status_history_blank_id
    ON blank_status_history (blank_id, changed_at);
