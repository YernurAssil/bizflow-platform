-- Схема orders: заказы, позиции, история статусов, счета, оплаты

CREATE SEQUENCE order_number_seq;
CREATE SEQUENCE invoice_number_seq;

CREATE TABLE orders (
    id               BIGSERIAL PRIMARY KEY,
    version          BIGINT        NOT NULL DEFAULT 0,
    number           VARCHAR(30)   NOT NULL UNIQUE,
    client_id        BIGINT        NOT NULL,          -- ссылка на crm.clients (межсервисная, без FK)
    client_name      VARCHAR(200)  NOT NULL,          -- снимок наименования на момент заказа
    status           VARCHAR(20)   NOT NULL CHECK (status IN ('DRAFT', 'PENDING_APPROVAL', 'CONFIRMED', 'SHIPPED', 'COMPLETED', 'CANCELLED')),
    payment_status   VARCHAR(20)   NOT NULL DEFAULT 'UNPAID' CHECK (payment_status IN ('UNPAID', 'PARTIALLY_PAID', 'PAID')),
    channel          VARCHAR(20)   NOT NULL DEFAULT 'OFFICE' CHECK (channel IN ('OFFICE', 'PHONE', 'WEBSITE', 'MARKETPLACE')),
    warehouse_id     BIGINT        NOT NULL,
    subtotal         NUMERIC(15,2) NOT NULL DEFAULT 0,
    discount_total   NUMERIC(15,2) NOT NULL DEFAULT 0,
    vat_rate         NUMERIC(5,2)  NOT NULL,
    vat_total        NUMERIC(15,2) NOT NULL DEFAULT 0,
    total            NUMERIC(15,2) NOT NULL DEFAULT 0 CHECK (total >= 0),
    cost_total       NUMERIC(15,2) NOT NULL DEFAULT 0, -- себестоимость (для валовой прибыли)
    comment          VARCHAR(1000),
    external_ref     VARCHAR(100),                     -- номер заказа во внешней системе (маркетплейс)
    approved_by      VARCHAR(100),
    approved_at      TIMESTAMPTZ,
    confirmed_at     TIMESTAMPTZ,
    shipped_at       TIMESTAMPTZ,
    completed_at     TIMESTAMPTZ,
    cancel_reason    VARCHAR(300),
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by       VARCHAR(100),
    updated_at       TIMESTAMPTZ,
    updated_by       VARCHAR(100)
);
CREATE INDEX idx_orders_status ON orders (status);
CREATE INDEX idx_orders_client ON orders (client_id);
CREATE INDEX idx_orders_created ON orders (created_at);
CREATE UNIQUE INDEX ux_orders_external ON orders (channel, external_ref) WHERE external_ref IS NOT NULL;

CREATE TABLE order_items (
    id               BIGSERIAL PRIMARY KEY,
    order_id         BIGINT        NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    product_id       BIGINT        NOT NULL,
    sku              VARCHAR(50)   NOT NULL,
    name             VARCHAR(200)  NOT NULL,
    unit             VARCHAR(20)   NOT NULL,
    quantity         NUMERIC(14,3) NOT NULL CHECK (quantity > 0),
    price            NUMERIC(15,2) NOT NULL CHECK (price >= 0),
    discount_percent NUMERIC(5,2)  NOT NULL DEFAULT 0 CHECK (discount_percent BETWEEN 0 AND 100),
    line_total       NUMERIC(15,2) NOT NULL,
    vat_amount       NUMERIC(15,2) NOT NULL,
    cost_price       NUMERIC(15,2) NOT NULL DEFAULT 0
);
CREATE INDEX idx_order_items_order ON order_items (order_id);
CREATE INDEX idx_order_items_product ON order_items (product_id);

CREATE TABLE order_status_history (
    id          BIGSERIAL PRIMARY KEY,
    order_id    BIGINT      NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    from_status VARCHAR(20),
    to_status   VARCHAR(20) NOT NULL,
    comment     VARCHAR(300),
    changed_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    changed_by  VARCHAR(100)
);
CREATE INDEX idx_order_history_order ON order_status_history (order_id);

CREATE TABLE invoices (
    id          BIGSERIAL PRIMARY KEY,
    version     BIGINT        NOT NULL DEFAULT 0,
    number      VARCHAR(30)   NOT NULL UNIQUE,
    order_id    BIGINT        NOT NULL UNIQUE REFERENCES orders (id),
    client_id   BIGINT        NOT NULL,
    client_name VARCHAR(200)  NOT NULL,
    amount      NUMERIC(15,2) NOT NULL CHECK (amount > 0),
    vat_amount  NUMERIC(15,2) NOT NULL DEFAULT 0,
    paid_amount NUMERIC(15,2) NOT NULL DEFAULT 0 CHECK (paid_amount >= 0),
    status      VARCHAR(20)   NOT NULL CHECK (status IN ('ISSUED', 'PARTIALLY_PAID', 'PAID', 'CANCELLED')),
    issue_date  DATE          NOT NULL,
    due_date    DATE          NOT NULL,
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ,
    updated_by  VARCHAR(100),
    CONSTRAINT ck_invoice_paid CHECK (paid_amount <= amount)
);
CREATE INDEX idx_invoices_status_due ON invoices (status, due_date);

CREATE TABLE payments (
    id         BIGSERIAL PRIMARY KEY,
    version    BIGINT        NOT NULL DEFAULT 0,
    invoice_id BIGINT        NOT NULL REFERENCES invoices (id),
    amount     NUMERIC(15,2) NOT NULL CHECK (amount > 0),
    method     VARCHAR(20)   NOT NULL CHECK (method IN ('CASH', 'CARD', 'BANK_TRANSFER', 'KASPI_QR')),
    paid_at    TIMESTAMPTZ   NOT NULL,
    reference  VARCHAR(100),
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by VARCHAR(100),
    updated_at TIMESTAMPTZ,
    updated_by VARCHAR(100)
);
CREATE INDEX idx_payments_invoice ON payments (invoice_id);
CREATE INDEX idx_payments_paid_at ON payments (paid_at);
