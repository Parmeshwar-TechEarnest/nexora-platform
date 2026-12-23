CREATE TABLE platform_event_registry (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    event_name VARCHAR(120) NOT NULL,
    table_name VARCHAR(80) NOT NULL DEFAULT '',
    description TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_evt_reg_instance ON platform_event_registry(instance_id, event_name);

CREATE TABLE platform_event_queue (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    event_name VARCHAR(120) NOT NULL,
    table_name VARCHAR(80) NOT NULL DEFAULT '',
    record_id UUID,
    parm1 VARCHAR(255) NOT NULL DEFAULT '',
    parm2 VARCHAR(255) NOT NULL DEFAULT '',
    state VARCHAR(24) NOT NULL DEFAULT 'READY',
    processed_at TIMESTAMPTZ,
    error_message TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_evt_queue_instance ON platform_event_queue(instance_id, state, created_at DESC);

CREATE TABLE platform_script_action (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    event_name VARCHAR(120) NOT NULL,
    script TEXT NOT NULL DEFAULT '',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_script_action_instance ON platform_script_action(instance_id, event_name);
