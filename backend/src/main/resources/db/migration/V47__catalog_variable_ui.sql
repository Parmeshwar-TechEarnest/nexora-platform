CREATE TABLE catalog_ui_policy (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    item_id UUID NOT NULL REFERENCES catalog_item (id),
    when_field VARCHAR(200) NOT NULL,
    when_value VARCHAR(200) NOT NULL,
    conditions_json TEXT NOT NULL,
    then_field VARCHAR(200) NOT NULL,
    effect VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_catalog_ui_policy_item ON catalog_ui_policy (item_id);

CREATE TABLE catalog_client_script (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    item_id UUID NOT NULL REFERENCES catalog_item (id),
    name VARCHAR(120) NOT NULL,
    when_type VARCHAR(20) NOT NULL,
    field_name VARCHAR(200),
    script TEXT NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_catalog_client_script_item ON catalog_client_script (item_id);
