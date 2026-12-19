ALTER TABLE planning_run
 ADD COLUMN policy_json JSON NULL,
 ADD COLUMN claimed_at DATETIME(6) NULL,
 ADD COLUMN terminal_json JSON NULL;
UPDATE planning_run SET status = 'FAILED', error_code = 'POLICY_UNAVAILABLE',
 terminal_json = '{"outcome":"FAILED","termination":"POLICY_UNAVAILABLE","usageAvailable":false}'
 WHERE status IN ('QUEUED', 'RUNNING');
