-- Схема integration: подключения к внешним сервисам, журнал обмена, фискальные чеки

CREATE TABLE connectors (
    id           BIGSERIAL PRIMARY KEY,
    version      BIGINT       NOT NULL DEFAULT 0,
    type         VARCHAR(20)  NOT NULL UNIQUE CHECK (type IN ('EMAIL', 'TELEGRAM', 'WEBHOOK', 'SMS', 'ONLINE_KASSA', 'MARKETPLACE')),
    name         VARCHAR(100) NOT NULL,
    enabled      BOOLEAN      NOT NULL DEFAULT FALSE,
    settings     JSONB        NOT NULL DEFAULT '{}'::jsonb,   -- несекретные параметры (хост, chat_id, URL)
    secret       VARCHAR(1000),                             -- пароль/токен/ключ, зашифрован AES-256-GCM
    last_status  VARCHAR(20),
    last_used_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by   VARCHAR(100),
    updated_at   TIMESTAMPTZ,
    updated_by   VARCHAR(100)
);

CREATE TABLE integration_log (
    id             BIGSERIAL PRIMARY KEY,
    connector_type VARCHAR(20)   NOT NULL,
    direction      VARCHAR(5)    NOT NULL CHECK (direction IN ('OUT', 'IN')),
    operation      VARCHAR(60)   NOT NULL,
    status         VARCHAR(20)   NOT NULL CHECK (status IN ('SUCCESS', 'FAILED', 'SIMULATED', 'SKIPPED')),
    reference      VARCHAR(100),
    request        VARCHAR(4000),
    response       VARCHAR(4000),
    error          VARCHAR(1000),
    duration_ms    BIGINT,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_ilog_created ON integration_log (created_at DESC);
CREATE INDEX idx_ilog_type_status ON integration_log (connector_type, status);

CREATE TABLE fiscal_receipts (
    id             BIGSERIAL PRIMARY KEY,
    order_number   VARCHAR(30)   NOT NULL,
    invoice_number VARCHAR(30),
    payment_method VARCHAR(20)   NOT NULL,
    amount         NUMERIC(15,2) NOT NULL,
    fiscal_number  VARCHAR(100),
    status         VARCHAR(20)   NOT NULL CHECK (status IN ('FISCALIZED', 'SIMULATED', 'FAILED')),
    ticket_url     VARCHAR(500),
    error          VARCHAR(1000),
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_receipts_order ON fiscal_receipts (order_number);

-- Подключения по умолчанию. Без токенов Telegram/SMS/касса работают в режиме имитации (SIMULATED) —
-- это позволяет демонстрировать сквозные сценарии без доступа к реальным внешним сервисам.
INSERT INTO connectors (type, name, enabled, settings, created_by) VALUES
('EMAIL', 'Электронная почта (SMTP)', TRUE,
 '{"host": "mailhog", "port": 1025, "username": "", "from": "noreply@bizflow.local", "starttls": false}', 'system'),
('TELEGRAM', 'Telegram-бот', TRUE,
 '{"chatId": "", "simulateWithoutToken": true}', 'system'),
('WEBHOOK', 'Исходящий webhook', FALSE,
 '{"url": "", "events": ["order.created", "payment.received"]}', 'system'),
('SMS', 'SMS-шлюз (HTTP)', FALSE,
 '{"url": "", "sender": "BizFlow"}', 'system'),
('ONLINE_KASSA', 'Онлайн-касса (ОФД)', TRUE,
 '{"apiUrl": "", "cashboxId": "SWK00000001", "methods": ["CASH", "CARD", "KASPI_QR"]}', 'system'),
('MARKETPLACE', 'Маркетплейс (входящие заказы)', TRUE,
 '{"name": "Маркетплейс", "defaultClientId": 4, "warehouseId": 1, "autoConfirm": false}', 'system');
