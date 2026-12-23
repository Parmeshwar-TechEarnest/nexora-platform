CREATE TABLE platform_assignment_rule (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    table_id UUID NOT NULL,
    condition_field VARCHAR(80) NOT NULL DEFAULT '',
    condition_value VARCHAR(120) NOT NULL DEFAULT '',
    strategy VARCHAR(32) NOT NULL DEFAULT 'ROUND_ROBIN',
    target_group VARCHAR(120) NOT NULL DEFAULT '',
    required_skill VARCHAR(80) NOT NULL DEFAULT '',
    priority_order INT NOT NULL DEFAULT 100,
    last_assigned_user VARCHAR(120) NOT NULL DEFAULT '',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_assign_rule_instance ON platform_assignment_rule(instance_id, priority_order ASC);
