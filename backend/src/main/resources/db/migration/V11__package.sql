CREATE TABLE package_version (
    id UUID PRIMARY KEY,
    code VARCHAR(50) NOT NULL,
    version_number INTEGER NOT NULL,
    name VARCHAR(200) NOT NULL,
    description VARCHAR(500) NOT NULL,
    definition TEXT NOT NULL,
    published_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_package_version UNIQUE (code, version_number)
);

ALTER TABLE installed_application
    ADD COLUMN version_number INTEGER NOT NULL DEFAULT 0;

CREATE TABLE package_artifact (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    application_code VARCHAR(50) NOT NULL,
    kind VARCHAR(30) NOT NULL,
    name VARCHAR(200) NOT NULL,
    detail TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_package_artifact_instance ON package_artifact (instance_id, application_code);
