CREATE TABLE platform_dashboard (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    created_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_dashboard_instance ON platform_dashboard(instance_id);

CREATE TABLE platform_dashboard_widget (
    id UUID PRIMARY KEY,
    dashboard_id UUID NOT NULL REFERENCES platform_dashboard(id) ON DELETE CASCADE,
    title VARCHAR(120) NOT NULL,
    widget_type VARCHAR(32) NOT NULL,
    table_id UUID NOT NULL,
    group_by_field VARCHAR(80) NOT NULL DEFAULT '',
    filter_json TEXT NOT NULL DEFAULT '',
    position INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_dashboard_widget_dash ON platform_dashboard_widget(dashboard_id, position);
