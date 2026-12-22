ALTER TABLE planning_run
    ADD COLUMN progress_seq BIGINT NULL,
    ADD COLUMN progress_json JSON NULL;
