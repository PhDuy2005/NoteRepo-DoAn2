CREATE TABLE course (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    owner_id BIGINT NOT NULL,
    name VARCHAR(160) NOT NULL,
    code VARCHAR(32),
    instructor VARCHAR(120),
    color CHAR(7) NOT NULL DEFAULT '#4765BC',
    archived_at DATETIME(6),
    CONSTRAINT fk_course_owner FOREIGN KEY (owner_id) REFERENCES student_profile(user_id),
    CONSTRAINT uk_course_owner_id UNIQUE (owner_id, id),
    CONSTRAINT ck_course_name CHECK (CHAR_LENGTH(TRIM(name)) BETWEEN 1 AND 160),
    CONSTRAINT ck_course_code CHECK (code IS NULL OR CHAR_LENGTH(TRIM(code)) BETWEEN 1 AND 32),
    CONSTRAINT ck_course_instructor CHECK (instructor IS NULL OR CHAR_LENGTH(TRIM(instructor)) BETWEEN 1 AND 120),
    CONSTRAINT ck_course_color CHECK (color REGEXP '^#[0-9A-Fa-f]{6}$'),
    INDEX ix_course_owner_archive_name_id (owner_id, archived_at, name, id)
) ENGINE=InnoDB;
