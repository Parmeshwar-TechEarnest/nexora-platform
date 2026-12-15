ALTER TABLE catalog_question
    ADD COLUMN reference_table VARCHAR(200);

CREATE TABLE catalog_request_answer (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    request_record_id UUID NOT NULL,
    item_id UUID NOT NULL REFERENCES catalog_item (id),
    question_label VARCHAR(200) NOT NULL,
    field_type VARCHAR(20) NOT NULL,
    value TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_catalog_request_answer_request ON catalog_request_answer (request_record_id);
CREATE INDEX idx_catalog_request_answer_instance ON catalog_request_answer (instance_id);
