CREATE TABLE api_key (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    user_id UUID NOT NULL REFERENCES platform_user (id),
    name VARCHAR(120) NOT NULL,
    token_prefix VARCHAR(24) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    created_by UUID NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    last_used_at TIMESTAMP WITH TIME ZONE,
    revoked_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_api_key_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_api_key_instance ON api_key (instance_id, created_at DESC);
CREATE INDEX idx_api_key_user ON api_key (user_id);
