CREATE TABLE platform_vtb_board (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    table_id UUID NOT NULL,
    lane_field VARCHAR(80) NOT NULL DEFAULT 'state',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_vtb_board_instance ON platform_vtb_board(instance_id);
