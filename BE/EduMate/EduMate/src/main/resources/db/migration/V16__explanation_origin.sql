ALTER TABLE plan_session ADD COLUMN explanation_origin_revision_id BIGINT NULL;
ALTER TABLE plan_revision ADD COLUMN manual_parent_revision_id BIGINT NULL;
ALTER TABLE plan_revision ADD COLUMN manual_changed_logical_session_id BIGINT NULL;
