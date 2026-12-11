CREATE TABLE outbound_endpoint (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    name VARCHAR(80) NOT NULL,
    address VARCHAR(200) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (instance_id, name)
);

CREATE INDEX idx_outbound_endpoint_instance ON outbound_endpoint (instance_id);

CREATE TABLE outbound_call (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    endpoint_id UUID REFERENCES outbound_endpoint (id) ON DELETE SET NULL,
    endpoint_name VARCHAR(80) NOT NULL,
    address VARCHAR(200) NOT NULL,
    table_label VARCHAR(80) NOT NULL,
    record_number VARCHAR(40) NOT NULL,
    succeeded BOOLEAN NOT NULL,
    status_code INTEGER,
    detail VARCHAR(200),
    called_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_outbound_call_instance ON outbound_call (instance_id, called_at DESC);
