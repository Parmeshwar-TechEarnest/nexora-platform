CREATE TABLE knowledge_base (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    name VARCHAR(200) NOT NULL,
    detail TEXT NOT NULL DEFAULT '',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_knowledge_base_name UNIQUE (instance_id, name)
);

CREATE INDEX idx_knowledge_base_instance ON knowledge_base (instance_id);

CREATE TABLE knowledge_category (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    knowledge_base_id UUID NOT NULL REFERENCES knowledge_base (id),
    name VARCHAR(200) NOT NULL,
    detail TEXT NOT NULL DEFAULT '',
    position INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_knowledge_category UNIQUE (knowledge_base_id, name)
);

CREATE INDEX idx_knowledge_category_base ON knowledge_category (knowledge_base_id);

CREATE TABLE knowledge_article (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    knowledge_base_id UUID NOT NULL REFERENCES knowledge_base (id),
    category_id UUID REFERENCES knowledge_category (id),
    number VARCHAR(40) NOT NULL,
    title VARCHAR(200) NOT NULL,
    body TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_knowledge_article_number UNIQUE (instance_id, number)
);

CREATE INDEX idx_knowledge_article_base ON knowledge_article (knowledge_base_id);
CREATE INDEX idx_knowledge_article_category ON knowledge_article (category_id);
