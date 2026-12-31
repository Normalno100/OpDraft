-- OpDraft (задача 6.5): история проверок верификатора для страницы согласования.

CREATE TABLE blank_verification_history (
    id          BIGSERIAL    PRIMARY KEY,
    blank_id    BIGINT       NOT NULL REFERENCES blanks (id),
    report_json JSONB        NOT NULL CHECK (jsonb_typeof(report_json) = 'object'),
    verified_by VARCHAR(255) NOT NULL,
    verified_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ
);

CREATE INDEX idx_blank_verification_history_blank_id
    ON blank_verification_history (blank_id, verified_at);
