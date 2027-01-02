# ИИ-инфраструктура OpDraft: vLLM на GPU-сервере

Документ описывает развёртывание LLM-инференса для ИИ-контура OpDraft
(задача 7.1, ТЗ ML-инженер §2). Инференс — отдельный сервис `vllm` в
`docker-compose.yml` (профиль `ai`), предоставляющий OpenAI-compatible API,
guided decoding по JSON-схеме контракта операций, health-check и метрики
Prometheus.

## 1. Границы контура

- LLM используется **только** в `ai-client` и только для генерации черновика
  операций внутри JSON-контракта `SwitchingBlankDraft`.
- `core` (верификатор, модель сети) не обращается к vLLM; guardrails
  (валидация схемы, резолвинг через нормализатор, обязательные операции, порог
  уверенности) остаются детерминированными в Java-ядре.
- Backend не зависит от доступности vLLM: при недоступности инференса ручной
  сценарий (редактор → верификация → ЭП) продолжает работать. Backend логирует
  вызовы LLM (вход/выход, время, пользователь) в аудит; vLLM в аудитовую БД не
  пишет.
- vLLM не имеет доступа к БД, Keycloak и SCADA; сервис доступен только в сети
  `opdraft` и на выделенном порту GPU-сервера.

## 2. Состав поставки

| Файл | Назначение |
|---|---|
| `docker-compose.yml` | Сервис `vllm` (профиль `ai`): GPU reservation, health-check, порт, volume кэша модели и схем. |
| `docs/contract/switching-blank-draft.schema.json` | Единственный артефакт JSON-контракта (JSON Schema draft-07) ответа LLM `SwitchingBlankDraft`: используется backend, vLLM guided decoding и CI-проверкой синхронности. |
| `.env.example` | Переменные окружения vLLM (несекретные значения по умолчанию). |
| `docs/ai-infra.md` | Этот документ: модель, параметры, лимиты, API-контракт, эксплуатация. |

## 3. Модель и требования к GPU

Базовая конфигурация пилота:

| Параметр | Значение |
|---|---|
| Модель по умолчанию | `Qwen/Qwen2.5-14B-Instruct-AWQ` (открытая, Apache 2.0, русский язык, контекст до 32K) |
| Образ vLLM | `vllm/vllm-openai:v0.8.5` (закреплён в `VLLM_IMAGE_TAG`) |
| Имя модели в API | `opdraft-llm` (`VLLM_SERVED_MODEL_NAME`) |
| Guided decoding | `xgrammar` (`VLLM_GUIDED_DECODING_BACKEND`) |
| Минимальная GPU | NVIDIA, 24 ГБ VRAM (AWQ-квантование, при `VLLM_MAX_MODEL_LEN=16384` и 10 параллельных запросах рекомендуется 32–48 ГБ) |
| Для bf16-варианта 14B | 40 ГБ VRAM и больше (или `VLLM_TENSOR_PARALLEL_SIZE=2` на двух GPU) |
| ПО GPU-сервера | NVIDIA driver, NVIDIA Container Toolkit, Docker Engine + Compose v2 |

Выбор конкретной модели и квантования — по результатам бенчмарка на корпусе
заказчика (ТЗ ML-инженер §2, §9). Модель задаётся переменной `VLLM_MODEL`;
альтернативы для сравнения: `Qwen/Qwen2.5-7B-Instruct` (меньше VRAM, ниже
качество), `Qwen/Qwen2.5-14B-Instruct` (bf16), `Qwen/Qwen2.5-32B-Instruct-AWQ`
(нужно больше VRAM), Llama-класс или отечественная адаптация. Для закрытого
контура модель можно предварительно скачать в volume кэша Hugging Face и
запустить с `HF_HUB_OFFLINE=1`.

## 4. Запуск и проверка

```bash
# 1. Подготовить окружение (не коммитить .env)
cp .env.example .env

# 2. Запустить только инференс (профиль ai не стартует при обычном docker compose up)
docker compose --profile ai up -d vllm

# 3. Проверить состояние контейнера и health-check
docker compose --profile ai ps
curl -fsS http://localhost:8001/health

# 4. Проверить OpenAI-compatible endpoint и список моделей
curl -fsS http://localhost:8001/v1/models

# 5. Метрики Prometheus
curl -fsS http://localhost:8001/metrics | grep '^vllm:'

# 6. Логи загрузки модели
docker compose --profile ai logs -f vllm
```

Внутри compose-сети сервис доступен как `http://vllm:8000/v1`; снаружи (с
хоста/из контура backend) — `http://<gpu-host>:8001/v1` (порт задаётся
`VLLM_PORT`). `GET /health` возвращает `200`, когда модель загружена и сервер
готов принимать запросы. Первая загрузка модели может занимать несколько минут;
`start_period` health-check — 180 с.

Для GPU-сервера без остальных сервисов OpDraft достаточно скопировать
`docker-compose.yml`, каталог `docs/contract/` и `.env` (либо запускать профиль
`ai` из общего compose — остальные сервисы при этом не поднимаются).

## 5. API-контракт для бэкендера

Backend обращается к vLLM только из модуля `ai-client` по OpenAI-compatible
API:

| Параметр | Значение |
|---|---|
| Base URL (в Docker-сети) | `http://vllm:8000/v1` |
| Base URL (снаружи) | `http://<gpu-host>:<VLLM_PORT, по умолчанию 8001>/v1` |
| Модель | `opdraft-llm` (`VLLM_SERVED_MODEL_NAME`) |
| Эндпоинт генерации | `POST /v1/chat/completions` |
| Аутентификация | `Authorization: Bearer <VLLM_API_KEY>`, если `VLLM_API_KEY` задан в `.env` |
| Health | `GET http://<host>:8001/health` (вне `/v1`) |
| Метрики | `GET http://<host>:8001/metrics` (Prometheus, вне `/v1`) |

Рекомендуемые параметры запроса:

- `model`: `opdraft-llm`;
- `temperature`: `0.1` (детерминированность черновика), `top_p`: `0.95`;
- `max_tokens`: не более `4096`;
- `response_format`: `{"type": "json_schema", "json_schema": {"name": "switching_blank_draft", "strict": true, "schema": <схема>}}`;
- таймаут клиента: 60 с (ТЗ бэкенд §7), целевое время ответа для черновика
  ~50 операций — не более 30 с (ТЗ ML §2); ретраи генерации не выполняются;
- при ошибке/таймауте vLLM backend возвращает управляемый отказ ИИ-контура и
  не блокирует ручной режим.

Настройки подключения backend (`application.yml`, секция `opdraft.ai`):
`OPDRAFT_AI_AVAILABLE` (включает ИИ-контур; `false` — ручной режим),
`VLLM_BASE_URL` (по умолчанию `http://localhost:8001/v1`), `VLLM_SERVED_MODEL_NAME`,
`VLLM_API_KEY` (только через окружение), `VLLM_CLIENT_TIMEOUT` (по умолчанию `60s`,
без ретраев), `VLLM_CLIENT_CONNECT_TIMEOUT`. Circuit breaker Resilience4j
(`aiInference`) размыкается при доле ошибок выше порога и отображается в
`GET /config` (`aiAvailable=false`, `manualMode=true`).

Схема для `response_format` берётся из
`docs/contract/switching-blank-draft.schema.json` (каталог `docs/contract/`
смонтирован в контейнер read-only: `/schemas/switching-blank-draft.schema.json`).
Тот же файл копируется Maven-ресурсами в classpath `ai-client`
(`contract/switching-blank-draft.schema.json`), откуда его читает backend для
guided decoding и guardrails-валидации; синхронность Java-модели, схемы и
настройки vLLM проверяется тестом `SwitchingBlankDraftContractTest` в CI
(`contract-sync`). Пример структурированного запроса:

```bash
jq -n --slurpfile schema docs/contract/switching-blank-draft.schema.json '{
  model: "opdraft-llm",
  temperature: 0.1,
  top_p: 0.95,
  max_tokens: 4096,
  messages: [
    {
      role: "system",
      content: "Сформируй черновик бланка переключений строго по JSON-схеме. Не придумывай идентификаторы оборудования; при неуверенности заполни ambiguous_entities и confidence."
    },
    {
      role: "user",
      content: "Контекст ПС, фрагменты нормативки, few-shot примеры и текст задачи оператора."
    }
  ],
  response_format: {
    type: "json_schema",
    json_schema: {
      name: "switching_blank_draft",
      strict: true,
      schema: $schema[0]
    }
  }
}' | curl -fsS http://localhost:8001/v1/chat/completions \
  -H "Content-Type: application/json" \
  -d @-
```

Если используется аутентификация, добавить заголовок
`Authorization: Bearer $VLLM_API_KEY`.

### Контракт `SwitchingBlankDraft`

Схема задаёт строгий JSON (`additionalProperties: false`) со всеми обязательными
полями:

- `operations` — массив от 1 до 100 операций (типовой размер — до 50):
  - `id` — уникальный идентификатор операции в черновике (1–64 символа);
  - `type` — `OperationType`: `DISCONNECT`, `CONNECT`, `GROUND`, `UNGROUND`,
    `CHECK_ABSENT_VOLTAGE`, `CHECK_LOCKOUT`, `HANG_SIGN`, `NOTIFY_DISPATCHER`,
    `CHECK_POSITION`;
  - `targetDeviceId` — наименование аппарата/узла из контекста (не угаданный
    ID; резолвинг — в нормализаторе Java-ядра);
  - `groundingId` — строка или `null`; обязателен для `GROUND`/`UNGROUND`
    (проверяется guardrails);
  - `controlPlace` — `LOCAL`, `REMOTE` или `null`;
  - `groupName` — строка или `null`;
  - `state` — `OPEN`, `CLOSED`, `UNKNOWN` или `null`;
  - `source` — всегда `AI` (правки человека проставляет редактор);
  - `note` — строка или `null`;
  - `confidence` — уверенность в операции от 0 до 1;
- `confidence` — общая уверенность в черновике от 0 до 1;
- `ambiguous_entities` — массив объектов `{text, operationId, reason}` для
  неоднозначных/неуверенных сущностей (модель обязана перечислить их вместо
  угадывания ID).

Guided decoding гарантирует синтаксическую валидность JSON и допустимость
значений enum/границ, но **не заменяет guardrails**: после ответа модели
`ai-client` валидирует схему с `fail-on-unknown-properties`, резолвит сущности
через нормализатор, проверяет `groundingId` для `GROUND`/`UNGROUND`, обязательные
операции, допустимость `controlPlace` и порог уверенности. Ни один ответ LLM не
передаётся в верификатор напрямую и не меняет модель сети.

## 6. Параметры и лимиты

Переменные окружения (значения по умолчанию заданы в `docker-compose.yml`):

| Переменная | По умолчанию | Назначение / лимит |
|---|---|---|
| `VLLM_IMAGE_TAG` | `v0.8.5` | Тег образа `vllm/vllm-openai`; менять только после проверки совместимости флагов. |
| `VLLM_MODEL` | `Qwen/Qwen2.5-14B-Instruct-AWQ` | Модель Hugging Face или локальный путь в контейнере. |
| `VLLM_SERVED_MODEL_NAME` | `opdraft-llm` | Имя модели в OpenAI API (`model` в запросе). |
| `VLLM_PORT` | `8001` | Порт на хосте (внутри контейнера — 8000). |
| `VLLM_MAX_MODEL_LEN` | `16384` | Лимит суммарного контекста (промпт + RAG + few-shot + ответ); больше — требует больше VRAM. |
| `VLLM_GPU_MEMORY_UTILIZATION` | `0.90` | Доля VRAM под веса и KV-кэш vLLM. |
| `VLLM_TENSOR_PARALLEL_SIZE` | `1` | Число GPU для tensor parallelism. |
| `VLLM_MAX_NUM_SEQS` | `10` | Не более 10 одновременно генерируемых последовательностей (требование нагрузочного теста: 10 параллельных запросов). |
| `VLLM_GUIDED_DECODING_BACKEND` | `xgrammar` | Бэкенд structured output (альтернатива — `outlines`). |
| `VLLM_DTYPE` | `auto` | Тип вычислений; `auto` выбирает bf16/AWQ по модели и GPU. |
| `VLLM_API_KEY` | не задан | Если задан — обязателен `Authorization: Bearer` для `/v1/*`; хранить только в `.env`. |
| `HF_TOKEN` | не задан | Токен Hugging Face только при необходимости (для Qwen не требуется). |

Лимиты контура:

- контекст запроса — до 16384 токенов (включая системный промпт, RAG-фрагменты,
  3–5 few-shot примеров и ответ);
- ответ — до 4096 токенов, черновик — до 100 операций (типовой — ~50);
- параллельность — до 10 генераций, сверх лимита запросы ожидают в очереди
  (`vllm:num_requests_waiting`), таймаут клиента 60 с;
- целевое время ответа — p95 ≤ 30 с для черновика ~50 операций (приёмка ТЗ ML
  §9.1: нагрузочный тест 10 параллельных запросов);
- `VLLM_MAX_MODEL_LEN` увеличивать только вместе с GPU-памятью; при нехватке
  VRAM vLLM завершит старт с ошибкой распределения KV-кэша;
- при превышении контекста vLLM вернёт ошибку 400 — backend должен вернуть
  управляемую ошибку ИИ-контура, не блокируя ручной режим.

## 7. Health-check и метрики

- Контейнерный health-check (`docker-compose.yml`) опрашивает
  `http://127.0.0.1:8000/health` через `python3` каждые 15 с (таймаут 10 с,
  10 попыток, `start_period: 180s`). Статус — `healthy` в `docker compose ps`.
- `GET /health` — liveness/readiness vLLM (200 при готовности модели).
- `GET /v1/models` — проверка OpenAI-compatible API и имени `opdraft-llm`.
- `GET /metrics` — Prometheus-метрики vLLM, в том числе:
  - `vllm:num_requests_running`, `vllm:num_requests_waiting` — нагрузка и очередь;
  - `vllm:e2e_request_latency_seconds`, `vllm:time_to_first_token_seconds` —
    задержки (цель p95 e2e ≤ 30 с);
  - `vllm:request_success_total`, `vllm:request_prompt_tokens`,
    `vllm:request_generation_tokens`, `vllm:prompt_tokens_total`,
    `vllm:generation_tokens_total` — объём и результат запросов;
  - `vllm:gpu_cache_usage_perc` — использование KV-кэша GPU;
  - `vllm:request_queue_time_seconds`, `vllm:request_prefill_time_seconds`,
    `vllm:request_decode_time_seconds` — разложение задержки по фазам.

Рекомендуемые сигналы для мониторинга/алертов: `health` не `healthy` > 1 мин;
`vllm:num_requests_waiting > 0` устойчиво; p95 `e2e_request_latency_seconds > 30`
на нагрузочном профиле; `gpu_cache_usage_perc` близко к 1; рост
`request_success_total{finished_reason="length"}` (ответы обрезаны лимитом
токенов).

## 8. Безопасность и эксплуатация

- Порт `VLLM_PORT` публиковать только во внутренней сети/за VPN; наружу
  выставлять через reverse proxy с TLS и аутентификацией. В пилоте доступ
  backend → vLLM ограничен сетью `opdraft`.
- `VLLM_API_KEY` и `HF_TOKEN` — только в переменных окружения/`.env` (файл в
  `.gitignore`); в `docker-compose.yml`, `docs/` и логи секреты не попадают.
- В vLLM отключено логирование тел запросов (`--disable-log-requests`), чтобы
  фрагменты модели сети и задач не оседали в логах контейнера; аудит вызовов
  LLM ведёт Java-backend (БД + SIEM) согласно AGENTS.md §3.3.
- Кэш модели хранится в volume `opdraft_vllm_hf_cache`; при обновлении модели
  или тега образа выполнять проверку на тестовом стенде и фиксировать версию в
  `docs/ai-infra.md`/`.env` (воспроизводимость).
- Для изолированного контура: скачать модель заранее, запускать с
  `HF_HUB_OFFLINE=1` (переменная прокидывается в контейнер) и использовать
  локальный путь в `VLLM_MODEL`.
- Деградация: недоступность `vllm` не должна влиять на `/actuator/health`
  backend и ручной сценарий; health ИИ-контура проверяется отдельно (флаг
  доступности в `/config`).

## 9. Проверка приёмки на GPU-стенде

1. `docker compose --profile ai up -d vllm` — контейнер `healthy`,
   `GET /health` → 200, `GET /v1/models` содержит `opdraft-llm`.
2. Структурированный запрос из §5 возвращает JSON, проходящий валидацию по
   `docs/contract/switching-blank-draft.schema.json` (в том числе при `strict: true`).
3. Нагрузочный тест: 10 параллельных запросов, p95 ≤ 30 с, `GET /metrics`
   отдаёт метрики vLLM. Пример (vLLM bench):
   ```bash
   vllm bench serve \
     --backend openai \
     --base-url http://localhost:8001/v1 \
     --model opdraft-llm \
     --endpoint /v1/chat/completions \
     --num-prompts 10 \
     --max-concurrency 10
   ```
4. Отключение контейнера `vllm` не ломает ручной сценарий backend
   (проверка деградации без ИИ).
