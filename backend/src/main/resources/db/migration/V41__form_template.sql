CREATE TABLE form_template (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL,
    user_id UUID NOT NULL,
    table_id UUID NOT NULL REFERENCES data_table (id),
    name VARCHAR(80) NOT NULL,
    field_values TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE UNIQUE INDEX form_template_user_table_name_uidx ON form_template (user_id, table_id, lower(name));
