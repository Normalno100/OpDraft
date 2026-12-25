-- OpDraft: сид правил блокировки пилотной ПС (минимум 5 правил, ТЗ 04 §3, §6).
-- Повторно исполняемая миграция: строки сопоставляются по естественному ключу code.
-- Формат predicate_json описан в docs/blocking-rules.md.

INSERT INTO blocking_rules (code, description, predicate_json, severity, normative_ref, created_by)
VALUES (
    'PILOT-BR-001',
    'Включение заземляющего ножа (ЗН) под напряжением запрещено',
    $json$
    {
      "schemaVersion": 1,
      "mode": "FORBID",
      "operationTypes": ["CONNECT"],
      "condition": {
        "all": [
          {"fact": "target.type", "equals": "GROUNDING_SWITCH"},
          {"fact": "target.energized", "equals": true}
        ]
      }
    }$json$::jsonb,
    'ERROR',
    'ПОТЭЭ, приказ Минтруда России № 903н, п. 6.2 — заземление токоведущих частей под напряжением запрещено',
    'seed-loader'
)
ON CONFLICT (code) DO UPDATE SET
    description = EXCLUDED.description,
    predicate_json = EXCLUDED.predicate_json,
    severity = EXCLUDED.severity,
    normative_ref = EXCLUDED.normative_ref,
    enabled = EXCLUDED.enabled,
    updated_at = now();

INSERT INTO blocking_rules (code, description, predicate_json, severity, normative_ref, created_by)
VALUES (
    'PILOT-BR-002',
    'Отключение разъединителя под нагрузкой запрещено',
    $json$
    {
      "schemaVersion": 1,
      "mode": "FORBID",
      "operationTypes": ["DISCONNECT"],
      "condition": {
        "all": [
          {"fact": "target.type", "equals": "DISCONNECTOR"},
          {"fact": "target.energized", "equals": true}
        ]
      }
    }$json$::jsonb,
    'ERROR',
    'ПТЭЭП, приказ Минэнерго России № 811, п. 2.2.6 — разъединители не предназначены для отключения тока нагрузки',
    'seed-loader'
)
ON CONFLICT (code) DO UPDATE SET
    description = EXCLUDED.description,
    predicate_json = EXCLUDED.predicate_json,
    severity = EXCLUDED.severity,
    normative_ref = EXCLUDED.normative_ref,
    enabled = EXCLUDED.enabled,
    updated_at = now();

INSERT INTO blocking_rules (code, description, predicate_json, severity, normative_ref, created_by)
VALUES (
    'PILOT-BR-003',
    'Включение аппарата с наложенным заземлением запрещено',
    $json$
    {
      "schemaVersion": 1,
      "mode": "FORBID",
      "operationTypes": ["CONNECT"],
      "condition": {
        "fact": "target.hasAppliedGrounding",
        "equals": true
      }
    }$json$::jsonb,
    'ERROR',
    'ПОТЭЭ, приказ Минтруда России № 903н, п. 6.1 — установленный порядок выполнения переключений',
    'seed-loader'
)
ON CONFLICT (code) DO UPDATE SET
    description = EXCLUDED.description,
    predicate_json = EXCLUDED.predicate_json,
    severity = EXCLUDED.severity,
    normative_ref = EXCLUDED.normative_ref,
    enabled = EXCLUDED.enabled,
    updated_at = now();

INSERT INTO blocking_rules (code, description, predicate_json, severity, normative_ref, created_by)
VALUES (
    'PILOT-BR-004',
    'Снятие заземления с аппарата под напряжением запрещено',
    $json$
    {
      "schemaVersion": 1,
      "mode": "FORBID",
      "operationTypes": ["UNGROUND"],
      "condition": {
        "fact": "target.energized",
        "equals": true
      }
    }$json$::jsonb,
    'ERROR',
    'ПОТЭЭ, приказ Минтруда России № 903н, п. 6.2 — операции с заземлением под напряжением запрещены',
    'seed-loader'
)
ON CONFLICT (code) DO UPDATE SET
    description = EXCLUDED.description,
    predicate_json = EXCLUDED.predicate_json,
    severity = EXCLUDED.severity,
    normative_ref = EXCLUDED.normative_ref,
    enabled = EXCLUDED.enabled,
    updated_at = now();

INSERT INTO blocking_rules (code, description, predicate_json, severity, normative_ref, created_by)
VALUES (
    'PILOT-BR-005',
    'Коммутация аппарата с неопределённым положением (UNKNOWN) запрещена',
    $json$
    {
      "schemaVersion": 1,
      "mode": "FORBID",
      "operationTypes": ["CONNECT", "DISCONNECT"],
      "condition": {
        "fact": "target.state",
        "equals": "UNKNOWN"
      }
    }$json$::jsonb,
    'ERROR',
    'Регламент верификации OpDraft, §3 — положение аппарата должно быть определено до коммутации',
    'seed-loader'
)
ON CONFLICT (code) DO UPDATE SET
    description = EXCLUDED.description,
    predicate_json = EXCLUDED.predicate_json,
    severity = EXCLUDED.severity,
    normative_ref = EXCLUDED.normative_ref,
    enabled = EXCLUDED.enabled,
    updated_at = now();

INSERT INTO blocking_rules (code, description, predicate_json, severity, normative_ref, created_by)
VALUES (
    'PILOT-PR-001',
    'Перед наложением заземления необходимо проверить отсутствие напряжения на том же аппарате',
    $json$
    {
      "schemaVersion": 1,
      "mode": "REQUIRE",
      "operationTypes": ["GROUND"],
      "condition": {
        "fact": "priorOperationExists",
        "operationTypes": ["CHECK_ABSENT_VOLTAGE"],
        "sameTarget": true,
        "equals": true
      }
    }$json$::jsonb,
    'ERROR',
    'ПОТЭЭ, приказ Минтруда России № 903н, п. 6.2 — перед наложением заземления проверяется отсутствие напряжения',
    'seed-loader'
)
ON CONFLICT (code) DO UPDATE SET
    description = EXCLUDED.description,
    predicate_json = EXCLUDED.predicate_json,
    severity = EXCLUDED.severity,
    normative_ref = EXCLUDED.normative_ref,
    enabled = EXCLUDED.enabled,
    updated_at = now();
