-- OpDraft (задача 6.3): поля редактора бланка — группа операций и состояние аппарата.

ALTER TABLE blank_operations
    ADD COLUMN group_name VARCHAR(255),
    ADD COLUMN target_state VARCHAR(16)
        CHECK (target_state IS NULL OR target_state IN ('OPEN', 'CLOSED', 'UNKNOWN'));
