ALTER TABLE customer_instance
    ADD COLUMN environment VARCHAR(20) NOT NULL DEFAULT 'PRODUCTION';

CREATE TABLE update_set (
    id UUID PRIMARY KEY,
    client_id UUID NOT NULL REFERENCES client_account (id),
    source_instance_id UUID NOT NULL REFERENCES customer_instance (id),
    name VARCHAR(200) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_update_set_client ON update_set (client_id);

CREATE TABLE update_set_change (
    id UUID PRIMARY KEY,
    update_set_id UUID NOT NULL REFERENCES update_set (id),
    kind VARCHAR(20) NOT NULL,
    target VARCHAR(200) NOT NULL,
    detail TEXT NOT NULL,
    position INTEGER NOT NULL
);

CREATE INDEX idx_update_set_change_set ON update_set_change (update_set_id);
