ALTER TABLE manual_override_audit
    DROP CHECK ck_audit_action,
    MODIFY busy_block_id BIGINT NULL,
    ADD COLUMN allocation_id BIGINT NULL,
    ADD CONSTRAINT fk_audit_allocation FOREIGN KEY (owner_id, allocation_id)
        REFERENCES plan_session(owner_id, id),
    ADD CONSTRAINT uk_audit_allocation UNIQUE (owner_id, allocation_id),
    ADD CONSTRAINT ck_audit_action CHECK (
        (action = 'BUSY_BLOCK_OVERLAP' AND busy_block_id IS NOT NULL AND allocation_id IS NULL)
        OR (action = 'SESSION_BUSY_OVERRIDE' AND busy_block_id IS NULL AND allocation_id IS NOT NULL)
    );
