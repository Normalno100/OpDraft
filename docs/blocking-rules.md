# Правила блокировки OpDraft (blocking_rules)

Правила блокировки — **данные**, а не разветвления в коде (AGENTS.md §4 п. 6).
Они хранятся в таблице `blocking_rules`, читаются загрузчиком API и передаются
в чистый детерминированный верификатор `core`:

```
PostgreSQL: blocking_rules
        │  BlockingRuleRepository
        ▼
api: BlockingRuleJsonParser (разбор predicate_json)
        │  BlockingRuleLoader.loadActiveRules()
        ▼
core: SwitchingVerifier.verify(snapshot, sequence, rules)
        │  BlockingRuleEngine (интерпретация предикатов)
        ▼
VerificationReport: BLOCKING_RULE_VIOLATION / MISSED_PREREQUISITE
```

Ядро не обращается к БД, JSON-парсер и загрузчик находятся в `api`;
`core` получает уже разобранные неизменяемые `BlockingRule`. Внутри
верификатора нет вызовов LLM, сети или системного времени.

## 1. Таблица `blocking_rules`

Миграция: `api/src/main/resources/db/migration/V2__blocking_rules.sql`.
Сид пилотной ПС: `R__seed_blocking_rules.sql` (идемпотентный upsert по `code`).

| Колонка | Тип | Обязательно | Назначение |
|---|---|---|---|
| `id` | `BIGSERIAL` | да | Суррогатный первичный ключ. |
| `code` | `VARCHAR(64)` | да | Стабильный идентификатор правила, он попадает в `ruleId` замечания. Уникален (`uq_blocking_rules_code`). |
| `description` | `TEXT` | да | Человекочитаемое описание нарушения для оператора. |
| `predicate_json` | `JSONB` | да | Декларативный предикат правила (см. §2). Должен быть JSON-объектом. |
| `severity` | `VARCHAR(16)` | да | `ERROR` или `WARNING`. |
| `normative_ref` | `VARCHAR(512)` | да | Ссылка на пункт инструкции/ПТБ для замечания. |
| `enabled` | `BOOLEAN` | да | `true` — правило загружается в верификатор; по умолчанию `true`. |
| `created_by`, `created_at`, `updated_at`, `deleted_at` | аудит | да/по конвенции | Аудит и soft-delete; физическое удаление строк запрещено. |

Загрузчик выбирает только активные строки (`deleted_at IS NULL AND enabled = true`)
в детерминированном порядке `code`.

## 2. Формат `predicate_json`

Версия формата — `schemaVersion: 1`. Неизвестные поля и неизвестные факты
отклоняются при разборе (fail-fast), чтобы опечатка в правиле не превращалась
в «молча неработающую» блокировку.

### 2.1 Корневой объект

```json
{
  "schemaVersion": 1,
  "mode": "FORBID",
  "operationTypes": ["DISCONNECT"],
  "condition": {
    "fact": "target.energized",
    "equals": true
  }
}
```

| Поле | Обязательно | Значение |
|---|---|---|
| `schemaVersion` | да | Только `1`. |
| `mode` | да | `FORBID` или `REQUIRE`. |
| `operationTypes` | нет | Массив значений `OperationType` (`CONNECT`, `DISCONNECT`, `GROUND`, `UNGROUND`, `CHECK_ABSENT_VOLTAGE`, `CHECK_LOCKOUT`, `HANG_SIGN`, `NOTIFY_DISPATCHER`, `CHECK_POSITION`). Пусто/отсутствует — правило применимо к любому типу операции. |
| `condition` | да | Объект-предикат (см. §2.2). |

Семантика режимов:

- **`FORBID`** — блокирующее правило. Если операция допускает тип из
  `operationTypes` и `condition` истинно до применения операции, формируется
  замечание `BLOCKING_RULE_VIOLATION`.
- **`REQUIRE`** — обязательная предпосылка. Если операция допускает тип из
  `operationTypes` и `condition` ложно до применения операции, формируется
  замечание `MISSED_PREREQUISITE`.

В обоих случаях в `VerificationIssue` переносятся `code` → `ruleId`,
`severity` и `normative_ref`. `description` подставляется в человекочитаемый
шаблон сообщения вместе с номером операции, именем аппарата и `normative_ref`
(см. `docs/verification-messages.md`).

### 2.2 Узлы предиката

Допустимы четыре вида узлов:

```json
{"all": [ <предикат>, ... ]}
{"any": [ <предикат>, ... ]}
{"not": <предикат>}
{"fact": "<имя факта>", "equals": <значение>}
{"fact": "<имя факта>", "in": [<значение>, ...]}
```

- `all` — истинно, если истинны все вложенные предикаты; массив непустой.
- `any` — истинно, если истинен хотя бы один вложенный предикат; массив непустой.
- `not` — отрицание вложенного предиката.
- Узел `fact` содержит ровно одно из полей `equals` или `in` и, при
  необходимости, параметры факта (например, `operationTypes`, `sameTarget`);
  остальные поля узла `fact` считаются параметрами.

Значения в `equals`/`in`/параметрах — строки, числа, булевы значения, `null`
или массивы скаляров.

### 2.3 Факты контекста

Факты вычисляются на состоянии **до применения текущей операции**.
Список предыдущих операций (`priorOperationExists`) содержит только операции,
механически применённые к модели-копии до текущей.

| Факт | Тип | Смысл |
|---|---|---|
| `target.id` | строка | Идентификатор целевого аппарата. |
| `target.name` | строка | Наименование аппарата. |
| `target.type` | строка | Тип аппарата: `BREAKER`, `DISCONNECTOR`, `GROUNDING_SWITCH`, `PORTABLE_GROUNDING`. |
| `target.state` | строка | Положение аппарата: `OPEN`, `CLOSED`, `UNKNOWN`. |
| `target.energized` | boolean | Аппарат связан хотя бы с одним проводником, достижимым от активного источника через замкнутые последовательные аппараты. |
| `target.hasAppliedGrounding` | boolean | У целевого аппарата есть наложенное заземление (`applied = true`). |
| `operation.type` | строка | Тип текущей операции из `OperationType`. |
| `grounding.id` | строка/null | Идентификатор заземления из операции, если оно найдено в модели. |
| `grounding.type` | строка/null | `BUILT_IN` или `PORTABLE`. |
| `grounding.applied` | boolean/null | Текущий признак наложенности заземления. |
| `priorOperationExists` | boolean | Есть ли ранее применённая операция с типом из параметра `operationTypes` (пусто — любой тип). Параметр `sameTarget` (`true`/`false`, по умолчанию `false`) требует совпадения целевого аппарата. |

Пример факта с параметрами:

```json
{
  "fact": "priorOperationExists",
  "operationTypes": ["CHECK_ABSENT_VOLTAGE"],
  "sameTarget": true,
  "equals": true
}
```

## 3. Правила пилотной ПС

| Код | Режим | severity | Описание | Условие |
|---|---|---|---|---|
| `PILOT-BR-001` | `FORBID` | `ERROR` | Включение заземляющего ножа (ЗН) под напряжением запрещено | `CONNECT` + `target.type = GROUNDING_SWITCH` + `target.energized = true` |
| `PILOT-BR-002` | `FORBID` | `ERROR` | Отключение разъединителя под нагрузкой запрещено | `DISCONNECT` + `target.type = DISCONNECTOR` + `target.energized = true` |
| `PILOT-BR-003` | `FORBID` | `ERROR` | Включение аппарата с наложенным заземлением запрещено | `CONNECT` + `target.hasAppliedGrounding = true` |
| `PILOT-BR-004` | `FORBID` | `ERROR` | Снятие заземления с аппарата под напряжением запрещено | `UNGROUND` + `target.energized = true` |
| `PILOT-BR-005` | `FORBID` | `ERROR` | Коммутация аппарата с неопределённым положением (UNKNOWN) запрещена | `CONNECT`/`DISCONNECT` + `target.state = UNKNOWN` |
| `PILOT-PR-001` | `REQUIRE` | `ERROR` | Перед наложением заземления необходимо проверить отсутствие напряжения на том же аппарате | Для `GROUND` должна существовать ранее применённая `CHECK_ABSENT_VOLTAGE` с тем же `targetDeviceId` |

Полные тексты предикатов находятся в `R__seed_blocking_rules.sql`.

## 4. Взаимодействие с встроенными замечаниями

`SwitchingVerifier.verify(snapshot, sequence)` (без правил) проверяет
структурные инварианты и первые пять типов замечаний (`ENERGIZED_GROUNDING`,
`LOAD_BREAK`, `UNKNOWN_DEVICE`, `ORPHAN_GROUNDING`, `ORDER_VIOLATION`).
Перегрузка `verify(snapshot, sequence, rules)` дополнительно применяет
декларативные правила и формирует `BLOCKING_RULE_VIOLATION` /
`MISSED_PREREQUISITE`. Механически неприменимые операции (неизвестный аппарат,
чужое заземление, недоступное место управления, повторное состояние) не
изменяют модель и не проверяются декларативными правилами.

Правила не заменяют проверку `UNKNOWN_DEVICE`/`ORPHAN_GROUNDING`: такие
операции отбрасываются до вычисления предикатов, потому что у них нет
корректного целевого контекста.
