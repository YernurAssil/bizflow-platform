-- Схема auth: пользователи, роли, разрешения (RBAC), журнал аутентификации

CREATE TABLE roles (
    id          BIGSERIAL PRIMARY KEY,
    version     BIGINT       NOT NULL DEFAULT 0,
    code        VARCHAR(50)  NOT NULL UNIQUE,
    name        VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by  VARCHAR(100),
    updated_at  TIMESTAMPTZ,
    updated_by  VARCHAR(100)
);

CREATE TABLE role_permissions (
    role_id    BIGINT      NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    permission VARCHAR(50) NOT NULL,
    PRIMARY KEY (role_id, permission)
);

CREATE TABLE users (
    id              BIGSERIAL PRIMARY KEY,
    version         BIGINT       NOT NULL DEFAULT 0,
    username        VARCHAR(50)  NOT NULL UNIQUE,
    password_hash   VARCHAR(100) NOT NULL,
    full_name       VARCHAR(150) NOT NULL,
    email           VARCHAR(150),
    position        VARCHAR(100),
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_attempts INT          NOT NULL DEFAULT 0,
    locked_until    TIMESTAMPTZ,
    last_login_at   TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ,
    updated_by      VARCHAR(100)
);

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role_id BIGINT NOT NULL REFERENCES roles (id) ON DELETE RESTRICT,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE auth_audit (
    id         BIGSERIAL PRIMARY KEY,
    username   VARCHAR(50) NOT NULL,
    event      VARCHAR(30) NOT NULL,   -- LOGIN_SUCCESS, LOGIN_FAILED, LOCKED, PASSWORD_CHANGED, REFRESH
    ip_address VARCHAR(64),
    details    VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_auth_audit_user ON auth_audit (username, created_at DESC);

-- Базовые роли
INSERT INTO roles (code, name, description) VALUES
    ('ADMIN', 'Администратор', 'Полный доступ, управление пользователями и интеграциями'),
    ('MANAGER', 'Менеджер', 'Продажи, закупки, согласование, отчётность, настройка процессов'),
    ('ACCOUNTANT', 'Бухгалтер', 'Счета, оплаты, финансовая отчётность'),
    ('EMPLOYEE', 'Сотрудник', 'Операционная работа: клиенты, заказы, склад');

INSERT INTO role_permissions (role_id, permission)
SELECT r.id, p.perm FROM roles r CROSS JOIN (VALUES
    ('CLIENT_READ'), ('CLIENT_WRITE'), ('ORDER_READ'), ('ORDER_WRITE'), ('ORDER_APPROVE'), ('PAYMENT_WRITE'),
    ('INVENTORY_READ'), ('INVENTORY_WRITE'), ('PURCHASE_READ'), ('PURCHASE_WRITE'), ('PURCHASE_APPROVE'),
    ('REPORT_READ'), ('REPORT_ADMIN'), ('WORKFLOW_READ'), ('WORKFLOW_ADMIN'), ('INTEGRATION_ADMIN'), ('USER_ADMIN')
) AS p(perm) WHERE r.code = 'ADMIN';

INSERT INTO role_permissions (role_id, permission)
SELECT r.id, p.perm FROM roles r CROSS JOIN (VALUES
    ('CLIENT_READ'), ('CLIENT_WRITE'), ('ORDER_READ'), ('ORDER_WRITE'), ('ORDER_APPROVE'), ('PAYMENT_WRITE'),
    ('INVENTORY_READ'), ('INVENTORY_WRITE'), ('PURCHASE_READ'), ('PURCHASE_WRITE'), ('PURCHASE_APPROVE'),
    ('REPORT_READ'), ('REPORT_ADMIN'), ('WORKFLOW_READ'), ('WORKFLOW_ADMIN')
) AS p(perm) WHERE r.code = 'MANAGER';

INSERT INTO role_permissions (role_id, permission)
SELECT r.id, p.perm FROM roles r CROSS JOIN (VALUES
    ('CLIENT_READ'), ('ORDER_READ'), ('PAYMENT_WRITE'), ('INVENTORY_READ'), ('PURCHASE_READ'),
    ('REPORT_READ'), ('WORKFLOW_READ')
) AS p(perm) WHERE r.code = 'ACCOUNTANT';

INSERT INTO role_permissions (role_id, permission)
SELECT r.id, p.perm FROM roles r CROSS JOIN (VALUES
    ('CLIENT_READ'), ('CLIENT_WRITE'), ('ORDER_READ'), ('ORDER_WRITE'), ('INVENTORY_READ'), ('INVENTORY_WRITE'),
    ('PURCHASE_READ'), ('PURCHASE_WRITE'), ('WORKFLOW_READ')
) AS p(perm) WHERE r.code = 'EMPLOYEE';
