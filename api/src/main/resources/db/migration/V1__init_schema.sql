-- OpDraft: справочники модели сети (ТЗ 04, раздел 6).
-- Конвенции: каждая таблица содержит created_by/created_at/updated_at и
-- soft-delete через deleted_at; жёсткие удаления строк запрещены (аудит).

CREATE TABLE substations (
    id          BIGSERIAL    PRIMARY KEY,
    name        VARCHAR(255) NOT NULL,
    voltage_kv  NUMERIC(6, 1),
    description TEXT,
    created_by  VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at  TIMESTAMPTZ
);

CREATE INDEX idx_substations_name ON substations (name);

CREATE TABLE bays (
    id            BIGSERIAL    PRIMARY KEY,
    substation_id BIGINT       NOT NULL REFERENCES substations (id),
    name          VARCHAR(255) NOT NULL,
    voltage_kv    NUMERIC(6, 1),
    created_by    VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at    TIMESTAMPTZ
);

CREATE INDEX idx_bays_substation_id ON bays (substation_id);
CREATE INDEX idx_bays_name ON bays (name);

CREATE TABLE devices (
    id             BIGSERIAL    PRIMARY KEY,
    bay_id         BIGINT       NOT NULL REFERENCES bays (id),
    name           VARCHAR(255) NOT NULL,
    type           VARCHAR(64)  NOT NULL,
    state          VARCHAR(64)  NOT NULL DEFAULT 'UNKNOWN',
    control_places JSONB        NOT NULL DEFAULT '[]'::jsonb,
    created_by     VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at     TIMESTAMPTZ
);

CREATE INDEX idx_devices_bay_id ON devices (bay_id);
CREATE INDEX idx_devices_name ON devices (name);

CREATE TABLE device_aliases (
    id              BIGSERIAL    PRIMARY KEY,
    device_id       BIGINT       NOT NULL REFERENCES devices (id),
    alias           VARCHAR(255) NOT NULL,
    normalized_alias VARCHAR(255) NOT NULL,
    source          VARCHAR(16)  NOT NULL DEFAULT 'MANUAL'
                    CHECK (source IN ('MANUAL', 'AUTO')),
    created_by      VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at      TIMESTAMPTZ
);

CREATE INDEX idx_device_aliases_device_id ON device_aliases (device_id);
CREATE INDEX idx_device_aliases_alias ON device_aliases (alias);
CREATE INDEX idx_device_aliases_normalized_alias ON device_aliases (normalized_alias);

CREATE TABLE groundings (
    id         BIGSERIAL    PRIMARY KEY,
    device_id  BIGINT       NOT NULL REFERENCES devices (id),
    name       VARCHAR(255) NOT NULL,
    type       VARCHAR(16)  NOT NULL
               CHECK (type IN ('BUILT_IN', 'PORTABLE')),
    created_by VARCHAR(255) NOT NULL DEFAULT 'system',
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ
);

CREATE INDEX idx_groundings_device_id ON groundings (device_id);
CREATE INDEX idx_groundings_name ON groundings (name);
