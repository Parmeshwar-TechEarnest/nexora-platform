ALTER TABLE ui_policy ADD COLUMN conditions_json TEXT;

UPDATE ui_policy
SET conditions_json = json_build_array(
	json_build_object('field', when_field, 'operator', 'is', 'value', when_value)
)::text
WHERE conditions_json IS NULL;

ALTER TABLE ui_policy ALTER COLUMN conditions_json SET NOT NULL;
