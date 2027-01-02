-- OpDraft (задача 7.4): детализация результата детерминированных guardrails
-- черновика ИИ-контура для отображения в UI и аудите.

ALTER TABLE blanks
    ADD COLUMN guardrail_result_json JSONB
        CHECK (guardrail_result_json IS NULL OR jsonb_typeof(guardrail_result_json) = 'object');
