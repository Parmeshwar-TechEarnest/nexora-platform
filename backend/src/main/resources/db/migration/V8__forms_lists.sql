CREATE TABLE form_layout (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL UNIQUE REFERENCES data_table (id),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE form_section (
    id UUID PRIMARY KEY,
    form_id UUID NOT NULL REFERENCES form_layout (id),
    name VARCHAR(200) NOT NULL,
    section_position INTEGER NOT NULL,
    CONSTRAINT uq_form_section_name UNIQUE (form_id, name)
);

CREATE TABLE form_field (
    id UUID PRIMARY KEY,
    section_id UUID NOT NULL REFERENCES form_section (id),
    field_id UUID NOT NULL REFERENCES field_definition (id),
    field_position INTEGER NOT NULL,
    CONSTRAINT uq_form_field UNIQUE (section_id, field_id)
);

CREATE TABLE list_layout (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL UNIQUE REFERENCES data_table (id),
    sort_field_id UUID REFERENCES field_definition (id),
    sort_direction VARCHAR(4) NOT NULL,
    filter_field_id UUID REFERENCES field_definition (id),
    filter_value VARCHAR(500)
);

CREATE TABLE list_column (
    id UUID PRIMARY KEY,
    list_id UUID NOT NULL REFERENCES list_layout (id),
    field_id UUID NOT NULL REFERENCES field_definition (id),
    column_position INTEGER NOT NULL,
    CONSTRAINT uq_list_column UNIQUE (list_id, field_id)
);

CREATE TABLE related_list (
    id UUID PRIMARY KEY,
    table_id UUID NOT NULL REFERENCES data_table (id),
    label VARCHAR(200) NOT NULL,
    related_table_id UUID NOT NULL REFERENCES data_table (id),
    reference_field_id UUID NOT NULL REFERENCES field_definition (id),
    list_position INTEGER NOT NULL,
    CONSTRAINT uq_related_list_label UNIQUE (table_id, label)
);
