# W6 implementation contract

Status: implementation decisions, 2026-12-16, under owner authorization to implement the approved W6 plan; these do not amend approved requirements. Sources: [design](detail-design.md), [ADR](minor-adr.md), [requirements](requirements.md), W5 `PlanningSnapshotService` and `PlanningEngine`; [D-09](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md). Actual implementation and checks belong in the dev-note.

## Protocol

All routes are owner-scoped under `/api/v1`; existing response envelope applies; 204 has no body. Existing week/revision reads remain unchanged. A missing or foreign resource returns 404. Unauthenticated requests return 401; role failure returns 403. Invalid body/week/header returns 400; missing required `If-Match` returns 428. Use `Cache-Control: no-store` for planning reads. Idempotency keys are opaque, owner-scoped, 1–128 characters; retain receipts durably. Same key and canonical payload replays the original result; different payload returns 409 `IDEMPOTENCY_CONFLICT`. Do not expose another owner's IDs or payload.

- `POST /planning-runs`, body `{ "weekStart": "YYYY-MM-DD" }`, `Idempotency-Key`: 202 with `{runId,status,weekStart}` and `Location: /api/v1/planning-runs/{runId}`. A bounded full queue returns 429 `PLANNING_QUEUE_FULL` and `Retry-After`. Validate week through the same current/next-week rule as W5.
- `GET /planning-runs/{runId}`: 200 with `{runId,weekStart,status,revisionId,errorCode}`; nullable revision/error until applicable. States `QUEUED`, `RUNNING`, `SUCCEEDED`, `FAILED`, `STALE`; only SUCCEEDED carries revisionId. Terminal states never change; `STALE` means inputs/base/draft changed before publish. Failed or expired work does not modify the active plan or destroy the old draft.
- `POST /plans/{planId}/revisions/{revisionId}/apply`, `If-Match: "input-<inputVersion>"`, `Idempotency-Key`: 200 with resulting plan/revision receipt; 409 `STALE_PLAN` if captured version, base active, latest draft or live validation differs. Wrong state is 409 `DRAFT_NOT_CURRENT`. Failed live validation is 409 `PLAN_INVALID`. Receipt replay precedes mutable preconditions after owner check.
- `POST /plans/{planId}/revisions/{revisionId}/discard`, `If-Match: "input-<inputVersion>"`: 204; only current draft can be discarded, otherwise 409 `DRAFT_NOT_CURRENT`; stale version gives 409 `STALE_PLAN`. Active/history are preserved.

`If-Match` is the quoted `input-<version>` owner input version returned in existing `X-Input-Version` header, not a revision ID. Revision and latest-draft/base-active checks are separate. No silent modification to a stale candidate. W6-06 DECIDED by direct owner response on 2026-12-16: block ordinary Apply of a valid empty draft with 409 `EMPTY_DRAFT`; ask the student to adjust inputs and regenerate. Owner clarification on 2026-12-16 allows an empty resulting schedule only through explicitly confirmed archive+Apply, bound to the current impact fingerprint and the complete set of impacted revisions, because removing all affected future allocations may leave a week empty.

## Worker and atomicity

Capture snapshot and base active/latest draft under the owner lock, call provider outside transaction, then reacquire the lock and compare input version, base active, latest draft and claim token before validating and publishing. Claim uses an atomic repository update, finite lease and absolute deadline; expired or superseded claims cannot publish. Persist at most one revision per run. A worker crash is recovered through finite lease/terminal deadline, without unlimited retry. Defaults: one initial candidate plus at most three repairs within a 12-second absolute compute deadline; 15 seconds is a UI target, not a verified NFR. Repository interfaces own all persistence queries.

W5 fallback allocation IDs are proposal identifiers, not `study_session` IDs: create/map logical sessions and validate exact final candidate before persistence. Maintain protected allocations. AI provenance requires all three roles and exact validated candidate; otherwise disclose fallback truthfully. No prompt, raw model response, secrets or PII in logs.

## Archive command

D-09 requires explicit confirmation bound to impact fingerprint and candidate revision, same owner lock, fresh impact and ongoing-session checks, atomic archive plus Apply and receipt. Ordinary Generate/Apply does not archive. Until the command and rollback/replay/concurrency proof exist, advertise integrated archive as unavailable. Do not treat a preview as confirmation.

## Ownership

B: run schema/entity/repository, owner-scoped controller, claim/lease/deadline, worker orchestration. C: provider interface/adapters and strict candidate processing; no persistence. D: revision persistence, live validation, Apply/discard, receipt and atomic archive. E: real API review/polling UI. F: fault, real-provider and latency evidence. Cross-boundary interfaces must be checked against actual code before integration; names above describe wire behavior rather than a claim of completed implementation.


### Archive + Apply wire contract

Engineering proposal, agreed 2026-12-16: `POST /courses/{courseId}/archive-plan-drafts` accepts `If-Match` and `{confirmationFingerprint}`; response includes `courseId`, `inputVersion`, `confirmationFingerprint`, and `revisions` entries `{planId,weekStart,revisionId,baseActiveRevisionId}`. `POST /courses/{courseId}/archive-and-apply` accepts `If-Match`, `Idempotency-Key`, and `{confirmed:true,confirmationFingerprint,revisions:[...]}`. The submitted revisions must be the exact set for every impacted active week. Confirmation, fresh impact and ongoing checks, revision application, course and unfinished task archive, version and receipt must be atomic; replay is idempotent. Preserve history and exclude future unchecked allocations including pins. Capability remains unavailable until implementation and verification are complete.
