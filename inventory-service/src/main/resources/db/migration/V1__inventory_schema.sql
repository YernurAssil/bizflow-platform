-- Схема inventory: номенклатура, склады, остатки, движения, инвентаризация

CREATE TABLE categories (
    id        BIGSERIAL PRIMARY KEY,
    name      VARCHAR(100) NOT NULL UNIQUE,
    parent_id BIGINT REFERENCES categories (id)
);

CREATE TABLE products (
    id                BIGSERIAL PRIMARY KEY,
    version           BIGINT        NOT NULL DEFAULT 0,
    sku               VARCHAR(50)   NOT NULL UNIQUE,
    name              VARCHAR(200)  NOT NULL,
    category_id       BIGINT REFERENCES categories (id),
    unit              VARCHAR(20)   NOT NULL DEFAULT 'шт',
    barcode           VARCHAR(50),
    purchase_price    NUMERIC(15,2) NOT NULL DEFAULT 0 CHECK (purchase_price >= 0),  -- средневзвешенная себестоимость
    sale_price        NUMERIC(15,2) NOT NULL DEFAULT 0 CHECK (sale_price >= 0),
    min_stock         NUMERIC(14,3) NOT NULL DEFAULT 0 CHECK (min_stock >= 0),
    low_stock_alerted BOOLEAN       NOT NULL DEFAULT FALSE,
    active            BOOLEAN       NOT NULL DEFAULT TRUE,
    description       TEXT,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by        VARCHAR(100),
    updated_at        TIMESTAMPTZ,
    updated_by        VARCHAR(100)
);
CREATE INDEX idx_products_name ON products (lower(name));
CREATE UNIQUE INDEX ux_products_barcode ON products (barcode) WHERE barcode IS NOT NULL;

CREATE TABLE warehouses (
    id         BIGSERIAL PRIMARY KEY,
    version    BIGINT       NOT NULL DEFAULT 0,
    code       VARCHAR(20)  NOT NULL UNIQUE,
    name       VARCHAR(100) NOT NULL,
    address    VARCHAR(300),
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by VARCHAR(100),
    updated_at TIMESTAMPTZ,
    updated_by VARCHAR(100)
);

CREATE TABLE stock (
    id           BIGSERIAL PRIMARY KEY,
    version      BIGINT        NOT NULL DEFAULT 0,
    product_id   BIGINT        NOT NULL REFERENCES products (id),
    warehouse_id BIGINT        NOT NULL REFERENCES warehouses (id),
    quantity     NUMERIC(14,3) NOT NULL DEFAULT 0,
    reserved     NUMERIC(14,3) NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by   VARCHAR(100),
    updated_at   TIMESTAMPTZ,
    updated_by   VARCHAR(100),
    CONSTRAINT ux_stock_product_wh UNIQUE (product_id, warehouse_id),
    CONSTRAINT ck_stock_non_negative CHECK (quantity >= 0 AND reserved >= 0 AND reserved <= quantity)
);

CREATE TABLE stock_movements (
    id                BIGSERIAL PRIMARY KEY,
    type              VARCHAR(20)   NOT NULL CHECK (type IN ('RECEIPT', 'ISSUE', 'TRANSFER', 'ADJUSTMENT', 'SALE', 'RETURN', 'WRITE_OFF')),
    product_id        BIGINT        NOT NULL REFERENCES products (id),
    warehouse_from_id BIGINT REFERENCES warehouses (id),
    warehouse_to_id   BIGINT REFERENCES warehouses (id),
    quantity          NUMERIC(14,3) NOT NULL CHECK (quantity > 0),
    unit_cost         NUMERIC(15,2),
    document_ref      VARCHAR(50),
    comment           VARCHAR(300),
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_by        VARCHAR(100)
);
CREATE INDEX idx_movements_product ON stock_movements (product_id, created_at DESC);
CREATE INDEX idx_movements_created ON stock_movements (created_at);
CREATE INDEX idx_movements_doc ON stock_movements (document_ref);

CREATE TABLE stocktakes (
    id           BIGSERIAL PRIMARY KEY,
    version      BIGINT      NOT NULL DEFAULT 0,
    number       VARCHAR(30) NOT NULL UNIQUE,
    warehouse_id BIGINT      NOT NULL REFERENCES warehouses (id),
    status       VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'COMPLETED', 'CANCELLED')),
    comment      VARCHAR(300),
    completed_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by   VARCHAR(100),
    updated_at   TIMESTAMPTZ,
    updated_by   VARCHAR(100)
);

CREATE TABLE stocktake_lines (
    id           BIGSERIAL PRIMARY KEY,
    stocktake_id BIGINT        NOT NULL REFERENCES stocktakes (id) ON DELETE CASCADE,
    product_id   BIGINT        NOT NULL REFERENCES products (id),
    expected_qty NUMERIC(14,3) NOT NULL,
    actual_qty   NUMERIC(14,3) CHECK (actual_qty >= 0)
);

CREATE SEQUENCE stocktake_number_seq;
