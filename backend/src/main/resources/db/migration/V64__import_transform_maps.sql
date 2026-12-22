CREATE TABLE platform_transform_map (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    target_table_id UUID NOT NULL,
    coalesce_field VARCHAR(80) NOT NULL DEFAULT '',
    field_mappings_json TEXT NOT NULL DEFAULT '{}',
    on_before_script TEXT NOT NULL DEFAULT '',
    schedule_cron VARCHAR(64) NOT NULL DEFAULT '',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_transform_map_instance ON platform_transform_map(instance_id);
