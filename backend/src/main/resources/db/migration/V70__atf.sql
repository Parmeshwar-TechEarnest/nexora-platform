CREATE TABLE platform_atf_suite (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    table_id UUID NOT NULL,
    assert_min_records INT NOT NULL DEFAULT 0,
    last_status VARCHAR(24) NOT NULL DEFAULT 'NOT_RUN',
    last_message TEXT NOT NULL DEFAULT '',
    last_run_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_atf_instance ON platform_atf_suite(instance_id);
