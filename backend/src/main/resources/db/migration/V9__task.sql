ALTER TABLE data_table ADD COLUMN table_kind VARCHAR(20) NOT NULL DEFAULT 'CUSTOM';
ALTER TABLE data_table ADD COLUMN extends_task BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE data_table ADD COLUMN number_prefix VARCHAR(10);

ALTER TABLE field_definition ADD COLUMN reference_target VARCHAR(20) NOT NULL DEFAULT 'TABLE';

CREATE TABLE task_counter (
    table_id UUID PRIMARY KEY REFERENCES data_table (id),
    next_number INTEGER NOT NULL
);

CREATE TABLE attachment (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL REFERENCES data_table (id),
    record_id UUID NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(200) NOT NULL,
    byte_size INTEGER NOT NULL,
    content BYTEA NOT NULL,
    created_by UUID NOT NULL REFERENCES platform_user (id),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_attachment_record ON attachment (table_id, record_id);

CREATE TABLE audit_entry (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL REFERENCES data_table (id),
    record_id UUID NOT NULL,
    field_name VARCHAR(100) NOT NULL,
    old_value TEXT,
    new_value TEXT,
    created_by UUID NOT NULL REFERENCES platform_user (id),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_audit_entry_record ON audit_entry (table_id, record_id);
