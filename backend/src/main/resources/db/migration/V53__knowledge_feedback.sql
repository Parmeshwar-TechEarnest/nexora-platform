ALTER TABLE knowledge_article
    ADD COLUMN view_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN helpful_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN not_helpful_count INTEGER NOT NULL DEFAULT 0;

CREATE TABLE knowledge_article_feedback (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    article_id UUID NOT NULL REFERENCES knowledge_article (id),
    user_id UUID NOT NULL REFERENCES platform_user (id),
    helpful BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_knowledge_article_feedback UNIQUE (article_id, user_id)
);

CREATE INDEX idx_knowledge_article_feedback_article ON knowledge_article_feedback (article_id);
CREATE INDEX idx_knowledge_article_views ON knowledge_article (instance_id, view_count DESC);
