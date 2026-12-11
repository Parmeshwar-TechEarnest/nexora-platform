CREATE TABLE behavior_definition (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    application_code VARCHAR(50) NOT NULL,
    kind VARCHAR(20) NOT NULL,
    name VARCHAR(200) NOT NULL,
    detail TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_behavior_definition UNIQUE (instance_id, application_code, kind, name)
);

CREATE TABLE flow_run (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    definition_id UUID NOT NULL REFERENCES behavior_definition (id),
    table_id UUID NOT NULL REFERENCES data_table (id),
    record_id UUID NOT NULL,
    next_step INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL,
    actor_id UUID NOT NULL REFERENCES platform_user (id),
    started_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE approval_request (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    flow_run_id UUID NOT NULL REFERENCES flow_run (id),
    asked_user_id UUID NOT NULL REFERENCES platform_user (id),
    decision VARCHAR(20) NOT NULL,
    asked_at TIMESTAMPTZ NOT NULL,
    decided_at TIMESTAMPTZ
);

CREATE INDEX idx_approval_asked ON approval_request (instance_id, asked_user_id);

CREATE TABLE notification_message (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    recipient_id UUID NOT NULL REFERENCES platform_user (id),
    definition_name VARCHAR(200) NOT NULL,
    subject TEXT NOT NULL,
    body TEXT NOT NULL,
    table_id UUID,
    record_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    emailed_at TIMESTAMPTZ
);

CREATE INDEX idx_notification_recipient ON notification_message (instance_id, recipient_id);

CREATE TABLE sla_clock (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    definition_id UUID NOT NULL REFERENCES behavior_definition (id),
    table_id UUID NOT NULL REFERENCES data_table (id),
    record_id UUID NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    paused_at TIMESTAMPTZ,
    paused_seconds BIGINT NOT NULL,
    breach_at TIMESTAMPTZ NOT NULL,
    breached_at TIMESTAMPTZ,
    CONSTRAINT uq_sla_clock UNIQUE (definition_id, record_id)
);
