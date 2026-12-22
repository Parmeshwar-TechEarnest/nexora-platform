CREATE TABLE hr_attendance_log (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    username VARCHAR(120) NOT NULL,
    work_date DATE NOT NULL,
    check_in_at TIMESTAMPTZ,
    check_out_at TIMESTAMPTZ,
    status VARCHAR(24) NOT NULL DEFAULT 'CHECKED_IN',
    note TEXT NOT NULL DEFAULT ''
);

CREATE INDEX idx_hr_att_user_date ON hr_attendance_log(instance_id, user_id, work_date DESC);

CREATE TABLE hr_leave_request (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    username VARCHAR(120) NOT NULL,
    leave_type VARCHAR(32) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    reason TEXT NOT NULL DEFAULT '',
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    reviewed_by VARCHAR(120) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_hr_leave_instance ON hr_leave_request(instance_id, created_at DESC);

CREATE TABLE hr_attendance_regularization (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    username VARCHAR(120) NOT NULL,
    work_date DATE NOT NULL,
    requested_check_in VARCHAR(16) NOT NULL,
    requested_check_out VARCHAR(16) NOT NULL,
    reason TEXT NOT NULL DEFAULT '',
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_hr_reg_instance ON hr_attendance_regularization(instance_id, created_at DESC);
