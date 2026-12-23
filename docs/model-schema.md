# Формат файла сида структуры подстанции

Файл сида описывает структуру одной подстанции (справочные таблицы
`substations`, `bays`, `devices`, `device_aliases`, `groundings`) для
пилотной ПС типовой схемы: **мостик** (`BRIDGE`) или **две секции 6–10 кВ**
(`TWO_SECTIONS`).

Поддерживаются форматы **JSON** и **YAML** (расширения `.json`, `.yaml`,
`.yml`). Эталонный файл пилотной ПС:
`api/src/main/resources/seeds/pilot-substation.yaml`.

## 1. Общая структура

```yaml
schemaVersion: 1          # обязателен, поддерживается только 1
substation:               # обязателен
  name: "ПС-10 «Пилотная»"
  voltageKv: 10.0
  description: "Пилотная подстанция: две секции шин 6–10 кВ"
  scheme: TWO_SECTIONS
bays:                     # обязателен, минимум одно присоединение
  - name: "Секция 1 шин 10 кВ"
    voltageKv: 10.0
    devices:
      - name: "Ввод 1"
        type: BREAKER
        state: CLOSED
        controlPlaces: [LOCAL, REMOTE]
        aliases:
          - alias: "Q1"
            source: MANUAL
        groundings:
          - name: "ЗН-1"
            type: BUILT_IN
```

Тот же пример в JSON:

```json
{
  "schemaVersion": 1,
  "substation": {
    "name": "ПС-10 «Пилотная»",
    "voltageKv": 10.0,
    "description": "Пилотная подстанция: две секции шин 6–10 кВ",
    "scheme": "TWO_SECTIONS"
  },
  "bays": [
    {
      "name": "Секция 1 шин 10 кВ",
      "voltageKv": 10.0,
      "devices": [
        {
          "name": "Ввод 1",
          "type": "BREAKER",
          "state": "CLOSED",
          "controlPlaces": ["LOCAL", "REMOTE"],
          "aliases": [
            {"alias": "Q1", "source": "MANUAL"}
          ],
          "groundings": [
            {"name": "ЗН-1", "type": "BUILT_IN"}
          ]
        }
      ]
    }
  ]
}
```

## 2. Поля

### 2.1 Корень (`SubstationSeed`)

| Поле | Тип | Обязательно | Описание |
|---|---|---|---|
| `schemaVersion` | integer | да | Версия формата. Допустимо только `1`. |
| `substation` | object | да | Параметры подстанции. |
| `bays` | array | да | Непустой список присоединений/секций. |

### 2.2 `substation`

| Поле | Тип | Обязательно | Описание |
|---|---|---|---|
| `name` | string (≤ 255) | да | Наименование подстанции; естественный ключ. |
| `voltageKv` | number ≥ 0 | нет | Класс напряжения, кВ. |
| `description` | string (≤ 4000) | нет | Произвольное описание. |
| `scheme` | enum | нет | `BRIDGE` (мостик) или `TWO_SECTIONS` (две секции 6–10 кВ). |

### 2.3 Элемент `bays[]`

| Поле | Тип | Обязательно | Описание |
|---|---|---|---|
| `name` | string (≤ 255) | да | Наименование присоединения/секции; уникально в пределах подстанции. |
| `voltageKv` | number ≥ 0 | нет | Класс напряжения присоединения, кВ. |
| `devices` | array | нет | Аппараты присоединения. |

### 2.4 Элемент `bays[].devices[]`

| Поле | Тип | Обязательно | Описание |
|---|---|---|---|
| `name` | string (≤ 255) | да | Наименование аппарата; уникально в пределах подстанции. |
| `type` | string (≤ 64) | да | Тип аппарата: `BREAKER`, `DISCONNECTOR`, `GROUNDING_SWITCH`, `PORTABLE_GROUNDING` и т. п. |
| `state` | string (≤ 64) | нет | Начальное состояние; по умолчанию `UNKNOWN`. |
| `controlPlaces` | array of string (≤ 64) | нет | Места управления, например `LOCAL`, `REMOTE`; по умолчанию `[]`. |
| `aliases` | array | нет | Синонимы наименования аппарата. |
| `groundings` | array | нет | Заземления аппарата. |

### 2.5 `aliases[]`

| Поле | Тип | Обязательно | Описание |
|---|---|---|---|
| `alias` | string (≤ 255) | да | Исходный синоним; уникален у аппарата. |
| `source` | enum | нет | `MANUAL` (по умолчанию) или `AUTO`. |

`normalized_alias` вычисляется загрузчиком: обрезка пробелов, нижний
регистр, замена `ё` → `е`, схлопывание повторных пробелов.

### 2.6 `groundings[]`

| Поле | Тип | Обязательно | Описание |
|---|---|---|---|
| `name` | string (≤ 255) | да | Наименование заземления. |
| `type` | enum | да | `BUILT_IN` (стационарное/шиное) или `PORTABLE` (переносное). |

## 3. Валидация

Загрузчик (`SubstationSeedParser`) проверяет:

- JSON/YAML-синтаксис и типы (ошибка содержит строку и столбец);
- отсутствие неизвестных полей (fail-on-unknown-properties);
- обязательные поля и ограничения длины/диапазонов;
- `schemaVersion = 1`;
- уникальность `bays[].name` в пределах подстанции;
- уникальность `bays[].devices[].name` в пределах подстанции;
- уникальность `aliases[].alias` у аппарата;
- уникальность пары `(name, type)` у `groundings[]` аппарата;
- допустимые значения enum (`scheme`, `source`, `type`).

Все нарушения собираются в одно исключение `SeedValidationException`;
сообщение содержит путь до поля, например:
`bays[1].devices[0].name: дубликат наименования аппарата 'Ввод 1' в пределах подстанции`.
Загрузка не начинается, пока файл не прошёл валидацию.

## 4. Идемпотентность

Повторная загрузка того же файла не создаёт дублей. Записи сопоставляются
по естественным ключам:

- подстанция — `substations.name`;
- присоединение — `(substation_id, bays.name)`;
- аппарат — `(bay_id, devices.name)`;
- синоним — `(device_id, device_aliases.alias)`;
- заземление — `(device_id, groundings.name, groundings.type)`.

Существующие записи обновляются только при изменении полей; неизменившиеся
не перезаписываются. Удаление записей не выполняется (только soft-delete
в соответствии с аудит-политикой).

## 5. Загрузка при старте

Загрузчик `PilotSubstationSeedRunner` запускается после применения
Flyway-миграций и загружает файл, заданный свойствами:

```yaml
opdraft:
  seed:
    enabled: true
    location: classpath:seeds/pilot-substation.yaml
```

Для отключения автозагрузки: `opdraft.seed.enabled=false`.
