CREATE TABLE record_tag (
    id UUID PRIMARY KEY,
    instance_id UUID NOT NULL,
    table_id UUID NOT NULL REFERENCES data_table (id),
    name VARCHAR(40) NOT NULL,
    created_by UUID NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE UNIQUE INDEX record_tag_table_name_uidx ON record_tag (table_id, lower(name));

CREATE TABLE record_tag_link (
    tag_id UUID NOT NULL REFERENCES record_tag (id) ON DELETE CASCADE,
    record_id UUID NOT NULL,
    tagged_by UUID NOT NULL,
    tagged_at TIMESTAMP NOT NULL,
    PRIMARY KEY (tag_id, record_id)
);

CREATE INDEX record_tag_link_record_idx ON record_tag_link (record_id);
CREATE INDEX record_tag_link_tag_idx ON record_tag_link (tag_id);
