ALTER TABLE data_table ADD COLUMN extends_table_id UUID REFERENCES data_table (id);
ALTER TABLE data_table ADD COLUMN storage_name VARCHAR(63);

UPDATE data_table
SET storage_name = 'tbl_' || replace(id::text, '-', '')
WHERE storage_name IS NULL;

ALTER TABLE data_table ALTER COLUMN storage_name SET NOT NULL;
ALTER TABLE data_table ADD CONSTRAINT uq_data_table_storage UNIQUE (storage_name);

ALTER TABLE field_definition ADD COLUMN reference_table_id UUID REFERENCES data_table (id);
ALTER TABLE field_definition ADD COLUMN journal_kind VARCHAR(20);

CREATE TABLE choice (
    id UUID PRIMARY KEY,
    field_id UUID NOT NULL REFERENCES field_definition (id),
    value VARCHAR(200) NOT NULL,
    label VARCHAR(200) NOT NULL,
    choice_position INTEGER NOT NULL,
    CONSTRAINT uq_choice_value UNIQUE (field_id, value)
);

CREATE TABLE record_journal (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL REFERENCES data_table (id),
    record_id UUID NOT NULL,
    field_name VARCHAR(100) NOT NULL,
    body TEXT NOT NULL,
    created_by UUID NOT NULL REFERENCES platform_user (id),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_record_journal_record ON record_journal (table_id, record_id, field_name);
