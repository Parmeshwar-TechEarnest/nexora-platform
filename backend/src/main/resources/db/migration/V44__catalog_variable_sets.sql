CREATE TABLE catalog_variable_set (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    name VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_catalog_variable_set UNIQUE (instance_id, name)
);

CREATE TABLE catalog_variable_set_question (
    id UUID PRIMARY KEY,
    set_id UUID NOT NULL REFERENCES catalog_variable_set (id) ON DELETE CASCADE,
    label VARCHAR(200) NOT NULL,
    field_type VARCHAR(20) NOT NULL,
    required BOOLEAN NOT NULL,
    choices TEXT,
    reference_table VARCHAR(200),
    position INTEGER NOT NULL
);

CREATE TABLE catalog_item_variable_set (
    item_id UUID NOT NULL REFERENCES catalog_item (id) ON DELETE CASCADE,
    set_id UUID NOT NULL REFERENCES catalog_variable_set (id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    PRIMARY KEY (item_id, set_id)
);

CREATE INDEX idx_catalog_item_variable_set_set ON catalog_item_variable_set (set_id);
