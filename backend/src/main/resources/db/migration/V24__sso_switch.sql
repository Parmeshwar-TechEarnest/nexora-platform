ALTER TABLE customer_instance ADD COLUMN sso_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE customer_instance ADD COLUMN identity_provider_address VARCHAR(200);
