# 03 — Database design

[Entry point](00-SYSTEM-DESIGN.md) · [Domain](02-domain-model.md) · [API](04-api-contract.md)

## ERD

```mermaid
erDiagram
  APP_USER ||--o| STUDENT_PROFILE : owns
  STUDENT_PROFILE ||--o{ BUSY_BLOCK : declares
  STUDENT_PROFILE ||--o{ COURSE : owns
  STUDENT_PROFILE ||--o{ ACADEMIC_TASK : owns
  COURSE ||--o{ ACADEMIC_TASK : groups
  STUDENT_PROFILE ||--o{ WEEKLY_STUDY_PLAN : owns
  WEEKLY_STUDY_PLAN ||--o{ PLAN_REVISION : versions
  WEEKLY_STUDY_PLAN ||--o{ STUDY_SESSION : identifies
  PLAN_REVISION ||--o{ PLAN_SESSION : contains
  STUDY_SESSION ||--|{ PLAN_SESSION : allocated_as
  ACADEMIC_TASK ||--o{ PLAN_SESSION : scheduled_for
  STUDY_SESSION ||--o| SESSION_CHECK_IN : records
  PLAN_SESSION ||--o| SESSION_CHECK_IN : executed_as
  WEEKLY_STUDY_PLAN ||--o{ PLANNING_RUN : generates
  PLANNING_RUN o|--o| PLAN_REVISION : produces
  PLAN_REVISION ||--o{ PLAN_WARNING : reports
  PLAN_SESSION o|--o{ MANUAL_OVERRIDE_AUDIT : records
  BUSY_BLOCK o|--o{ MANUAL_OVERRIDE_AUDIT : records
```

Existing V1/V2: `app_user`, `app_role`, `user_role` unchanged. New IDs BIGINT signed AUTO_INCREMENT except `student_profile.user_id` shared PK. All `owner_id` reference `student_profile.user_id`. No JPA cascade remove across aggregates. FK restrict deletion of business history. `DATETIME(6)` UTC mapped via Instant and Hibernate UTC, `DATE`/`TIME` for local calendar, `VARCHAR` + CHECK for enumerations rather than ordinal. JSON only for immutable snapshot/evidence, not ordinary relational fields. All mutable business rows have `created_at`, `updated_at`; snapshot/event rows only created timestamp except explicit lifecycle fields. `NOT NULL` unless `?`. `BIGINT` counters nonnegative. Text and payload sizes bounded at DTO and application layers.

## Table contracts

| Table | Columns (besides audit timestamps) | Constraints and indexes |
|---|---|---|
| student_profile | user_id PK FK app_user; full_name VARCHAR(120); major VARCHAR(120)?; notes VARCHAR(1000)?; zone_id VARCHAR(64); target_session_minutes SMALLINT; max_daily_minutes SMALLINT; preferred_period VARCHAR(16); input_version BIGINT | target 30..120, daily 60..720; period MORNING/AFTERNOON/EVENING/ANY; zone baseline Asia/Ho_Chi_Minh |
| busy_block | id PK; owner_id; title VARCHAR(160); kind VARCHAR(16); weekday TINYINT?; local_date DATE?; start_minute SMALLINT; end_minute SMALLINT; archived_at DATETIME? | XOR recurring WEEKLY with ISO weekday 1..7 or ONE_OFF with local_date; 0 ≤ start_minute < end_minute ≤ 1440; index(owner_id,kind,weekday,archived_at), (owner_id,local_date,archived_at) |
| course | id PK; owner_id; name VARCHAR(160); code VARCHAR(32)?; instructor VARCHAR(120)?; color CHAR(7); archived_at? | unique(owner_id,id); index(owner_id,archived_at,name,id); no priority field; course code not globally unique |
| academic_task | id PK; owner_id; course_id; title VARCHAR(200); type VARCHAR(16); deadline_at DATETIME(6); estimated_minutes INT; remaining_minutes INT; importance_tenths TINYINT; completed_at?; archived_at? | FK(owner_id,course_id)→course(owner_id,id); unique(owner_id,id); estimate>0, remaining≥0, importance 10..50, completion timestamp iff remaining=0; index(owner_id,archived_at,completed_at,deadline_at,importance_tenths,id), (owner_id,course_id) |
| weekly_study_plan | id PK; owner_id; week_start DATE; active_revision_id BIGINT?; draft_revision_id BIGINT?; next_revision_no INT | unique(owner_id,week_start), unique(owner_id,id); pointer composite FK added after plan_revision; pointer states checked in transaction; next_revision_no starts 1 |
| plan_revision | id PK; owner_id; plan_id; revision_no INT; state VARCHAR(16); source VARCHAR(24); base_active_revision_id?; input_version BIGINT; cutoff_at DATETIME(6); applied_at?; planning_run_id?; summary_json JSON? | unique(plan_id,revision_no), unique(owner_id,plan_id,id); FK(owner_id,plan_id)→weekly; same-plan composite self FK for base; unique(planning_run_id); index(owner_id,plan_id,state); source GENERATE/REPLAN/MANUAL_DRAFT/MANUAL_ACTIVE; state DRAFT/ACTIVE/SUPERSEDED/DISCARDED |
| study_session | id PK; owner_id; plan_id | unique(owner_id,plan_id,id); same-owner plan FK; no task/time duplicated here |
| plan_session | id PK; owner_id; plan_id; revision_id; logical_session_id; task_id; start_at; end_at; pinned BOOLEAN; source VARCHAR(16); reason_facts JSON?; override_origin_allocation_id? | FK(owner_id,plan_id,revision_id)→revision; FK(owner_id,plan_id,logical_session_id)→session; FK(owner_id,task_id)→task; unique(revision_id,logical_session_id); unique(owner_id,plan_id,logical_session_id,id); unique(owner_id,id); start<end; index(revision_id,start_at,end_at), (owner_id,task_id,start_at); source AI/RULE_BASED/MANUAL; nullable self FK(owner_id,override_origin_allocation_id)→plan_session(owner_id,id) |
| session_check_in | id PK; owner_id; plan_id; logical_session_id; executed_allocation_id; outcome VARCHAR(24); actual_minutes INT; credited_minutes INT; remaining_before INT; remaining_after INT; note VARCHAR(500)?; recorded_at DATETIME(6) | unique(logical_session_id), unique(executed_allocation_id); composite FK(owner_id,plan_id,logical_session_id,executed_allocation_id)→plan_session matching index; actual≥credit≥0; after=before-credit≥0; outcome COMPLETED/PARTIALLY_COMPLETED/MISSED; index(owner_id,recorded_at) |
| planning_run | id PK; owner_id; plan_id; mode VARCHAR(16); status VARCHAR(16); base_active_revision_id?; input_version BIGINT; cutoff_at; snapshot_json JSON; snapshot_hash CHAR(64); requested_at; started_at?; deadline_at; finished_at?; attempt_count SMALLINT; source VARCHAR(16)?; failure_code VARCHAR(64)?; diagnostics_json JSON?; model_id VARCHAR(128)?; prompt_version VARCHAR(32)? | same-owner plan FK, same-plan base FK; unique(owner_id,plan_id,id); index(status,requested_at), (owner_id,plan_id,status); result revision via inverse unique planning_run_id; mode GENERATE/REPLAN; status QUEUED/RUNNING/SUCCEEDED/FAILED/STALE/CANCELED; source AI/RULE_BASED/MIXED |
| plan_warning | id PK; owner_id; plan_id; revision_id; code VARCHAR(64); severity VARCHAR(16); task_id?; minutes INT?; evidence_json JSON | same-owner revision/task FKs; index(revision_id,code); severity INFO/WARNING/ERROR; errors never present as new invalid AI draft |
| manual_override_audit | id PK; owner_id; actor_id; type VARCHAR(32); allocation_id?; busy_block_id?; payload_json JSON; created_at | owner/actor FK (actor=owner baseline); XOR target; allocation owner FK and busy_block owner FK (add unique(owner_id,id)); type SESSION_BUSY_OVERRIDE/BUSY_BLOCK_OVERLAP; index(owner_id,created_at), (allocation_id); append-only |
| command_receipt | id PK; owner_id; operation VARCHAR(64); idempotency_key VARCHAR(128); request_hash CHAR(64); response_status SMALLINT; response_json JSON?; created_at | unique(owner_id,operation,idempotency_key); no JWT/credentials; bounded retention proposed 7 days, check-in unique remains permanent |

Physical busy intervals use start/end **minute-of-day** (not TIME) to encode midnight boundary 1440; API may accept integer minute fields consistently. Do not create redundant TIME columns. `planning_run_id` FK from plan_revision `(owner_id,plan_id,planning_run_id)` to planning_run; result ID derived by join. Pointer FK `(owner_id,id,active_revision_id)` and draft equivalent → `(owner_id,plan_id,id)` in plan_revision; inserts plan with null pointers then revision then update pointers within tx. Base active FK nullable. `plan_session.override_origin_allocation_id` references original confirmed allocation; validator verifies identical task, interval, owner/plan, exact busy conflict fingerprint and audit, no AI expansion. Busy block audit payload captures affected interval snapshots rather than relying on mutable row values.

## Constraints enforced outside SQL

MySQL CHECK cannot express cross-row interval exclusion, one active state, cutoff, or same-week mapping. Use owner lock, unique week and pointer FKs, service invariant check + revalidation. Optional generated-column uniqueness for single ACTIVE/DRAFT per plan can be introduced if tested; don't rely on nullable uniqueness alone. Supersede previous state before creating replacement active/draft; all in same tx. Never hard-delete plan revisions or check-ins. Existing role mutations not part of design.

## Migration order (proposed; reserve sequence once actual branches coordinated)

- V3 profile and profile constraints; V4 busy blocks; V5 course/task.
- V6 plan container, revision and session tables, warnings, pointer FKs; V7 run table + run FK (may combine V6/V7 if atomic implementation).
- V8 check-ins, manual audit, command receipts (move audit/receipt earlier if UC-02 requires it; coordinator should reserve V4 audit dependency or create it in two additive migrations). **Recommended final order:** V3 profile; V4 busy_block + busy-block-only audit + receipt; V5 course/task; V6 plan/revision/session/warning + extend audit with allocation FK and XOR constraint; V7 planning_run + revision run FK; V8 check-in. Do not introduce a FK before referenced table exists.
- No modification to applied V1/V2; `ddl-auto=validate`; CI starts fresh MySQL and tests migration from V2 populated baseline. Do not use H2 as SQL acceptance. Add indexes with query-plan evidence; pagination bounded; no full owner data dump in API.

## Locking / recovery / history

Read snapshot under owner profile lock, not during LLM call. Persist `input_version`, base revision, cutoff, rule version/prompt version/hash and candidate summary. Apply in one transaction: lock owner, load current active/draft, validate, update previous state then new state/pointers, bump input_version, invalidate other pending drafts conservatively. Check-in in one transaction: lock owner then task/plan, validate allocation belongs to current active, insert unique check-in, update remaining + completion and version, commit. Duplicate idempotency receipt checked before current revision preconditions to allow safe replay; same key/different canonical hash → 409. If duplicate check-in with identical payload but different key, return original result; conflicting payload → 409. Failed command does not persist success receipt. Snapshot retention and personal-data deletion are D-13, not silently unlimited production retention.
