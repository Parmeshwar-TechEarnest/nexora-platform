ALTER TABLE platform_user ADD COLUMN email VARCHAR(200);
ALTER TABLE platform_user ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE platform_user ADD COLUMN manager_id UUID REFERENCES platform_user (id);

UPDATE platform_user SET email = username || '@local' WHERE email IS NULL;
ALTER TABLE platform_user ALTER COLUMN email SET NOT NULL;

ALTER TABLE platform_user DROP CONSTRAINT uq_platform_user_username;
ALTER TABLE platform_user ADD CONSTRAINT uq_platform_user_instance_username UNIQUE (instance_id, username);

CREATE TABLE role_definition (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    code VARCHAR(50) NOT NULL,
    name VARCHAR(100) NOT NULL,
    CONSTRAINT uq_role_instance_code UNIQUE (instance_id, code)
);

CREATE TABLE person_role (
    user_id UUID NOT NULL REFERENCES platform_user (id),
    role_id UUID NOT NULL REFERENCES role_definition (id),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE group_role (
    group_id UUID NOT NULL REFERENCES platform_group (id),
    role_id UUID NOT NULL REFERENCES role_definition (id),
    PRIMARY KEY (group_id, role_id)
);
