# Password Manager Web Service

REST-сервис для хранения записей с паролями на Scala 3 и Typelevel-стеке: `cats-effect`, `http4s`, `circe`.

Данные сохраняются в JSON-файл. Путь к файлу задается переменной `PASSWORD_MANAGER_STORAGE`, по умолчанию используется `data/passwords.json`.

## Возможности

- CRUD для записей с паролями
- поиск по точному и частичному совпадению
- поиск по полям `all`, `service`, `username`, `url`, `notes`
- импорт из CSV
- экспорт в CSV
- история изменения пароля у записи
- статистика по уникальным и переиспользуемым паролям
- OpenAPI-спецификация и Swagger UI

## Запуск локально

Требуется JDK 21 и sbt.

```bash
sbt run
```

Сервис стартует на `http://localhost:8080`.

Swagger UI доступен по адресам:

```text
http://localhost:8080/swagger
http://localhost:8080/docs
```

OpenAPI YAML:

```text
http://localhost:8080/openapi.yaml
```

## Переменные окружения

```bash
export PASSWORD_MANAGER_HOST=0.0.0.0
export PASSWORD_MANAGER_PORT=8080
export PASSWORD_MANAGER_STORAGE=data/passwords.json
```

## Запуск через Docker Compose

```bash
docker compose up --build
```

## Тесты

```bash
sbt test
```

## Примеры API

Создать запись:

```bash
curl -X POST http://localhost:8080/api/v1/passwords \
  -H 'Content-Type: application/json' \
  -d '{
    "service": "GitHub",
    "username": "alice",
    "password": "secret-123",
    "url": "https://github.com",
    "notes": "work account"
  }'
```

Получить список:

```bash
curl http://localhost:8080/api/v1/passwords
```

Частичный поиск:

```bash
curl 'http://localhost:8080/api/v1/passwords?query=git&match=partial&field=service'
```

Точное совпадение:

```bash
curl 'http://localhost:8080/api/v1/passwords?query=GitHub&match=exact&field=service'
```

Обновить запись:

```bash
curl -X PUT http://localhost:8080/api/v1/passwords/<id> \
  -H 'Content-Type: application/json' \
  -d '{
    "service": "GitHub",
    "username": "alice",
    "password": "new-secret",
    "url": "https://github.com",
    "notes": "rotated password"
  }'
```

История изменения пароля:

```bash
curl http://localhost:8080/api/v1/passwords/<id>/history
```

Статистика:

```bash
curl 'http://localhost:8080/api/v1/passwords/stats?oldestLimit=5'
```

Импорт CSV:

```bash
curl -X POST http://localhost:8080/api/v1/passwords/import \
  -H 'Content-Type: text/csv' \
  --data-binary @passwords.csv
```

Ожидаемые колонки CSV:

```csv
service,username,password,url,notes
GitHub,alice,secret-123,https://github.com,work account
```

Экспорт CSV:

```bash
curl http://localhost:8080/api/v1/passwords/export -o passwords.csv
```
