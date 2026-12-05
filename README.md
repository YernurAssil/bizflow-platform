# BizFlow — ИС поддержки и оптимизации бизнес-процессов МСП

Прототип информационной системы для малых и средних предприятий, разработанный в рамках НИРМ
по теме «Разработка информационных систем для поддержки и оптимизации бизнес-процессов малых и средних
предприятий» (ОП 7M06101 — Программная инженерия).

Модули: CRM и воронка продаж · заказы, счета и оплаты · складской учёт · закупки ·
low-code конструктор бизнес-процессов · интеграции (e-mail, Telegram, webhook, SMS, онлайн-касса,
маркетплейс) · отчёты JasperReports, KPI-дашборд и калькулятор ROI.

![Архитектура](docs/images/00-architecture.png)

## Стек

Java 17, Spring Boot 3.3, Spring Cloud (Gateway, Eureka, Resilience4j), Spring Security + JWT,
PostgreSQL 16 + Flyway, RabbitMQ, JasperReports · Angular 18 + Angular Material ·
Docker Compose, GitHub Actions · JUnit 5, Mockito, Testcontainers, JMeter, Postman, Playwright.

## Быстрый запуск

```bash
cp .env.example .env
# в .env задать:
#   JWT_SECRET=$(openssl rand -base64 48)
#   DATA_ENCRYPTION_KEY=$(openssl rand -base64 32)
docker compose up -d --build
```

Веб-интерфейс — http://localhost, API Gateway — http://localhost:8080,
письма (MailHog) — http://localhost:8025, RabbitMQ — http://localhost:15672.

Демо-пользователи (`DEMO_DATA=true`): `admin` / значение `ADMIN_PASSWORD`, `manager` / `Manager123!`,
`accountant` / `Accountant123!`, `employee` / `Employee123!`.

## Сборка и тесты

```bash
mvn clean verify                 # backend: unit + интеграционные тесты (нужен Docker для Testcontainers)
cd frontend && npm ci && npm run build
npx playwright test              # E2E (при запущенной системе)
newman run tests/postman/bizflow.postman_collection.json
jmeter -n -t tests/jmeter/bizflow-load-test.jmx -l result.jtl -e -o report
```

## Структура

| Каталог | Назначение |
| --- | --- |
| `common` | общая библиотека: JWT, RBAC, AES-256-GCM, события, ошибки |
| `discovery-server`, `api-gateway` | Eureka и API Gateway |
| `auth-service`, `crm-service`, `order-service`, `inventory-service`, `procurement-service` | бизнес-сервисы |
| `workflow-service` | конструктор и движок бизнес-процессов |
| `integration-service` | интеграционная платформа |
| `report-service` | отчёты, KPI, ROI |
| `frontend` | Angular-приложение |
| `tests` | JMeter, Postman |
| `docs` | документация и снимки экрана |

## Документация

Полная техническая документация и руководство пользователя: [docs/DOCUMENTATION.md](docs/DOCUMENTATION.md).
