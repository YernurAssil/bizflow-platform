-- Схема reporting: настраиваемые KPI и пользовательские шаблоны печатных форм.
-- Аналитические запросы читают данные других схем (read-model / CQRS): в промышленной
-- конфигурации report-service подключается под ролью только для чтения.

CREATE TABLE kpi_definitions (
    id               BIGSERIAL PRIMARY KEY,
    code             VARCHAR(50)   NOT NULL UNIQUE,
    name             VARCHAR(150)  NOT NULL,
    metric           VARCHAR(50)   NOT NULL,
    period           VARCHAR(10)   NOT NULL DEFAULT 'MONTH' CHECK (period IN ('DAY', 'WEEK', 'MONTH', 'QUARTER', 'YEAR')),
    target           NUMERIC(18,2),
    unit             VARCHAR(20),
    higher_is_better BOOLEAN       NOT NULL DEFAULT TRUE,
    active           BOOLEAN       NOT NULL DEFAULT TRUE,
    sort_order       INT           NOT NULL DEFAULT 0,
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_by       VARCHAR(100)
);

CREATE TABLE report_templates (
    code        VARCHAR(50)  PRIMARY KEY,           -- INVOICE, WAYBILL
    name        VARCHAR(150) NOT NULL,
    jrxml       TEXT         NOT NULL,              -- шаблон, загруженный пользователем (из Jaspersoft Studio)
    uploaded_by VARCHAR(100),
    uploaded_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

INSERT INTO kpi_definitions (code, name, metric, period, target, unit, higher_is_better, sort_order) VALUES
('REVENUE_M',       'Выручка за месяц',                 'REVENUE',             'MONTH', 15000000, '₸', TRUE, 1),
('ORDERS_M',        'Количество заказов',               'ORDERS_COUNT',        'MONTH', 120,      'шт', TRUE, 2),
('AOV_M',           'Средний чек',                      'AVG_ORDER_VALUE',     'MONTH', 125000,   '₸', TRUE, 3),
('MARGIN_M',        'Валовая маржа',                    'GROSS_MARGIN_PCT',    'MONTH', 30,       '%', TRUE, 4),
('NEW_CLIENTS_M',   'Новые клиенты',                    'NEW_CLIENTS',         'MONTH', 15,       'чел.', TRUE, 5),
('CONVERSION_Q',    'Конверсия сделок',                 'DEAL_CONVERSION_PCT', 'QUARTER', 40,     '%', TRUE, 6),
('CYCLE_M',         'Время выполнения заказа',          'ORDER_CYCLE_HOURS',   'MONTH', 48,       'ч', FALSE, 7),
('OVERDUE',         'Просроченная дебиторская задолженность', 'OVERDUE_RECEIVABLES', 'MONTH', 500000, '₸', FALSE, 8),
('STOCK_VALUE',     'Стоимость запасов',                'STOCK_VALUE',         'MONTH', NULL,     '₸', TRUE, 9),
('LOW_STOCK',       'Позиции ниже минимального остатка','LOW_STOCK_ITEMS',     'MONTH', 0,        'шт', FALSE, 10),
('PURCHASES_M',     'Закупки за месяц',                 'PURCHASE_SPEND',      'MONTH', NULL,     '₸', FALSE, 11),
('AUTOMATION_M',    'Доля автоматически завершённых процессов', 'AUTOMATION_PCT', 'MONTH', 80,  '%', TRUE, 12);
