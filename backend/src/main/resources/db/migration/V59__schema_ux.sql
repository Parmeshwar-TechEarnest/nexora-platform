CREATE TABLE platform_dictionary_override (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    table_id UUID NOT NULL,
    field_name VARCHAR(80) NOT NULL,
    override_label VARCHAR(120) NOT NULL DEFAULT '',
    default_value VARCHAR(255) NOT NULL DEFAULT '',
    mandatory BOOLEAN NOT NULL DEFAULT FALSE,
    read_only BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_dict_override_table ON platform_dictionary_override(instance_id, table_id);

CREATE TABLE platform_field_dependency (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    table_id UUID NOT NULL,
    controller_field VARCHAR(80) NOT NULL,
    controller_value VARCHAR(120) NOT NULL,
    dependent_field VARCHAR(80) NOT NULL,
    allowed_values TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_field_dep_table ON platform_field_dependency(instance_id, table_id);
