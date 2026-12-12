# BizFlow — ИС поддержки и оптимизации бизнес-процессов МСП

[![CI](https://github.com/YernurAssil/bizflow-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/YernurAssil/bizflow-platform/actions/workflows/ci.yml)
[![Security](https://github.com/YernurAssil/bizflow-platform/actions/workflows/security.yml/badge.svg)](https://github.com/YernurAssil/bizflow-platform/actions/workflows/security.yml)

Прототип информационной системы для малых и средних предприятий, разработанный в рамках НИРМ
по теме «Разработка информационных систем для поддержки и оптимизации бизнес-процессов малых и средних
предприятий» (ОП 7M06101 — Программная инженерия).

**Модули:** CRM и воронка продаж · заказы, счета и оплаты · складской учёт · закупки ·
low-code конструктор бизнес-процессов · интеграции (e-mail, Telegram, webhook, SMS, онлайн-касса,
маркетплейс) · отчёты JasperReports, KPI-дашборд и калькулятор ROI.

**Версия 1.1:** казахский и русский язык интерфейса · тёмная тема · импорт товаров и клиентов из Excel (CSV)
с проверкой без сохранения · мониторинг Prometheus + Grafana · CodeQL, Trivy, npm audit и Dependabot в CI ·
Angular 22.

**Демо без установки:** https://yernurassil.github.io/bizflow-platform/ — интерфейс на демо-данных, сервер не нужен
(вход `manager` / `Manager123!`; данные хранятся только в открытой вкладке).

![Архитектура](docs/images/00-architecture.png)

| Дашборд (русский, светлая тема) | Дашборд (казахский, тёмная тема) |
| --- | --- |
| ![](docs/images/02-dashboard.png) | ![](docs/images/07-dashboard-dark-kk.png) |
| **Конструктор бизнес-процессов** | **Импорт из Excel (CSV)** |
| ![](docs/images/04-workflow-editor.png) | ![](docs/images/08-products-import.png) |

## Стек

Java 17, Spring Boot 3.3, Spring Cloud (Gateway, Eureka, Resilience4j), Spring Security + JWT,
PostgreSQL 16 + Flyway, RabbitMQ, JasperReports, Micrometer · Angular 22 + Angular Material 3 ·
Docker Compose, GitHub Actions, Prometheus, Grafana · JUnit 5, Mockito, Testcontainers, JMeter, Postman, Playwright.

## Быстрый запуск

```bash
cp .env.example .env
# в .env задать:
#   JWT_SECRET=$(openssl rand -base64 48)
#   DATA_ENCRYPTION_KEY=$(openssl rand -base64 32)
docker compose up -d --build

# по желанию — мониторинг (Grafana :3000, Prometheus :9090)
docker compose --profile monitoring up -d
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
| `common` | общая библиотека: JWT, RBAC, AES-256-GCM, события, ошибки, разбор CSV |
| `discovery-server`, `api-gateway` | Eureka и API Gateway |
| `auth-service`, `crm-service`, `order-service`, `inventory-service`, `procurement-service` | бизнес-сервисы |
| `workflow-service` | конструктор и движок бизнес-процессов |
| `integration-service` | интеграционная платформа |
| `report-service` | отчёты, KPI, ROI |
| `frontend` | Angular-приложение (словарь казахского языка — `src/app/core/i18n.kk.ts`) |
| `monitoring` | Prometheus, правила оповещений, дашборд Grafana |
| `tests` | JMeter, Postman |
| `docs` | документация и снимки экрана |

## Документация

Полная техническая документация и руководство пользователя: [docs/DOCUMENTATION.md](docs/DOCUMENTATION.md).
