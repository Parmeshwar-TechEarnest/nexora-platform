CREATE TABLE itsm_change_request (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    number VARCHAR(40) NOT NULL,
    short_description VARCHAR(255) NOT NULL,
    risk VARCHAR(24) NOT NULL DEFAULT 'MEDIUM',
    state VARCHAR(32) NOT NULL DEFAULT 'ASSESS',
    cab_approved_by VARCHAR(120) NOT NULL DEFAULT '',
    implementation_plan TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_itsm_change_instance ON itsm_change_request(instance_id, created_at DESC);

CREATE TABLE itsm_problem (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    number VARCHAR(40) NOT NULL,
    short_description VARCHAR(255) NOT NULL,
    root_cause TEXT NOT NULL DEFAULT '',
    workaround TEXT NOT NULL DEFAULT '',
    known_error BOOLEAN NOT NULL DEFAULT FALSE,
    state VARCHAR(32) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_itsm_problem_instance ON itsm_problem(instance_id, created_at DESC);

CREATE TABLE itsm_on_call_shift (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    team_name VARCHAR(120) NOT NULL,
    primary_agent VARCHAR(120) NOT NULL,
    backup_agent VARCHAR(120) NOT NULL DEFAULT '',
    shift_window VARCHAR(120) NOT NULL DEFAULT '24x7',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_itsm_oncall_instance ON itsm_on_call_shift(instance_id);
