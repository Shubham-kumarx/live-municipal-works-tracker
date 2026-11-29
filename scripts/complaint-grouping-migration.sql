-- Back up and inspect the database before applying. No existing rows are changed.
ALTER TABLE complaints ADD COLUMN IF NOT EXISTS duplicate_of_id bigint REFERENCES complaints(id);
ALTER TABLE complaints ADD COLUMN IF NOT EXISTS link_source varchar(16);
CREATE INDEX IF NOT EXISTS idx_complaints_duplicate_of ON complaints(duplicate_of_id);
ALTER TABLE complaints ADD COLUMN IF NOT EXISTS automatic_match_blocked boolean NOT NULL DEFAULT false;
