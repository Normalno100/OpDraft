# Code Style — OpDraft

## Backend (Java 21 / Spring Boot 3)

- Форматирование: **Google Java Format** (`.editorconfig` в корне, AOSP-стиль, 4 пробела).
  Проверка в CI на следующем этапе (spotless/checkstyle подключается отдельным PR).
- Импорты только явные (без `*`); один top-level класс в файле.
- Пакеты: `ru.opdraft.<модуль>.<слой>` (model / verifier / web / dto / config ...).
- Records для неизменяемых DTO и value-объектов; null минимизирован (`Objects.requireNonNull`,
  `Optional` только для возвращаемых значений репозиториев).
- Исключения REST — только через RFC 7807 (`application/problem+json`), см. AGENTS.md.
- Тесты: JUnit 5 + AssertJ; имя `<ClassUnderTest>Test`; регрессивный корпус верификатора
  помечается `@Tag("verifier-regression")`.
- Комментарии и Javadoc — на русском (доменная область — РЭО энергосистемы).

## Границы модулей (проверяются на review и тестом зависимостей)

```
core        — без зависимостей вообще (чистый Java, детерминизм)
ai-client   — зависит только от core
integration — зависит только от core
api         — зависит от core, ai-client, integration
frontend    — отдельный пакет, общается с api только по OpenAPI-контракту
```

Запрещено: вызовы LLM внутри верификатора и guardrails-логики проверки (см. AGENTS.md §Граница контуров).

## Frontend

- Vite + TypeScript; генерация API-клиента из `docs/openapi/opdraft-api.yaml`
  (openapi-typescript-codegen / react-query — выбирается на этапе фронтенд-плана).
- ESLint + Prettier (конфиги добавляются первым фронтенд-PR).

## Git / Review-политика

- Одна фича/баг = одна ветка `feature/<issue-id>-slug` = один PR (AGENTS.md §Цикл разработки).
- Коммиты: Conventional Commits (`feat|fix|test|docs|refactor|chore(scope): ...`).
- PR обязателен, прямой push в `main` запрещён (protected branch).
- Минимум 1 human-reviewer; агент-ассистент может готовить PR, но **не approves сам себя**.
- Обязательные гейды merge: CI зелёный (`mvn clean verify`), OpenAPI-контракт не сломан
  (или изменён тем же PR с явной пометой BREAKING), миграции Flyway не переписывают
  применённые версии.
- Ревью-чеклист для больших изменений: см. CONTRIBUTING.md.
