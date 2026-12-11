ALTER TABLE package_version ADD COLUMN release_track VARCHAR(20) NOT NULL DEFAULT 'STABLE';
ALTER TABLE customer_instance ADD COLUMN release_track VARCHAR(20) NOT NULL DEFAULT 'STABLE';

CREATE TABLE package_upgrade_event (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    application_code VARCHAR(50) NOT NULL,
    from_version INTEGER NOT NULL,
    to_version INTEGER NOT NULL,
    release_track VARCHAR(20) NOT NULL,
    created_by UUID NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_package_upgrade_event_instance ON package_upgrade_event (instance_id, created_at DESC);
