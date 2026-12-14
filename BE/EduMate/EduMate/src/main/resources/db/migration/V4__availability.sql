ALTER TABLE student_profile
    ADD COLUMN sleep_start_minute SMALLINT NOT NULL DEFAULT 1380,
    ADD COLUMN wake_minute SMALLINT NOT NULL DEFAULT 420,
    ADD CONSTRAINT ck_profile_sleep CHECK (wake_minute >= 0 AND wake_minute < sleep_start_minute
        AND sleep_start_minute <= 1440 AND 1440 - sleep_start_minute + wake_minute >= 360);

CREATE TABLE busy_block (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL,
    kind VARCHAR(16) NOT NULL,
    weekday SMALLINT,
    local_date DATE,
    start_minute SMALLINT NOT NULL,
    end_minute SMALLINT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    archived_at DATETIME(6),
    CONSTRAINT fk_busy_owner FOREIGN KEY (owner_id) REFERENCES student_profile(user_id),
    CONSTRAINT uk_busy_owner_id UNIQUE (owner_id, id),
    CONSTRAINT ck_busy_title CHECK (CHAR_LENGTH(TRIM(title)) BETWEEN 1 AND 160),
    CONSTRAINT ck_busy_kind CHECK ((kind = 'WEEKLY' AND weekday IS NOT NULL AND weekday BETWEEN 1 AND 7
        AND local_date IS NULL) OR (kind = 'ONE_OFF' AND local_date IS NOT NULL AND weekday IS NULL)),
    CONSTRAINT ck_busy_minutes CHECK (start_minute >= 0 AND start_minute < end_minute AND end_minute <= 1440),
    INDEX ix_busy_weekly (owner_id, kind, weekday, archived_at),
    INDEX ix_busy_date (owner_id, local_date, archived_at)
) ENGINE=InnoDB;

CREATE TABLE manual_override_audit (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    actor_id BIGINT NOT NULL,
    busy_block_id BIGINT NOT NULL,
    action VARCHAR(32) NOT NULL,
    details_json JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_audit_block FOREIGN KEY (owner_id, busy_block_id) REFERENCES busy_block(owner_id, id),
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_id) REFERENCES app_user(id),
    CONSTRAINT ck_audit_actor CHECK (actor_id = owner_id),
    CONSTRAINT ck_audit_action CHECK (action = 'BUSY_BLOCK_OVERLAP')
) ENGINE=InnoDB;
