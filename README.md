# OpDraft — локальная dev-среда

Система поддержки разработки бланков переключений.

## Быстрый старт

```bash
# 1. Скопировать шаблон переменных (заполнить НЕБОЕВЫЕ значения)
cp .env.example .env

# 2. Поднять среду
docker compose up -d

# 3. Проверить здоровье служб
docker compose ps

# 4. Посмотреть логи
docker compose logs -f
```

## Что поднимается

| Сервис | Порт | Описание |
|---|---|---|
| `opdraft-postgres` | 5432 | PostgreSQL 16, основная БД |
| `opdraft-keycloak` | 8085 | Keycloak 25, realm `opdraft` |
| `opdraft-backend` | 8080 | Заглушка Spring Boot 3 / Java 21 |

## Команды

```bash
# Запуск всех служб
docker compose up -d

# Остановка всех служб
docker compose down

# Остановка + удаление томов (чистый старт)
docker compose down -v

# Пересборка образа бэкенда
docker compose up -d --build opdraft-backend

# Логи конкретной службы
docker compose logs -f opdraft-backend

# Применить Flyway-миграции (контейнер бэкенда)
docker compose exec opdraft-backend mvn -B flyway:migrate

# Подключиться к БД локально
psql -h localhost -U opdraft -d opdraft

# Подключиться к БД из контейнера
docker compose exec postgres psql -U opdraft -d opdraft
```

## URL-адреса

| Сервис | URL |
|---|---|
| Backend (actuator) | http://localhost:8080/actuator/health |
| Keycloak Admin Console | http://localhost:8085/admin |
| Keycloak Realm (opdraft) | http://localhost:8085/realms/opdraft |

## Структура

```
docker-compose.yml      — описание служб
.env.example            — шаблон переменных (в git)
backend-stub/           — минимальный Spring Boot с actuator
keycloak/realm-export.json — realm opdraft + роли
```

## Сброс

```bash
# Полная очистка (удалить БД, томы, образы)
docker compose down -v --rmi local
```
