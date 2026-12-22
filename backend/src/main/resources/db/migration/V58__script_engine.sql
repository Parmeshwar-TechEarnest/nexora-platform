CREATE TABLE platform_script_include (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    api_name VARCHAR(120) NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    script TEXT NOT NULL DEFAULT '',
    client_callable BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_script_include_instance ON platform_script_include(instance_id);

CREATE TABLE platform_script_log (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    source_type VARCHAR(40) NOT NULL,
    source_name VARCHAR(120) NOT NULL,
    level VARCHAR(16) NOT NULL,
    message TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_script_log_instance ON platform_script_log(instance_id, created_at DESC);
