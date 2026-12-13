# W1 — Minor ADR (dev-note)

## ADR-W1-N01 — Rehome implementation outcomes to dev-note

- **Status:** Adopted 2026-12-14.
- **Decision:** `dev-plan` keeps intended scope/design/baseline/planned checks; `dev-note` is authoritative for implementation status, actual results and remaining defects.
- **Reason:** Avoid parallel or stale PASS/FAIL reports across planning documents.
- **Effect:** W1 plan links here; historical results are explicitly labeled pre-refactor.

## ADR-W1-N02 — Repository-only database queries

- **Status:** Required by user 2026-12-14.
- **Decision:** All database access is through repository interfaces; services contain no SQL/JdbcTemplate/ORM queries.
- **Reason:** The initial `ProfileService` implementation was not accepted by the user.
- **Effect:** Static review and post-refactor backend verification pass; user acceptance remains pending review.
