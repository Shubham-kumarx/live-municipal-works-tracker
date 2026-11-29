-- Add the issue ward without changing historical complaints; null retains the reporter's ward.
ALTER TABLE complaints ADD COLUMN IF NOT EXISTS ward_id bigint REFERENCES wards(id);
CREATE INDEX IF NOT EXISTS idx_complaints_issue_ward ON complaints(ward_id);
