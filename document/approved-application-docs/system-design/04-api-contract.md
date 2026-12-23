# 04 — REST API contract v0.1 (proposed)

[Entry point](00-SYSTEM-DESIGN.md) · [Domain](02-domain-model.md) · [Database](03-database-design.md)

All paths below are relative to `/api/v1`. Keep existing seven auth/user endpoints unchanged. Protected routes accept Bearer JWT, derive owner from `CurrentUser.id`, never client-supplied owner. USER domain role; ADMIN account role does not grant student-data access. Every REST JSON response under `/api/v1/**` uses the common envelope below; this includes auth/user routes. No entities, hashes, private prompts, or other owner IDs in response. All timestamps RFC3339 offset/UTC, local week date ISO Monday, time minutes-of-day integers. JSON strict unknown fields rejected. IDs positive numeric (FE treats as safe numeric within MVP; use string serialization if beyond JS safe range, decide before API freeze). Pagination `{items,page,size,totalElements,totalPages}` (verify current PageResponse names before generated OpenAPI); zero-based, 1..100. `If-Match: "<revisionId>"` required on plan mutation; 428 if missing, 409 `STALE_REVISION` if obsolete (documented application convention). Owner input mutations serialize under lock, profile update uses inputVersion optimistic field; course/task/busy update/delete use returned owner inputVersion in command body or `If-Match: "input-<n>"` (choose header uniformly, proposed header). GET returns `X-Input-Version` on domain reads; expose via CORS if cross-origin. All mutating POSTs support/require `Idempotency-Key` as noted; normalize hash of method/resource/body/precondition. Replay successful response for same request, 409 for same key changed payload. Check-in additionally permanently unique. No API accepts role escalation or LLM direct writes.

## Common REST JSON response envelope

Every JSON response for a REST request under `/api/v1/**` uses exactly these four outer fields, including explicit null values. `statusCode` equals the actual HTTP status. Preserve the existing values and structure of error `code`, `requestId`, `fieldErrors`, and `details`; successful `data` retains its endpoint DTO shape, including pagination.

Success example (HTTP 200):

```json
{"statusCode":200,"error":null,"message":"Thành công","data":{"id":42}}
```

Error example (HTTP 409):

```json
{"statusCode":409,"error":{"code":"STALE_INPUT","requestId":"req-123","fieldErrors":{},"details":{}},"message":"Dữ liệu đã thay đổi","data":null}
```

Apply automatically to in-scope REST JSON; endpoints do not opt in individually. This does not wrap an already enveloped response. Exclude responses outside REST JSON and preserve redirects, HEAD, 204/205/304, Actuator, OpenAPI, attachments/files, SSE and text. Do not emit a body where HTTP forbids one. Preserve status and existing headers, including `X-Input-Version`, `Location`, `Cache-Control`, request ID and security headers. JSON media types with `+json` must follow the envelope; JSON serialized through alternate converters must be brought into the common contract without wrapping ordinary text or strings incorrectly.

Failures emitted by MVC exception handlers and security/filter writers share one mapping from the existing API error to the envelope. Review 401/403 and CORS responses outside MVC and `/error` fallback using the original request URI so API errors retain the contract. The implementation and generated OpenAPI must be contract tested.

## Resource matrix

| UC | Method/path | Input / success |
|---|---|---|
| 01 | GET /profile | 200 profile; 404 PROFILE_REQUIRED if absent |
| 01 | POST /profile | fullName, major?, notes?, preferences → 201; unique owner |
| 01 | PATCH /profile | partial fields + input If-Match → 200 profile |
| 02 | GET /availability/blocks | optional weekStart filter; 200 blocks |
| 02 | POST /availability/blocks | BusyBlockRequest → 201; conflict confirmation below |
| 02 | PATCH /availability/blocks/{id} | full updated block + input If-Match → 200 |
| 02 | DELETE /availability/blocks/{id} | input If-Match → 204 archive |
| 02 | GET /availability/slots?weekStart=YYYY-MM-DD | 200 computed intervals, minutes, daily budget |
| 03 | GET /courses | page,size, archived=false → page |
| 03 | POST /courses | name, code?, instructor?, color → 201 |
| 03 | GET /courses/{id} | 200 course |
| 03 | PATCH /courses/{id} | input If-Match → 200 |
| 03 | GET /courses/{id}/archive-impact | all linked completed/unfinished task IDs, affected session IDs + confirmation fingerprint; every archive command requires explicit confirmation |
| 03 | POST /courses/{id}/archive | input If-Match + confirmation → 200 impact/result |
| 04 | GET /tasks | courseId,status,deadline range,page,size → page |
| 04 | POST /tasks | TaskCreateRequest → 201 |
| 04 | GET /tasks/{id} | 200 task |
| 04 | PATCH /tasks/{id} | input If-Match + title/deadline/type/importance/estimate changes (D-04) → 200 |
| 04 | POST /tasks/{id}/complete | input If-Match → 200; explicit, no fabricated actual work |
| 04 | GET /tasks/{id}/archive-impact | 200 impact + fingerprint |
| 04 | POST /tasks/{id}/archive | input If-Match + confirmation → 200 |
| 04 | POST /tasks/estimate | optional suggested effort (UN-12; D-11); no DB write → 200 |
| 05/09 | POST /planning-runs | `{weekStart,mode}` + Idempotency-Key → 202 run |
| 05/09 | GET /planning-runs/{runId} | 200 status/result/failure |
| 05/09 | GET /weeks/{weekStart}/plan | 200 active/draft pointers and metadata (null if none) |
| 06/09 | GET /plans/{planId}/revisions/{revisionId} | 200 full week snapshot/warnings/diff |
| 06/09 | POST /plans/{planId}/revisions/{revisionId}/apply | plan If-Match + Idempotency-Key → 200 active |
| 06 | POST /plans/{planId}/revisions/{revisionId}/discard | plan If-Match → 204 |
| 07 | POST /plans/{planId}/revisions/{revisionId}/sessions | new task/time + If-Match + Idempotency-Key → 201 new revision + allocation |
| 07 | PATCH /plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId} | time/task/pin + If-Match + Idempotency-Key → 200 new revision |
| 07 | DELETE /plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId} | If-Match + Idempotency-Key → 200 new revision |
| 08 | POST /plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId}/check-in | CheckInRequest + If-Match + Idempotency-Key → 201 record |
| 08 | GET /weeks/{weekStart}/progress | 200 weekly summary from active logical sessions + historical actuals |
| 10 | GET /plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId}/explanation | 200 grounded explanation, no mandatory LLM call |

POST create profile/course/task/busy, archive commands, and all manual session mutations (POST, PATCH, DELETE) require Idempotency-Key. Other commands follow their route-specific contract. Owner scope checked before returning receipts. GENERATE retains its current/next-week window and its input requirements. New GENERATE on any Active plan returns 409 `REPLAN_REQUIRED`; valid owner-scoped replay of an accepted run precedes mutable eligibility checks. Omitted mode maps to GENERATE. REPLAN is limited to the owner's current local week with an Active plan and time remaining, independent of signals and eligible demand. Next-week Active plans retain existing manual operations within their permissions and become eligible for REPLAN when that week starts. Review [W9 replan outcomes and planned DTOs](../../agent-report/dev-plan/W9-replan/detail-design.md). GET plan detail must enforce revision belongs to supplied plan and owner.

## Representative DTOs

```json
{"fullName":"Sinh viên A","major":"Software Engineering","notes":"","timezone":"Asia/Ho_Chi_Minh","targetSessionMinutes":60,"maxDailyMinutes":240,"preferredPeriod":"EVENING"}
```

Profile response adds `inputVersion`, created/updated timestamps. Availability request: `{"title":"Lịch học","kind":"WEEKLY","weekday":2,"startMinute":540,"endMinute":660}` or `kind:ONE_OFF` with `localDate` instead of weekday. End 1440 allowed; split overnight. Slots return date, start/end UTC, durationMinutes; distinguish raw available minutes from effective cap after preserved sessions and breaks. `CourseRequest`: name, optional code/instructor, color `#RRGGBB`. Task request:

```json
{"courseId":12,"title":"Đồ án môn học","type":"PROJECT","deadlineAt":"2027-01-07T16:00:00+07:00","estimatedMinutes":360,"importance":4.7}
```

Types ASSIGNMENT/PROJECT/EXAM_PREP/OTHER; map UI Quiz/Exam to EXAM_PREP. Importance decimal exactly one digit or integer equivalent; Java BigDecimal→tenths exact, no float comparison. Task response includes remainingMinutes, status, completedAt, archivedAt. FE hours→minutes exact; reject fractional minutes rather than silently round. Example generation (illustrative):

```json
{"weekStart":"2027-01-04","mode":"GENERATE"}
```

```json
{"runId":72,"status":"QUEUED","pollAfterMs":750}
```

Run response states QUEUED/RUNNING/SUCCEEDED/FAILED/STALE/CANCELED; terminal success includes planId/revisionId, source AI/RULE_BASED/MIXED, warnings; failure safe code/message, no raw LLM error. `Location` run endpoint on 202. Draft revision response example:

```json
{"planId":21,"revisionId":85,"revisionNo":2,"state":"DRAFT","stale":false,"weekStart":"2027-01-04","baseActiveRevisionId":80,"source":"REPLAN","inputVersion":14,"sessions":[{"logicalSessionId":91,"allocationId":107,"taskId":55,"startAt":"2027-01-04T12:00:00Z","endAt":"2027-01-04T13:00:00Z","pinned":false,"source":"AI","status":"SCHEDULED","busyOverride":false}],"warnings":[],"summary":{"allocatedMinutes":60,"availableMinutes":180,"unscheduledMinutes":120},"diff":{"added":[91],"removed":[],"moved":[],"unchanged":[]}}
```

Diff is computed from base Active and draft using logical IDs and persisted allocation fields. For REPLAN, only editable future sessions with matching task/start/end retain identity, deterministically and one-to-one. Recalculated sessions with different times appear as removed/added. The generic `moved` category remains available for revisions that explicitly preserve identity on a move. Protected sessions retain their original identity and metadata. Apply returns the new Active revision and inputVersion after explicit confirmation. [W9-03](08-decision-register.md#w9-owner-decisions--2026-12-24)

## Manual session edits and confirmation

**W7-02 (owner approved 2026-12-23).** POST, PATCH and DELETE require both If-Match and Idempotency-Key. A missing, blank or over-128-character key returns 400 VALIDATION_FAILED in the common error envelope. A missing If-Match with a valid key returns 428 PRECONDITION_REQUIRED. Successful retries with the same key and command return the original status and receipt even after the active revision changes. Each owner's manual session mutations share a key scope across all three methods. Changing the method, resource, normalized payload or If-Match while reusing the key returns 409 IDEMPOTENCY_CONFLICT. Revision, audit and receipt commit atomically.

**W7-01 amendment, F03 Option B (owner approved 2026-12-23).** Moving an ended unchecked session in the current Active week to a future start removes the old allocation from the new revision and creates a replacement with a new logicalSessionId. The mutation result identifies the replacement. The old revision and original allocation remain intact. A same-task move before start retains its logical ID. Ongoing, pinned and checked-in protections and planning constraints still apply.

Session input `{taskId,startAt,endAt,pinned}`; PATCH subset; pin-only update follows same revision mechanism. Validate new intervals; never override hard deadline/daily cap/session overlap via busy override. Manual rest intervals below 15 minutes emit a warning under BR-PLAN-007. Other hard constraints remain binding under D-05. For busy block overlap in UC-02 or manual session vs busy conflict UC-07, first command returns 409 `BUSY_CONFLICT` with exact conflict intervals and `confirmationFingerprint` computed server-side from owner, operation, resource/version, canonical payload and conflict IDs+interval snapshots. Can use HMAC with dedicated server secret or cryptographic hash of server-recomputed data plus explicit confirmation flag (not authorization token). Retry identical command with `{confirmBusyOverlap:true,confirmationFingerprint:...}` and new idempotency key; re-evaluate under lock, if inputs changed return fresh conflict. No boolean-only override; audit inserted atomically with revision/block change. Only manual route accepts confirmation; AI never can. If current active override allocation is copied unchanged into new revision, retain provenance; if edited, new confirmation required. Future pinned conflict after availability change → no AI draft/apply until resolved.

## Check-in and progress

```json
{"outcome":"PARTIALLY_COMPLETED","actualMinutes":25,"note":"Hoàn thành một phần"}
```

COMPLETED derives actual from scheduled duration; MISSED derives 0; optional reason; reject conflicting actual values. Partial positive < scheduled duration; remaining estimate field from UC-08 is unresolved D-04 (separate optional `reportedRemainingMinutes` proposal, not consumed until owner approves semantics). Active revision only, start ≤ now, reject edits/re-check-in conflicting with committed record. A retry for same existing check-in returns original response even if active revision changed since commit. Progress response `{plannedMinutes,actualMinutes,completedCount,eligibleSessionCount,completionRate,missedCount,replanSuggested}`. **Approved D-09:** for the requested week, numerator is unique eligible logical sessions with COMPLETED check-ins; denominator is committed logical sessions with `endAt <= asOf`, including completed, partial, missed and unreported past allocations. Exclude future and ongoing sessions (even early-completed check-ins until scheduled end); deduplicate by logical session and use the allocation snapshot from the revision ACTIVE at session start. Partial actual minutes are separate; unreported past does not create a MISSED record. When the W7-01 amendment creates a replacement, the original remains in the denominator and the replacement enters independently at its own endAt. Planned minutes include both allocations once the replacement is Active. Moving the session alone changes neither remaining effort nor ledger. A finalized weekly summary persists its snapshot and ledger version and is not recomputed from the latest active plan. Zero denominator returns null. Late/corrected check-ins require a separately approved explicit versioned restatement; D-04 remains unchanged. See [D-09](decisions/D-09-archive-impact-and-completion-rate.md).

## Error and status dictionary

| HTTP | code / condition |
|---|---|
| 400 | VALIDATION_FAILED, invalid local week, type, time, effort, importance |
| 401/403 | UNAUTHENTICATED / ACCESS_DENIED, common response envelope |
| 404 | RESOURCE_NOT_FOUND (including foreign ownership), PROFILE_REQUIRED |
| 409 | STALE_INPUT, STALE_REVISION, BUSY_CONFLICT, ARCHIVE_CONFIRMATION_REQUIRED, RUN_IN_PROGRESS, CHECK_IN_EXISTS, REPLAN_REQUIRED, IDEMPOTENCY_CONFLICT, PROTECTED_SESSION |
| 422 | NO_ELIGIBLE_TASKS, INVALID_PLAN, PINNED_CONFLICT, INVALID_SESSION, INCOMPATIBLE_TASK_STATE |
| 428 | PRECONDITION_REQUIRED |
| 429 | RATE_LIMITED |
| 503 | SERVICE_UNAVAILABLE (e.g. queue saturation before accepting run); retry guidance |

`fieldErrors` remains Map<String,String> baseline; structured conflict details require backward-compatible extension `details` object (D-10); never stuff JSON into message. Preserve requestId header and common response envelope. OpenAPI spec generated/contract tested during implementation; this document is design, not generated OpenAPI. Add negative authorization and stale-state tests for each endpoint.
