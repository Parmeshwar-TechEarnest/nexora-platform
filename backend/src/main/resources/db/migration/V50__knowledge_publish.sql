ALTER TABLE knowledge_article
    ADD COLUMN state VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    ADD COLUMN version INTEGER NOT NULL DEFAULT 0;

UPDATE knowledge_article SET state = 'DRAFT', version = 0 WHERE state IS NULL OR version IS NULL;

CREATE INDEX idx_knowledge_article_state ON knowledge_article (instance_id, state);

CREATE TABLE knowledge_article_version (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    article_id UUID NOT NULL REFERENCES knowledge_article (id),
    version INTEGER NOT NULL,
    title VARCHAR(200) NOT NULL,
    body TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_knowledge_article_version UNIQUE (article_id, version)
);

CREATE INDEX idx_knowledge_article_version_article ON knowledge_article_version (article_id);
