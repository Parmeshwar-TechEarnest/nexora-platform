CREATE TABLE catalog_record_producer (
    item_id UUID PRIMARY KEY REFERENCES catalog_item (id) ON DELETE CASCADE,
    target_table VARCHAR(200) NOT NULL
);

CREATE TABLE catalog_producer_mapping (
    id UUID PRIMARY KEY,
    item_id UUID NOT NULL REFERENCES catalog_item (id) ON DELETE CASCADE,
    source_kind VARCHAR(40) NOT NULL,
    source_value VARCHAR(500),
    target_field VARCHAR(100) NOT NULL,
    position INTEGER NOT NULL
);

CREATE INDEX idx_catalog_producer_mapping_item ON catalog_producer_mapping (item_id);
