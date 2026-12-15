CREATE TABLE knowledge_audience (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    target_kind VARCHAR(20) NOT NULL,
    target_id UUID NOT NULL,
    subject_kind VARCHAR(20) NOT NULL,
    role_name VARCHAR(50),
    group_id UUID REFERENCES platform_group (id),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_knowledge_audience_target ON knowledge_audience (target_kind, target_id);
CREATE INDEX idx_knowledge_audience_instance ON knowledge_audience (instance_id);
