# Minor ADR and Owner Decision

## API-ENV-01 — Replace direct DTO success contract with a global envelope?

- **Question:** Should all REST JSON under `/api/v1/**` adopt `{statusCode,error,message,data}` for both success and error?
- **Options:** (A) Approve and amend the current approved API contract; (B) keep the currently approved direct-success/existing-error contract and revise or stop this implementation proposal.
- **Recommendation:** A, if the owner intends a breaking, global API contract change and accepts the coordinated FE migration.
- **Consequence:** A changes the approved contract for every in-scope endpoint and requires synchronized clients; B means current implementation work must be reconciled to the approved contract.
- **Status:** RESOLVED — 2026-12-15. Source: user message `API-ENV-01: conflict thì sửa theo quy tắc mới`; option A selected.

## Rationale

Central wrapping reduces endpoint-specific response formatting, but changes the published API shape. The user resolved the conflict in favor of the new rule. The approved API contract was amended in `document/approved-application-docs/system-design/04-api-contract.md`. Runtime acceptance remains evidence-gated.

