CREATE TABLE student_profile (
    user_id BIGINT NOT NULL PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    student_code VARCHAR(32),
    major VARCHAR(120),
    notes VARCHAR(1000),
    zone_id VARCHAR(64) NOT NULL,
    target_session_minutes SMALLINT NOT NULL,
    max_daily_minutes SMALLINT NOT NULL,
    preferred_period VARCHAR(16) NOT NULL,
    input_version BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_profile_user FOREIGN KEY (user_id) REFERENCES app_user(id),
    CONSTRAINT ck_profile_target CHECK (target_session_minutes BETWEEN 30 AND 120),
    CONSTRAINT ck_profile_daily CHECK (max_daily_minutes BETWEEN 60 AND 720),
    CONSTRAINT ck_profile_period CHECK (preferred_period IN ('MORNING','AFTERNOON','EVENING','ANY')),
    CONSTRAINT ck_profile_version CHECK (input_version >= 0)
) ENGINE=InnoDB;

CREATE TABLE command_receipt (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    operation VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    idempotency_key VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    request_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    response_status SMALLINT NOT NULL,
    response_json JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_receipt_user FOREIGN KEY (owner_id) REFERENCES app_user(id),
    CONSTRAINT uk_receipt_command UNIQUE (owner_id, operation, idempotency_key)
) ENGINE=InnoDB;
