CREATE TABLE saved_report (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    created_by UUID NOT NULL,
    table_id UUID NOT NULL REFERENCES data_table (id),
    name VARCHAR(80) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (instance_id, name)
);

CREATE INDEX idx_saved_report_instance ON saved_report (instance_id, name);
