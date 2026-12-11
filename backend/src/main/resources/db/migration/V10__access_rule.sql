CREATE TABLE access_rule (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL REFERENCES data_table (id),
    operation VARCHAR(20) NOT NULL,
    decision VARCHAR(10) NOT NULL,
    subject_kind VARCHAR(10) NOT NULL,
    role_name VARCHAR(50),
    group_id UUID REFERENCES platform_group (id),
    field_name VARCHAR(100),
    row_condition VARCHAR(40),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_access_rule_table ON access_rule (table_id);
