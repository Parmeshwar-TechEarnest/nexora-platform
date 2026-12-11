CREATE TABLE hr_service (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    code VARCHAR(80) NOT NULL,
    name VARCHAR(200) NOT NULL,
    description VARCHAR(500) NOT NULL,
    center VARCHAR(50) NOT NULL,
    restricted BOOLEAN NOT NULL,
    CONSTRAINT uq_hr_service_code UNIQUE (instance_id, code)
);

CREATE TABLE hr_case_counter (
    instance_id UUID PRIMARY KEY REFERENCES customer_instance (id),
    next_number INTEGER NOT NULL
);

CREATE TABLE hr_case (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    parent_id UUID REFERENCES hr_case (id),
    service_id UUID REFERENCES hr_service (id),
    case_number VARCHAR(20) NOT NULL,
    subject VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    state VARCHAR(30) NOT NULL,
    center VARCHAR(50) NOT NULL,
    restricted BOOLEAN NOT NULL,
    opened_by UUID NOT NULL REFERENCES platform_user (id),
    opened_for UUID NOT NULL REFERENCES platform_user (id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_hr_case_number UNIQUE (instance_id, case_number)
);

CREATE INDEX idx_hr_case_instance ON hr_case (instance_id);

CREATE TABLE hr_case_note (
    id UUID PRIMARY KEY,
    case_id UUID NOT NULL REFERENCES hr_case (id),
    author_id UUID NOT NULL REFERENCES platform_user (id),
    kind VARCHAR(20) NOT NULL,
    body TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_hr_case_note_case ON hr_case_note (case_id);
