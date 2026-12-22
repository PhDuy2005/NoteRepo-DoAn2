CREATE TABLE session_check_in (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    plan_id BIGINT NOT NULL,
    logical_session_id BIGINT NOT NULL,
    executed_allocation_id BIGINT NOT NULL,
    outcome VARCHAR(24) NOT NULL,
    actual_minutes INT NOT NULL,
    credited_minutes INT NOT NULL,
    remaining_before INT NOT NULL,
    remaining_after INT NOT NULL,
    note VARCHAR(500),
    recorded_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_check_in_logical UNIQUE(logical_session_id),
    CONSTRAINT uk_check_in_allocation UNIQUE(executed_allocation_id),
    CONSTRAINT fk_check_in_allocation FOREIGN KEY(owner_id, plan_id, logical_session_id, executed_allocation_id)
        REFERENCES plan_session(owner_id, plan_id, logical_session_id, id),
    CONSTRAINT ck_check_in_outcome CHECK(outcome IN ('COMPLETED', 'PARTIALLY_COMPLETED', 'MISSED')),
    CONSTRAINT ck_check_in_credit CHECK(actual_minutes >= credited_minutes AND credited_minutes >= 0
        AND remaining_after = remaining_before - credited_minutes AND remaining_after >= 0),
    INDEX ix_check_in_owner_recorded(owner_id, recorded_at)
) ENGINE=InnoDB;
