CREATE TABLE operator_user (
    id UUID PRIMARY KEY,
    username VARCHAR(100) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_operator_user_username UNIQUE (username)
);

CREATE TABLE client_account (
    id UUID PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

ALTER TABLE customer_instance
    ADD COLUMN client_id UUID REFERENCES client_account (id);

CREATE TABLE installed_application (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    code VARCHAR(50) NOT NULL,
    installed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_installed_application UNIQUE (instance_id, code)
);
