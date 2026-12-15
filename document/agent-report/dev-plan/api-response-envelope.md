# API response envelope — implementation proposal

**Status:** APPROVED CONTRACT AMENDMENT AUTHORIZED / implementation underway; acceptance evidence-gated. Owner resolved API-ENV-01 on 2026-12-15 in favor of the new envelope (`API-ENV-01: conflict thì sửa theo quy tắc mới`). The approved contract was amended accordingly. Implementation acceptance remains pending verification.

**Scope:** Uniform envelope for REST JSON under `/api/v1/**`, success and error, with coordinated BE, FE, tests, and implementation documentation. Excludes Actuator/OpenAPI and non-JSON/file/SSE/redirect responses.

## Index

- [Root requirements](api-response-envelope/requirements.md)
- [Detail design](api-response-envelope/detail-design.md)
- [Evidence](api-response-envelope/evidence.md)
- [Acceptance criteria](api-response-envelope/acceptance-criteria.md)
- [Test plan and report](api-response-envelope/test-plan-report.md)
- [Minor ADR and owner decision](api-response-envelope/minor-adr.md)

**Implementation status:** BE and FE implementation underway. Actual outcomes and remaining gaps are recorded in [dev-note](../dev-note/api-response-envelope.md); test plan remains here, separate from test report.
