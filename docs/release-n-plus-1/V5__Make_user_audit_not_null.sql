-- NOT part of this release. Move to src/main/resources/db/migration in the NEXT release,
-- after every running instance already writes created_by / last_modified_by.
ALTER TABLE book ALTER COLUMN created_by SET NOT NULL;
ALTER TABLE book ALTER COLUMN last_modified_by SET NOT NULL;
