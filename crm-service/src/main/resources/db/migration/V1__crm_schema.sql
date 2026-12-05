-- Схема crm: клиенты, история взаимодействий, сделки (воронка продаж)

CREATE TABLE clients (
    id              BIGSERIAL PRIMARY KEY,
    version         BIGINT       NOT NULL DEFAULT 0,
    type            VARCHAR(20)  NOT NULL CHECK (type IN ('PERSON', 'COMPANY')),
    name            VARCHAR(200) NOT NULL,
    iin_bin         VARCHAR(255),              -- ИИН/БИН, хранится зашифрованным (AES-256-GCM)
    iin_bin_hash    VARCHAR(64),               -- слепой индекс HMAC-SHA256 для поиска и уникальности
    phone           VARCHAR(255),              -- зашифрован
    email           VARCHAR(150),
    address         VARCHAR(300),
    segment         VARCHAR(20)  NOT NULL DEFAULT 'RETAIL' CHECK (segment IN ('RETAIL', 'WHOLESALE', 'VIP')),
    source          VARCHAR(20)  NOT NULL DEFAULT 'OTHER',
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    manager_username VARCHAR(50),
    notes           TEXT,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ,
    updated_by      VARCHAR(100)
);
CREATE UNIQUE INDEX ux_clients_iin_bin_hash ON clients (iin_bin_hash) WHERE iin_bin_hash IS NOT NULL;
CREATE INDEX idx_clients_name ON clients (lower(name));
CREATE INDEX idx_clients_created ON clients (created_at);

CREATE TABLE interactions (
    id          BIGSERIAL PRIMARY KEY,
    version     BIGINT       NOT NULL DEFAULT 0,
    client_id   BIGINT       NOT NULL REFERENCES clients (id) ON DELETE CASCADE,
    type        VARCHAR(20)  NOT NULL CHECK (type IN ('CALL', 'MEETING', 'EMAIL', 'MESSAGE', 'NOTE')),
    subject     VARCHAR(200) NOT NULL,
    content     TEXT,
    occurred_at TIMESTAMPTZ  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ,
    updated_by  VARCHAR(100)
);
CREATE INDEX idx_interactions_client ON interactions (client_id, occurred_at DESC);

CREATE TABLE deals (
    id                  BIGSERIAL PRIMARY KEY,
    version             BIGINT        NOT NULL DEFAULT 0,
    client_id           BIGINT        NOT NULL REFERENCES clients (id) ON DELETE RESTRICT,
    title               VARCHAR(200)  NOT NULL,
    amount              NUMERIC(15,2) NOT NULL DEFAULT 0 CHECK (amount >= 0),
    stage               VARCHAR(20)   NOT NULL CHECK (stage IN ('NEW', 'QUALIFIED', 'PROPOSAL', 'NEGOTIATION', 'WON', 'LOST')),
    probability         INT           NOT NULL DEFAULT 10 CHECK (probability BETWEEN 0 AND 100),
    expected_close_date DATE,
    owner_username      VARCHAR(50),
    lost_reason         VARCHAR(300),
    closed_at           TIMESTAMPTZ,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ,
    updated_by          VARCHAR(100)
);
CREATE INDEX idx_deals_stage ON deals (stage);
CREATE INDEX idx_deals_client ON deals (client_id);

CREATE TABLE deal_stage_history (
    id         BIGSERIAL PRIMARY KEY,
    deal_id    BIGINT      NOT NULL REFERENCES deals (id) ON DELETE CASCADE,
    from_stage VARCHAR(20),
    to_stage   VARCHAR(20) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    changed_by VARCHAR(100)
);
CREATE INDEX idx_deal_history_deal ON deal_stage_history (deal_id);
