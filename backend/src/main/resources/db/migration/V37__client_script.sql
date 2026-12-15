CREATE TABLE client_script (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL REFERENCES data_table (id),
    name VARCHAR(120) NOT NULL,
    when_type VARCHAR(20) NOT NULL,
    field_name VARCHAR(80),
    script TEXT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_client_script_table ON client_script (table_id);
