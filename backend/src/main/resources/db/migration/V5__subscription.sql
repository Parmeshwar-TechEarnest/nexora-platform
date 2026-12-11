CREATE TABLE client_subscription (
    id UUID PRIMARY KEY,
    client_id UUID NOT NULL UNIQUE REFERENCES client_account (id),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE subscription_product (
    subscription_id UUID NOT NULL REFERENCES client_subscription (id),
    code VARCHAR(50) NOT NULL,
    PRIMARY KEY (subscription_id, code)
);
