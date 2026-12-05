-- Схема workflow: определения процессов (граф в JSONB), экземпляры, задачи пользователей, журнал исполнения

CREATE TABLE process_definitions (
    id            BIGSERIAL PRIMARY KEY,
    version       BIGINT       NOT NULL DEFAULT 0,
    code          VARCHAR(50)  NOT NULL UNIQUE,
    name          VARCHAR(200) NOT NULL,
    description   VARCHAR(1000),
    trigger_event VARCHAR(60)  NOT NULL,
    active        BOOLEAN      NOT NULL DEFAULT FALSE,
    revision      INT          NOT NULL DEFAULT 1,
    definition    JSONB        NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by    VARCHAR(100),
    updated_at    TIMESTAMPTZ,
    updated_by    VARCHAR(100)
);
CREATE INDEX idx_definitions_trigger ON process_definitions (trigger_event) WHERE active;

CREATE TABLE process_instances (
    id                  BIGSERIAL PRIMARY KEY,
    version             BIGINT       NOT NULL DEFAULT 0,
    definition_id       BIGINT       NOT NULL REFERENCES process_definitions (id),
    definition_revision INT          NOT NULL,
    definition_snapshot JSONB        NOT NULL,   -- граф на момент запуска: изменения схемы не ломают идущие экземпляры
    status              VARCHAR(20)  NOT NULL CHECK (status IN ('RUNNING', 'WAITING', 'COMPLETED', 'FAILED', 'CANCELLED')),
    business_key        VARCHAR(100),
    trigger_event_id    VARCHAR(64),
    context             JSONB        NOT NULL DEFAULT '{}'::jsonb,
    current_node_id     VARCHAR(50),
    wake_at             TIMESTAMPTZ,
    error               VARCHAR(1000),
    started_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    finished_at         TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by          VARCHAR(100),
    updated_at          TIMESTAMPTZ,
    updated_by          VARCHAR(100),
    CONSTRAINT ux_instance_event UNIQUE (definition_id, trigger_event_id)  -- идемпотентность обработки событий
);
CREATE INDEX idx_instances_status ON process_instances (status);
CREATE INDEX idx_instances_wake ON process_instances (wake_at) WHERE status = 'WAITING' AND wake_at IS NOT NULL;

CREATE TABLE process_tasks (
    id                BIGSERIAL PRIMARY KEY,
    version           BIGINT       NOT NULL DEFAULT 0,
    instance_id       BIGINT       NOT NULL REFERENCES process_instances (id) ON DELETE CASCADE,
    node_id           VARCHAR(50)  NOT NULL,
    type              VARCHAR(20)  NOT NULL CHECK (type IN ('APPROVAL', 'TASK')),
    title             VARCHAR(300) NOT NULL,
    description       VARCHAR(2000),
    assignee_role     VARCHAR(50),
    assignee_username VARCHAR(50),
    status            VARCHAR(20)  NOT NULL CHECK (status IN ('OPEN', 'APPROVED', 'REJECTED', 'DONE', 'CANCELLED')),
    due_at            TIMESTAMPTZ,
    decided_by        VARCHAR(100),
    decided_at        TIMESTAMPTZ,
    decision_comment  VARCHAR(1000),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by        VARCHAR(100),
    updated_at        TIMESTAMPTZ,
    updated_by        VARCHAR(100)
);
CREATE INDEX idx_tasks_open ON process_tasks (status, assignee_role);

CREATE TABLE execution_log (
    id          BIGSERIAL PRIMARY KEY,
    instance_id BIGINT       NOT NULL REFERENCES process_instances (id) ON DELETE CASCADE,
    node_id     VARCHAR(50),
    node_type   VARCHAR(20),
    level       VARCHAR(10)  NOT NULL DEFAULT 'INFO',
    message     VARCHAR(2000) NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_log_instance ON execution_log (instance_id, id);
