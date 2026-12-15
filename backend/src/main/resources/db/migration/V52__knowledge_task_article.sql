CREATE TABLE knowledge_task_article (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    table_id UUID NOT NULL REFERENCES data_table (id),
    record_id UUID NOT NULL,
    article_id UUID NOT NULL REFERENCES knowledge_article (id),
    created_at TIMESTAMPTZ NOT NULL,
    created_by UUID REFERENCES platform_user (id),
    CONSTRAINT uq_knowledge_task_article UNIQUE (table_id, record_id, article_id)
);

CREATE INDEX idx_knowledge_task_article_record ON knowledge_task_article (table_id, record_id);
CREATE INDEX idx_knowledge_task_article_article ON knowledge_task_article (article_id);
