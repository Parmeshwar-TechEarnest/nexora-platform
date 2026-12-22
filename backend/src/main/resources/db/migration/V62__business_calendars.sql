CREATE TABLE platform_business_calendar (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    timezone VARCHAR(64) NOT NULL DEFAULT 'UTC',
    work_days VARCHAR(64) NOT NULL DEFAULT 'MON,TUE,WED,THU,FRI',
    start_hour INT NOT NULL DEFAULT 9,
    end_hour INT NOT NULL DEFAULT 17,
    holidays_csv TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_bus_cal_instance ON platform_business_calendar(instance_id);
