CREATE TABLE system_property (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    name VARCHAR(80) NOT NULL,
    value TEXT NOT NULL,
    description VARCHAR(300) NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE UNIQUE INDEX idx_system_property_name ON system_property (instance_id, name);
