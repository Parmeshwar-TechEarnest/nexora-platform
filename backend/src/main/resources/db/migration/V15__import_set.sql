CREATE TABLE import_set (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    target_table_id UUID NOT NULL REFERENCES data_table (id),
    name VARCHAR(200) NOT NULL,
    created_by UUID NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_import_set_instance ON import_set (instance_id);

CREATE TABLE import_row (
    id UUID PRIMARY KEY,
    import_set_id UUID NOT NULL REFERENCES import_set (id),
    position INTEGER NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_import_row_set ON import_row (import_set_id);

CREATE TABLE import_column_map (
    id UUID PRIMARY KEY,
    import_set_id UUID NOT NULL REFERENCES import_set (id),
    source_column VARCHAR(200) NOT NULL,
    target_field VARCHAR(63) NOT NULL
);

CREATE UNIQUE INDEX idx_import_map_source ON import_column_map (import_set_id, source_column);

CREATE TABLE import_result (
    id UUID PRIMARY KEY,
    import_row_id UUID NOT NULL UNIQUE REFERENCES import_row (id),
    status VARCHAR(20) NOT NULL,
    message TEXT NOT NULL,
    record_id UUID,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
