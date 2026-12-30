-- OpDraft: аудит-журнал — действие и снимки состояния до/после мутации (jsonb).
-- Существующие записи переносятся из payload_json в after_json.

ALTER TABLE audit_events RENAME COLUMN event_type TO action;

ALTER TABLE audit_events ADD COLUMN before_json JSONB;
ALTER TABLE audit_events ADD COLUMN after_json JSONB;

UPDATE audit_events
SET after_json = payload_json
WHERE payload_json IS NOT NULL;

ALTER TABLE audit_events DROP COLUMN payload_json;

CREATE INDEX idx_audit_events_action ON audit_events (action);
