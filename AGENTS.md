# Repository contribution process

This repository contains approved application requirements, implementation plans, development notes, and application code. Keep their authority and status distinct.

## Documentation status and boundaries

- Treat `document/approved-application-docs/` as approved application requirements and shared design references. Change it only when the user explicitly asks to amend approved content; an implementation-plan approval does not amend product requirements or approve its proposals.
- Treat `document/agent-report/dev-plan/` as implementation planning and `document/agent-report/dev-note/` as optional evidence and progress notes. Create/update a dev-note only when there are new implementation outcomes, verification evidence, deviations, decisions, or blockers relative to its plan; do not create placeholders or duplicate plan content. Label proposals, assumptions, open decisions, and verified facts explicitly.
- Link each plan claim to its source or repository evidence. Preserve unresolved conflicts as decisions to resolve; do not convert a recommendation into a requirement.
- Keep the original plan pathname as its index when splitting a plan into related files. The index should state scope, status, approval context, current test state, and link each section.
- Split each project plan and development note into an index plus six linked documents: Root Requirements, Detail Design, Evidence, AC (Acceptance Criteria), Test Plan/Report, and Minor ADR (small rationale/alternatives/decision record). Keep Test Plan and Test Report as distinct sections. For any area that does not apply, include a brief N/A statement with the reason.
- The `dev-plan` owns scope, requirements references, design intent, baseline evidence, acceptance criteria, and planned checks. When a corresponding `dev-note` exists, it is the authoritative home for implementation status, actual test outcomes, runtime evidence, and remaining defects; link between both indexes and from plan Evidence/Test Plan to the note report. Do not duplicate implementation results in the plan. Do not add note links where no corresponding note exists.
- Keep test plan separate from test report. Report each check in `dev-note` as PASS, FAIL, or NOT RUN with exact commands and evidence; never imply a check was run when it was only planned.
- Backend architecture rule: declare runtime persistence methods and queries on repository interfaces (including Spring Data derived methods or annotated `@Query`). Services call those interfaces and own business/transaction coordination. Services must not issue SQL, JPQL, `JdbcTemplate`, `EntityManager`, or other ORM queries directly. Record violations and leave acceptance pending until reviewed and fixed.
- Java may use manual builders, Lombok `@Builder`, and other Lombok annotations already supported by the build when they fit existing backend conventions. Builders and generated code must preserve constructor/factory/domain invariants; retain JPA's protected no-argument constructor and the existing restrictions against `@Data`, whole-entity setters, and relationship-traversing generated methods.
- Track owner decisions openly with decision ID, question, options/recommendation, consequence, and status. Record the decision source and date when resolved.

## Agent workflow and operational improvements

- Before editing, inspect applicable guidance, current status, and the specific source requirements/code. Limit changes to the requested scope and avoid overwriting unrelated work.
- Keep local test artifacts inside this checkout. Use `.tmp/evidence/<phase>/<run>/` for captures, logs, probes, and reports, and separate scratch directories under `.tmp/` for disposable test databases and build caches. Use a fresh directory for reruns so earlier evidence stays intact.
- Agents may propose creating or updating a reusable skill when they find recurring operational work that could be made cheaper or more reliable. The proposal should identify the repeated task, expected time/error reduction, maintenance cost, example trigger, and a small draft scope. Proposals are welcome in plans or handoffs; do not claim a skill exists until it is actually created and reviewed.
- Report changed files, rationale, checks actually run, outcomes, and outstanding decisions or blockers. Do not commit unless requested.
