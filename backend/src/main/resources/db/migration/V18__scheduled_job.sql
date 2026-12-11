CREATE TABLE scheduled_job (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance (id),
    name VARCHAR(80) NOT NULL,
    hour INTEGER NOT NULL,
    minute INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_scheduled_job_instance ON scheduled_job (instance_id);

CREATE TABLE scheduled_job_run (
    id UUID PRIMARY KEY,
    job_id UUID NOT NULL REFERENCES scheduled_job (id),
    job_name VARCHAR(80) NOT NULL,
    ran_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_scheduled_job_run_job ON scheduled_job_run (job_id);
