CREATE TABLE service_catalog (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    application_code VARCHAR(50) NOT NULL,
    name VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_service_catalog UNIQUE (instance_id, application_code, name)
);

CREATE TABLE catalog_item (
    id UUID PRIMARY KEY,
    catalog_id UUID NOT NULL REFERENCES service_catalog (id),
    name VARCHAR(200) NOT NULL,
    detail TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_catalog_item UNIQUE (catalog_id, name)
);

CREATE TABLE catalog_question (
    id UUID PRIMARY KEY,
    item_id UUID NOT NULL REFERENCES catalog_item (id),
    label VARCHAR(200) NOT NULL,
    field_type VARCHAR(20) NOT NULL,
    required BOOLEAN NOT NULL,
    choices TEXT,
    position INTEGER NOT NULL
);

CREATE TABLE catalog_fulfillment (
    id UUID PRIMARY KEY,
    item_id UUID NOT NULL REFERENCES catalog_item (id),
    short_description VARCHAR(200) NOT NULL,
    assignment_group VARCHAR(200) NOT NULL,
    position INTEGER NOT NULL
);
