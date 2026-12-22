ALTER TABLE student_profile ADD COLUMN ledger_version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE session_check_in
    ADD COLUMN reported_remaining_minutes INT,
    ADD COLUMN input_version BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN ledger_version BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_check_in_reported_remaining CHECK (
      reported_remaining_minutes IS NULL OR
      (outcome = 'PARTIALLY_COMPLETED' AND reported_remaining_minutes >= 0)),
    ADD INDEX ix_check_in_owner_plan_recorded(owner_id,plan_id,recorded_at);

CREATE TABLE weekly_progress_snapshot (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    plan_id BIGINT NOT NULL,
    as_of DATETIME(6) NOT NULL,
    ledger_version BIGINT NOT NULL,
    snapshot_json JSON NOT NULL,
    CONSTRAINT uk_progress_snapshot_plan UNIQUE(plan_id),
    CONSTRAINT fk_progress_snapshot_plan FOREIGN KEY(owner_id,plan_id)
        REFERENCES weekly_study_plan(owner_id,id),
    CONSTRAINT ck_progress_snapshot_version CHECK(ledger_version >= 0)
) ENGINE=InnoDB;
