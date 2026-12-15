CREATE TABLE catalog_order_guide (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    name VARCHAR(200) NOT NULL,
    detail TEXT NOT NULL,
    shared_set_id UUID REFERENCES catalog_variable_set (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_catalog_order_guide UNIQUE (instance_id, name)
);

CREATE TABLE catalog_order_guide_item (
    guide_id UUID NOT NULL REFERENCES catalog_order_guide (id) ON DELETE CASCADE,
    item_id UUID NOT NULL REFERENCES catalog_item (id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    PRIMARY KEY (guide_id, item_id)
);

CREATE INDEX idx_catalog_order_guide_item_item ON catalog_order_guide_item (item_id);
