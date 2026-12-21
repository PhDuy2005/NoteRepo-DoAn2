# 01 — System architecture

[Entry point](00-SYSTEM-DESIGN.md) · [Domain](02-domain-model.md) · [Decisions](08-decision-register.md)

## Context & constraints

Sản phẩm hỗ trợ sinh viên UIT lập kế hoạch tuần, không phải LMS. Một developer, 13 tuần, 10–15h/tuần theo requirements gốc (không suy diễn rằng còn đủ 13 tuần kể từ ngày thiết kế). Tối ưu khả năng demo, độ tin cậy và chi phí LLM. Giữ Java 21, Boot 4.1.3, Gradle 9.9.3, Spring AI 2.0.3 hiện có; không tự nâng version. FE Vue + TS. MySQL 8.4. Không thêm broker, Redis, vector DB, microservice hay Kubernetes trong MVP.

```mermaid
flowchart LR
  Student --> Vue[Vue SPA]
  Vue -->|HTTPS JSON Bearer JWT| BE[Spring Boot modular monolith]
  BE --> DB[(MySQL 8.4)]
  BE -->|De-identified structured requests| OpenAI[OpenAI-compatible endpoint]
  BE -->|De-identified structured requests| Ollama[Ollama]
  BE --> Health[Actuator health / safe metrics]
```

## Module boundaries

| Package | Ownership | Public application interface |
|---|---|---|
| user / security / common | Existing authentication, RBAC, errors | CurrentUser, existing endpoints |
| profile | StudentProfile, preferences, domain input lock | ProfileService, PlanningInputGuard |
| availability | BusyBlock; interval arithmetic, free slots | AvailabilityService, AvailabilityQuery |
| course | Course, archive | CourseService, CourseQuery |
| task | AcademicTask, effort accounting, estimate | TaskService, TaskQuery, EffortService |
| plan | WeeklyStudyPlan, PlanRevision, StudySession, PlanSession, warnings, override audit | PlanService, SessionService, PlanQuery, ConstraintValidator |
| progress | SessionCheckIn, summary | ProgressService, ProgressQuery |
| planning | PlanningRun, input snapshots, candidate/validation, orchestration | PlanningOrchestrator, PlanningRunService |
| planning.agent | Strategy orchestration and provider adapters, native bounded tools and typed output | Agent ports; no persistence writes |
| explanation | grounded reason rendering | ExplanationService; uses plan evidence |

Each business package uses `controller`, `service`, `repository`, `domain/entity`, `domain/dto/{request,response}` where applicable. Pure algorithms under `domain/policy` or `planning/algorithm`. No controller→repository or cross-module repository access; expose application/query ports with immutable DTOs. Avoid JPA relationships across aggregates in Java: scalar IDs + DB foreign keys. Use Spring constructor injection, transactions at service boundary, dependency rules tested. No global shared business utility dumping ground.

```mermaid
flowchart TD
  API[REST controllers] --> Auth[CurrentUser / security]
  API --> Prof[profile]
  API --> Av[availability]
  API --> C[course]
  API --> T[task]
  API --> P[plan]
  API --> Pr[progress]
  API --> O[planning orchestration]
  Av --> Prof
  C --> Prof
  T --> C
  T --> Prof
  P --> Prof
  P --> Av
  P --> T
  Pr --> P
  Pr --> T
  O --> Prof
  O --> Av
  O --> T
  O --> P
  O --> A[agent ports]
  O --> V[deterministic validator]
  P --> V
  E[explanation] --> P
```

`plan` must not import `planning` or `progress` service; plan reads a narrow check-in projection via a read port implemented outside plan, or shared query adapter; no Spring bean cycle. `course` archive delegates through an application coordinator to task/plan checks (not course→task→course). Pure validator accepts immutable snapshot, does not call services. Cross-module commands use top-level orchestration service and one DB transaction; read-only projections are not independent writes.

## Consistency protocol

Every domain mutation after onboarding acquires the owner profile row `FOR UPDATE` first; lock order profile → course/task (ascending ID) → weekly plan → run/session/check-in as needed. Use profile `input_version` monotonically incremented for profile/availability/course/task changes, effective active schedule change, or check-in. Draft creation/edit and run status changes do not increment it. Initial profile creation relies on unique PK and maps conflict to retry/409. Coarse per-owner serialization is deliberate: one user, low write throughput; prevents phantom overlap and check-in/apply races. Never hold locks during network requests. LLM orchestration captures a consistent immutable snapshot in short tx under profile lock, releases it, then computes; result publication re-locks and compares input version and base active revision. Apply revalidates live data, plan revision, protected sessions and run cutoff against current clock; stale → 409, regenerate/replan, no partial writes. Version changes in unrelated week may conservatively invalidate a draft. No DB transaction spanning LLM call.

## Core paths

```mermaid
sequenceDiagram
  participant S as Student
  participant B as API/service
  participant D as MySQL
  participant A as Configured planning strategy
  S->>B: POST planning-runs
  B->>D: lock owner, capture inputs and base active revision, save run
  B-->>S: 202 + runId
  B->>A: bounded orchestration outside tx
  A-->>B: candidate + reasons
  B->>B: deterministic validation
  B->>D: lock owner, compare versions, persist valid DRAFT
  S->>B: GET run / plan revision
  S->>B: POST revision/apply
  B->>D: lock owner, revalidate, supersede old ACTIVE atomically
  B-->>S: new ACTIVE revision
```

Async run implementation: DB-backed status and bounded local worker pool (single application instance MVP); poll 500ms–1s; periodic dispatcher claims queued jobs atomically, marks abandoned RUNNING as FAILED after lease timeout on restart; no indefinite stuck RUNNING. Max one outstanding generation per owner/week (check under owner lock); duplicate request via idempotency key. No automatic application. See file 05 for deadlines. Standalone scheduler for abandoned-run recovery only; no hidden auto replan.

## Frontend

Vue/TS + routing + typed API client; Pinia/Vite proposed, pending D-12. Screens per recorded Figma snapshot (not reverified): onboarding/profile, courses, tasks, availability, weekly calendar, generate config, draft review, replan diff, session edit, check-in, explanation, dashboard/progress. Separate active and draft state; keep previous active while polling. Display warnings with text and severity, not color alone. No automatic Apply. Calendar local timezone, 24-hour. Store access token in memory baseline, omit stale Authorization on login/register; 401 prompts re-login (no refresh in baseline), never retry mutating request blindly. On 409 refetch state, preserve user input if possible. User-facing errors map code to Vietnamese. FE cannot authorize by hiding buttons alone.

## Deployment and security

One Spring process + MySQL; static Vue via reverse proxy; same-origin `/api` in production, explicit dev CORS; HTTPS, request size/rate limits login/register/planning, DB network isolation/TLS where applicable, external secrets for JWT and provider authentication where required. Do not include keys/passwords in Git or agent prompts. Health no details; log requestId/runId/error code and timing, not sensitive payloads. User role only own domain objects; ADMIN account management does not imply access to student data. Authorization from authenticated principal, never body userId. Recovery: DB backups and restore rehearsal; persist revisions/check-ins before HTTP success, no in-memory-only state. CI existing quality gates, add domain tests; require review before merge (branch protection not verified).
