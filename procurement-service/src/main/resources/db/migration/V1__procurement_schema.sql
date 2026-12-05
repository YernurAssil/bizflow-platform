-- Схема procurement: поставщики, заявки на закупку, заказы поставщикам

CREATE SEQUENCE request_number_seq;
CREATE SEQUENCE po_number_seq;

CREATE TABLE suppliers (
    id                 BIGSERIAL PRIMARY KEY,
    version            BIGINT       NOT NULL DEFAULT 0,
    name               VARCHAR(200) NOT NULL,
    bin                VARCHAR(255),              -- зашифрован (AES-256-GCM)
    bin_hash           VARCHAR(64),
    contact_person     VARCHAR(150),
    phone              VARCHAR(255),              -- зашифрован
    email              VARCHAR(150),
    address            VARCHAR(300),
    payment_terms_days INT          NOT NULL DEFAULT 0 CHECK (payment_terms_days >= 0),
    lead_time_days     INT          NOT NULL DEFAULT 3 CHECK (lead_time_days >= 0),
    rating             INT          NOT NULL DEFAULT 3 CHECK (rating BETWEEN 1 AND 5),
    active             BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by         VARCHAR(100),
    updated_at         TIMESTAMPTZ,
    updated_by         VARCHAR(100)
);
CREATE UNIQUE INDEX ux_suppliers_bin_hash ON suppliers (bin_hash) WHERE bin_hash IS NOT NULL;

CREATE TABLE purchase_requests (
    id               BIGSERIAL PRIMARY KEY,
    version          BIGINT       NOT NULL DEFAULT 0,
    number           VARCHAR(30)  NOT NULL UNIQUE,
    status           VARCHAR(20)  NOT NULL CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED', 'ORDERED')),
    source           VARCHAR(20)  NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'AUTO_LOW_STOCK')),
    reason           VARCHAR(500),
    decided_by       VARCHAR(100),
    decided_at       TIMESTAMPTZ,
    decision_comment VARCHAR(300),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by       VARCHAR(100),
    updated_at       TIMESTAMPTZ,
    updated_by       VARCHAR(100)
);
CREATE INDEX idx_pr_status ON purchase_requests (status);

CREATE TABLE purchase_request_items (
    id              BIGSERIAL PRIMARY KEY,
    request_id      BIGINT        NOT NULL REFERENCES purchase_requests (id) ON DELETE CASCADE,
    product_id      BIGINT        NOT NULL,
    sku             VARCHAR(50)   NOT NULL,
    name            VARCHAR(200)  NOT NULL,
    unit            VARCHAR(20)   NOT NULL,
    quantity        NUMERIC(14,3) NOT NULL CHECK (quantity > 0),
    estimated_price NUMERIC(15,2) NOT NULL DEFAULT 0
);

CREATE TABLE purchase_orders (
    id            BIGSERIAL PRIMARY KEY,
    version       BIGINT        NOT NULL DEFAULT 0,
    number        VARCHAR(30)   NOT NULL UNIQUE,
    supplier_id   BIGINT        NOT NULL REFERENCES suppliers (id),
    supplier_name VARCHAR(200)  NOT NULL,
    request_id    BIGINT REFERENCES purchase_requests (id),
    warehouse_id  BIGINT        NOT NULL,
    status        VARCHAR(20)   NOT NULL CHECK (status IN ('ORDERED', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED')),
    expected_date DATE,
    total         NUMERIC(15,2) NOT NULL DEFAULT 0,
    comment       VARCHAR(500),
    received_at   TIMESTAMPTZ,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ,
    updated_by    VARCHAR(100)
);
CREATE INDEX idx_po_status ON purchase_orders (status);
CREATE INDEX idx_po_created ON purchase_orders (created_at);

CREATE TABLE purchase_order_items (
    id                BIGSERIAL PRIMARY KEY,
    order_id          BIGINT        NOT NULL REFERENCES purchase_orders (id) ON DELETE CASCADE,
    product_id        BIGINT        NOT NULL,
    sku               VARCHAR(50)   NOT NULL,
    name              VARCHAR(200)  NOT NULL,
    unit              VARCHAR(20)   NOT NULL,
    quantity          NUMERIC(14,3) NOT NULL CHECK (quantity > 0),
    received_quantity NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (received_quantity >= 0),
    price             NUMERIC(15,2) NOT NULL CHECK (price >= 0),
    CONSTRAINT ck_poi_received CHECK (received_quantity <= quantity)
);
