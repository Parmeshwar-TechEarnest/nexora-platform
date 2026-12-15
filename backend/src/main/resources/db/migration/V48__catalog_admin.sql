CREATE TABLE catalog_category (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    catalog_id UUID NOT NULL REFERENCES service_catalog (id),
    name VARCHAR(200) NOT NULL,
    detail TEXT NOT NULL DEFAULT '',
    position INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_catalog_category UNIQUE (catalog_id, name)
);

CREATE INDEX idx_catalog_category_catalog ON catalog_category (catalog_id);

ALTER TABLE catalog_item
    ADD COLUMN category_id UUID REFERENCES catalog_category (id);

CREATE INDEX idx_catalog_item_category ON catalog_item (category_id);

CREATE TABLE catalog_item_availability (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    item_id UUID NOT NULL REFERENCES catalog_item (id),
    subject_kind VARCHAR(20) NOT NULL,
    role_name VARCHAR(50),
    group_id UUID REFERENCES platform_group (id),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_catalog_item_availability_item ON catalog_item_availability (item_id);
