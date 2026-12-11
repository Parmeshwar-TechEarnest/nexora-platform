CREATE TABLE ui_policy (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL REFERENCES data_table (id),
    when_field VARCHAR(80) NOT NULL,
    when_value VARCHAR(200) NOT NULL,
    then_field VARCHAR(80) NOT NULL,
    effect VARCHAR(20) NOT NULL,
    created_at TIMESTAMP NOT NULL
);
