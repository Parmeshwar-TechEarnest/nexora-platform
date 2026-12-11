CREATE TABLE platform_group (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    name VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_platform_group_name UNIQUE (instance_id, name)
);

CREATE TABLE group_member (
    group_id UUID NOT NULL REFERENCES platform_group (id),
    user_id UUID NOT NULL REFERENCES platform_user (id),
    PRIMARY KEY (group_id, user_id)
);

CREATE TABLE platform_application (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    name VARCHAR(200) NOT NULL,
    slug VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_platform_application_slug UNIQUE (instance_id, slug)
);

CREATE TABLE data_table (
    id UUID PRIMARY KEY,
    application_id UUID NOT NULL REFERENCES platform_application (id),
    name VARCHAR(100) NOT NULL,
    label VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_data_table_name UNIQUE (application_id, name)
);

CREATE TABLE field_definition (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL REFERENCES data_table (id),
    name VARCHAR(100) NOT NULL,
    label VARCHAR(200) NOT NULL,
    field_type VARCHAR(30) NOT NULL,
    required BOOLEAN NOT NULL,
    field_position INTEGER NOT NULL,
    choices TEXT,
    CONSTRAINT uq_field_definition_name UNIQUE (table_id, name)
);

CREATE TABLE table_access (
    table_id UUID NOT NULL REFERENCES data_table (id),
    group_id UUID NOT NULL REFERENCES platform_group (id),
    PRIMARY KEY (table_id, group_id)
);

CREATE TABLE data_record (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL REFERENCES data_table (id),
    values_json TEXT NOT NULL,
    created_by UUID NOT NULL REFERENCES platform_user (id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_data_record_table ON data_record (table_id);
