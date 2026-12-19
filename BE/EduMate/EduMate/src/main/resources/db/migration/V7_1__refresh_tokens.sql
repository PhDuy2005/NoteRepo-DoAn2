CREATE TABLE auth_refresh_token (
    token_hash VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    session_id VARCHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    user_id BIGINT NOT NULL,
    token_version BIGINT NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    rotated BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (token_hash),
    INDEX ix_auth_refresh_user_expiration (user_id, expires_at),
    CONSTRAINT fk_auth_refresh_user FOREIGN KEY (user_id) REFERENCES app_user(id) ON DELETE CASCADE
) ENGINE=InnoDB;
