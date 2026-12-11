ALTER TABLE platform_user
    ADD COLUMN mfa_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN mfa_secret VARCHAR(64),
    ADD COLUMN mfa_pending_secret VARCHAR(64);
