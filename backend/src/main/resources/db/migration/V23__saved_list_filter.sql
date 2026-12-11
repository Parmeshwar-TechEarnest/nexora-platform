CREATE TABLE saved_list_filter (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL,
    user_id UUID NOT NULL,
    table_id UUID NOT NULL REFERENCES data_table (id),
    name VARCHAR(80) NOT NULL,
    conditions TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL
);
