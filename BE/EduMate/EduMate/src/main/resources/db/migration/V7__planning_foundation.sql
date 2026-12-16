CREATE TABLE weekly_study_plan (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_id BIGINT NOT NULL, week_start DATE NOT NULL,
 active_revision_id BIGINT, draft_revision_id BIGINT, next_revision_no INT NOT NULL DEFAULT 1,
 created_at DATETIME(6) NOT NULL, updated_at DATETIME(6) NOT NULL,
 CONSTRAINT fk_plan_owner FOREIGN KEY (owner_id) REFERENCES student_profile(user_id),
 CONSTRAINT uk_plan_owner_week UNIQUE(owner_id, week_start), CONSTRAINT uk_plan_owner_id UNIQUE(owner_id,id),
 CONSTRAINT ck_plan_next_revision CHECK(next_revision_no > 0)
) ENGINE=InnoDB;
CREATE TABLE plan_revision (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_id BIGINT NOT NULL, plan_id BIGINT NOT NULL,
 revision_no INT NOT NULL, state VARCHAR(16) NOT NULL, source VARCHAR(24) NOT NULL,
 base_active_revision_id BIGINT, input_version BIGINT NOT NULL, cutoff_at DATETIME(6) NOT NULL,
 created_at DATETIME(6) NOT NULL, applied_at DATETIME(6), summary_json JSON,
 rules_version VARCHAR(64) NOT NULL, zone_id VARCHAR(64) NOT NULL,
 CONSTRAINT uk_revision_number UNIQUE(plan_id,revision_no), CONSTRAINT uk_revision_owner_plan_id UNIQUE(owner_id,plan_id,id),
 CONSTRAINT fk_revision_plan FOREIGN KEY(owner_id,plan_id) REFERENCES weekly_study_plan(owner_id,id),
 CONSTRAINT fk_revision_base FOREIGN KEY(owner_id,plan_id,base_active_revision_id) REFERENCES plan_revision(owner_id,plan_id,id),
 CONSTRAINT ck_revision_no CHECK(revision_no > 0), CONSTRAINT ck_revision_version CHECK(input_version >= 0),
 CONSTRAINT ck_revision_state CHECK(state IN ('DRAFT','ACTIVE','SUPERSEDED','DISCARDED')),
 CONSTRAINT ck_revision_source CHECK(source IN ('GENERATE','REPLAN','MANUAL_DRAFT','MANUAL_ACTIVE')),
 INDEX ix_revision_state(owner_id,plan_id,state)
) ENGINE=InnoDB;
ALTER TABLE weekly_study_plan ADD CONSTRAINT fk_plan_active FOREIGN KEY(owner_id,id,active_revision_id) REFERENCES plan_revision(owner_id,plan_id,id), ADD CONSTRAINT fk_plan_draft FOREIGN KEY(owner_id,id,draft_revision_id) REFERENCES plan_revision(owner_id,plan_id,id);
CREATE TABLE study_session (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_id BIGINT NOT NULL, plan_id BIGINT NOT NULL, created_at DATETIME(6) NOT NULL,
 CONSTRAINT uk_session_owner_plan_id UNIQUE(owner_id,plan_id,id),
 CONSTRAINT fk_session_plan FOREIGN KEY(owner_id,plan_id) REFERENCES weekly_study_plan(owner_id,id)
) ENGINE=InnoDB;
CREATE TABLE plan_session (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_id BIGINT NOT NULL, plan_id BIGINT NOT NULL, revision_id BIGINT NOT NULL,
 logical_session_id BIGINT NOT NULL, task_id BIGINT NOT NULL, start_at DATETIME(6) NOT NULL, end_at DATETIME(6) NOT NULL,
 pinned BOOLEAN NOT NULL, source VARCHAR(16) NOT NULL, reason_facts JSON, override_origin_allocation_id BIGINT, created_at DATETIME(6) NOT NULL,
 CONSTRAINT uk_allocation_revision_session UNIQUE(revision_id,logical_session_id),
 CONSTRAINT uk_allocation_owner_plan_session_id UNIQUE(owner_id,plan_id,logical_session_id,id), CONSTRAINT uk_allocation_owner_id UNIQUE(owner_id,id),
 CONSTRAINT fk_allocation_revision FOREIGN KEY(owner_id,plan_id,revision_id) REFERENCES plan_revision(owner_id,plan_id,id),
 CONSTRAINT fk_allocation_session FOREIGN KEY(owner_id,plan_id,logical_session_id) REFERENCES study_session(owner_id,plan_id,id),
 CONSTRAINT fk_allocation_task FOREIGN KEY(owner_id,task_id) REFERENCES academic_task(owner_id,id),
 CONSTRAINT fk_allocation_origin FOREIGN KEY(owner_id,override_origin_allocation_id) REFERENCES plan_session(owner_id,id),
 CONSTRAINT ck_allocation_interval CHECK(start_at < end_at), CONSTRAINT ck_allocation_source CHECK(source IN ('AI','RULE_BASED','MANUAL')),
 INDEX ix_allocation_revision_time(revision_id,start_at,end_at), INDEX ix_allocation_owner_task_time(owner_id,task_id,start_at)
) ENGINE=InnoDB;
CREATE TABLE plan_warning (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY, owner_id BIGINT NOT NULL, plan_id BIGINT NOT NULL, revision_id BIGINT NOT NULL,
 code VARCHAR(64) NOT NULL, severity VARCHAR(16) NOT NULL, task_id BIGINT, minutes INT, evidence_json JSON, created_at DATETIME(6) NOT NULL,
 CONSTRAINT fk_warning_revision FOREIGN KEY(owner_id,plan_id,revision_id) REFERENCES plan_revision(owner_id,plan_id,id),
 CONSTRAINT fk_warning_task FOREIGN KEY(owner_id,task_id) REFERENCES academic_task(owner_id,id),
 CONSTRAINT ck_warning_severity CHECK(severity IN ('INFO','WARNING','ERROR')), INDEX ix_warning_revision_code(revision_id,code)
) ENGINE=InnoDB;
