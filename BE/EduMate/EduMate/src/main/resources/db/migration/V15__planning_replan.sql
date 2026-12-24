ALTER TABLE planning_run
 ADD COLUMN mode VARCHAR(16) NOT NULL DEFAULT 'GENERATE',
 ADD COLUMN accepted_base_revision_id BIGINT NULL,
 ADD COLUMN accepted_input_version BIGINT NULL,
 ADD COLUMN replan_outcome VARCHAR(40) NULL,
 ADD COLUMN replan_warnings_json JSON NULL,
 ADD COLUMN replan_revision_id BIGINT GENERATED ALWAYS AS (CASE WHEN mode = 'REPLAN' THEN revision_id ELSE NULL END) STORED,
 ADD CONSTRAINT ck_run_mode CHECK (mode IN ('GENERATE','REPLAN')),
 ADD CONSTRAINT fk_run_accepted_base FOREIGN KEY (accepted_base_revision_id) REFERENCES plan_revision(id),
 ADD UNIQUE INDEX uk_run_replan_revision (replan_revision_id),
 ADD INDEX ix_run_lane (owner_id,week_start,status,deadline_at);

ALTER TABLE busy_block ADD COLUMN replan_one_off_create_version BIGINT NULL;
ALTER TABLE weekly_study_plan ADD CONSTRAINT uk_plan_owner_week_id UNIQUE(owner_id,week_start,id);

CREATE TABLE planning_run_replan_signal (
 run_id BIGINT NOT NULL, signal_kind VARCHAR(16) NOT NULL, source_id BIGINT NOT NULL,
 PRIMARY KEY (run_id,signal_kind,source_id),
 CONSTRAINT fk_replan_signal_run FOREIGN KEY (run_id) REFERENCES planning_run(id),
 CONSTRAINT ck_replan_signal_kind CHECK (signal_kind IN ('MISSED','ONE_OFF'))
) ENGINE=InnoDB;

CREATE TABLE weekly_replan_signal_ack (
 owner_id BIGINT NOT NULL, week_start DATE NOT NULL, signal_kind VARCHAR(16) NOT NULL,
 source_id BIGINT NOT NULL, plan_id BIGINT NOT NULL, applied_revision_id BIGINT NOT NULL,
 PRIMARY KEY(owner_id,week_start,signal_kind,source_id),
 CONSTRAINT fk_replan_ack_plan FOREIGN KEY(owner_id,week_start,plan_id) REFERENCES weekly_study_plan(owner_id,week_start,id),
 CONSTRAINT fk_replan_ack_revision FOREIGN KEY(owner_id,plan_id,applied_revision_id) REFERENCES plan_revision(owner_id,plan_id,id),
 CONSTRAINT ck_replan_ack_kind CHECK (signal_kind IN ('MISSED','ONE_OFF'))
) ENGINE=InnoDB;

-- Migration time is fixed for the cutover; expired jobs remain for W6 cleanup.
SET @w9_cutover_now = CURRENT_TIMESTAMP(6);
UPDATE planning_run r
JOIN (SELECT id FROM (SELECT id, ROW_NUMBER() OVER (PARTITION BY owner_id,week_start ORDER BY created_at,id) AS lane_order
 FROM planning_run WHERE status IN ('QUEUED','RUNNING') AND deadline_at > @w9_cutover_now) ranked
 WHERE lane_order > 1) duplicate_lane ON duplicate_lane.id = r.id
SET r.status = 'STALE', r.error_code = 'RUN_SUPERSEDED', r.claim_token = NULL,
 r.lease_until = NULL, r.updated_at = @w9_cutover_now,
 r.terminal_json = JSON_OBJECT('outcome','STALE','termination','RUN_SUPERSEDED','usageAvailable',false);
