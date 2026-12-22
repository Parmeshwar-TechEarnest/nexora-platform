CREATE TABLE platform_cmdb_relationship (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    from_table_id UUID NOT NULL,
    from_record_id UUID NOT NULL,
    from_label VARCHAR(160) NOT NULL DEFAULT '',
    relationship_type VARCHAR(60) NOT NULL,
    to_table_id UUID NOT NULL,
    to_record_id UUID NOT NULL,
    to_label VARCHAR(160) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_cmdb_rel_instance ON platform_cmdb_relationship(instance_id);
