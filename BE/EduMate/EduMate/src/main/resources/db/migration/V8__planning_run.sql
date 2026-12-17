CREATE TABLE planning_run (
 id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
 owner_id BIGINT NOT NULL,
 week_start DATE NOT NULL,
 idempotency_key VARCHAR(128) NOT NULL,
 status VARCHAR(16) NOT NULL,
 claim_token VARCHAR(36),
 lease_until DATETIME(6),
 deadline_at DATETIME(6) NOT NULL,
 revision_id BIGINT,
 error_code VARCHAR(64),
 created_at DATETIME(6) NOT NULL,
 updated_at DATETIME(6) NOT NULL,
 CONSTRAINT fk_run_owner FOREIGN KEY (owner_id) REFERENCES student_profile(user_id),
 CONSTRAINT uk_run_owner_key UNIQUE (owner_id,idempotency_key),
 CONSTRAINT fk_run_revision FOREIGN KEY (revision_id) REFERENCES plan_revision(id),
 CONSTRAINT ck_run_status CHECK (status IN ('QUEUED','RUNNING','SUCCEEDED','FAILED','STALE')),
 INDEX ix_run_queue (status,created_at),
 INDEX ix_run_deadline (status,deadline_at)
) ENGINE=InnoDB;
CREATE TABLE planning_queue_lock (id INT NOT NULL PRIMARY KEY) ENGINE=InnoDB;
INSERT INTO planning_queue_lock (id) VALUES (1);
