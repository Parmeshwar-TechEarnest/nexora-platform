CREATE TABLE personal_list_layout (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL,
    user_id UUID NOT NULL,
    table_id UUID NOT NULL REFERENCES data_table (id),
    columns TEXT NOT NULL,
    widths TEXT NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE UNIQUE INDEX personal_list_layout_user_table_uidx ON personal_list_layout (user_id, table_id);
