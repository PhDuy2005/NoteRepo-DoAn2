-- Historical executions cannot be correlated retroactively; new runs receive an opaque random UUID.
ALTER TABLE planning_run ADD COLUMN trace_correlation_id VARCHAR(36) NULL;
