CREATE TABLE platform_role_inheritance (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    parent_role VARCHAR(80) NOT NULL,
    child_role VARCHAR(80) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_role_inh_instance ON platform_role_inheritance(instance_id);

CREATE TABLE platform_impersonation_audit (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    admin_user_id UUID NOT NULL,
    admin_username VARCHAR(120) NOT NULL,
    target_user_id UUID NOT NULL,
    target_username VARCHAR(120) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ended_at TIMESTAMPTZ
);

CREATE INDEX idx_platform_imp_audit_instance ON platform_impersonation_audit(instance_id, started_at DESC);

CREATE TABLE platform_temp_permission (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    role_name VARCHAR(80) NOT NULL,
    table_id UUID,
    expires_at TIMESTAMPTZ NOT NULL,
    granted_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_temp_perm_instance ON platform_temp_permission(instance_id, user_id);
