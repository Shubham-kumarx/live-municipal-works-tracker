-- Apply only after backing up the database, with psql --single-transaction
-- --set ON_ERROR_STOP=1. Existing and historical issue types remain accepted.
-- The replacement checks are transactional and validate all existing rows.
ALTER TABLE complaints
    DROP CONSTRAINT IF EXISTS complaints_ai_predicted_issue_type_check,
    ADD CONSTRAINT complaints_ai_predicted_issue_type_check CHECK (
        ai_predicted_issue_type IS NULL OR ai_predicted_issue_type IN (
            'DOMESTIC_TRASH', 'ILLEGAL_PARKING', 'DAMAGED_SIGN', 'POTHOLE',
            'ROAD_CRACK', 'GARBAGE_ACCUMULATION', 'WATERLOGGING',
            'DAMAGED_STREETLIGHT', 'OPEN_MANHOLE', 'OTHER'
        )
    ),
    DROP CONSTRAINT IF EXISTS complaints_final_issue_type_check,
    ADD CONSTRAINT complaints_final_issue_type_check CHECK (
        final_issue_type IN (
            'DOMESTIC_TRASH', 'ILLEGAL_PARKING', 'DAMAGED_SIGN', 'POTHOLE',
            'ROAD_CRACK', 'GARBAGE_ACCUMULATION', 'WATERLOGGING',
            'DAMAGED_STREETLIGHT', 'OPEN_MANHOLE', 'OTHER'
        )
    );
