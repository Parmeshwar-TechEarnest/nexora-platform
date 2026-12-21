CREATE TABLE flow_error_log (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    definition_id UUID NOT NULL REFERENCES behavior_definition (id),
    table_id UUID NOT NULL REFERENCES data_table (id),
    record_id UUID NOT NULL,
    actor_id UUID NOT NULL REFERENCES platform_user (id),
    step_index INTEGER NOT NULL,
    action VARCHAR(20) NOT NULL,
    error_message TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_flow_error_log_definition
    ON flow_error_log (instance_id, definition_id, created_at DESC);
