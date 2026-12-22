CREATE TABLE platform_va_conversation (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL REFERENCES customer_instance(id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    topic VARCHAR(80) NOT NULL DEFAULT 'general',
    status VARCHAR(24) NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_va_conv_user ON platform_va_conversation(instance_id, user_id, updated_at DESC);

CREATE TABLE platform_va_message (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES platform_va_conversation(id) ON DELETE CASCADE,
    sender VARCHAR(16) NOT NULL,
    message TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_platform_va_msg_conv ON platform_va_message(conversation_id, created_at ASC);
