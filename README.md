# OpDraft

Система поддержки разработки бланков переключений (РЭО энергосистемы).
Проект развёрнут как **пустой, но рабочий каркас**: multi-module сборка проходит,
тесты зелёные, docker compose поднимает тестовый контур (PostgreSQL + Keycloak).

## Структура

| Путь | Назначение |
|---|---|
| `core/` | Модель сети, детерминированный верификатор, конечный автомат бланка. Без внешних зависимостей |
| `ai-client/` | Клиент LLM/RAG, guardrails. Единственный модуль, имеющий дело с моделью |
| `integration/` | SCADA (МЭК 60870-5-104), сервис ЭП, экспорт SIEM |
| `api/` | REST (Spring Boot), OpenAPI, RFC 7807, Flyway-миграции, запуск приложения |
| `frontend/` | Отдельный пакет (Vite + nginx) |
| `docs/openapi/opdraft-api.yaml` | **Источник истины REST-контракта** (OpenAPI-first) |
| `.gitlab-ci.yml` | CI: build-test, lint openapi, importcheck (Astra Linux / РЕД ОС) |

## Быстрый старт

```bash
cp .env.example .env                 # dev-значения (секреты не коммитятся)
docker compose up -d postgres keycloak   # тестовый контур: БД :5432, Keycloak :8180
mvn -B clean verify                  # сборка + тесты (JDK 21)
mvn -B spring-boot:run -pl api       # приложение на :8080, health: /actuator/health
```

## Документы для агентов и разработчиков

- **[AGENTS.md](AGENTS.md)** — инструкции ИИ-агентам: структура модулей, команды,
  конвенции (Flyway, RFC 7807), «что трогать нельзя», граница контуров ИИ, цикл разработки.
- [SECURITY.md](SECURITY.md) — политика секретов и данных, отправляемых в облачную модель.
- [docs/CODE_STYLE.md](docs/CODE_STYLE.md) — стиль кода, review-политика.
- [CONTRIBUTING.md](CONTRIBUTING.md) — чеклист сессии агента.
- [docs/plans/TEMPLATE.md](docs/plans/TEMPLATE.md) — шаблон плана больших задач.

## Импортозамещение

Целевая среда сборки и эксплуатации — **Astra Linux SE 1.8** и **РЕД ОС 9.x**.
В CI (`stage: importcheck`) проект собирается внутри образов этих ОС; токены
реестров — только в переменных GitLab CI.
