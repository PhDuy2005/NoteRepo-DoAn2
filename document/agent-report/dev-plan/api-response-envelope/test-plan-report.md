# Test Plan and Report

## Test plan

1. Backend: focused serialization/advice/error-mapper tests, then `./gradlew check` from `BE/EduMate/EduMate`.
2. Backend HTTP: exercise success 200/201, pagination, no double wrapping, headers, 204/HEAD, 400 validation, 401/403 filters, 404, 409 STALE_INPUT details, 500, CORS, `/error`, and out-of-scope routes/content types.
3. Frontend: targeted client/service tests, then the full FE test suite and normal project type/build checks.
4. Runtime: authenticate and edit a task in the actual FE against the actual BE; capture HTTP status/body/header evidence and run/version identifiers.

## Test report

| Check | Status | Command/evidence |
|---|---|---|
| Backend checks | NOT RUN | No command run for this plan. |
| Backend HTTP matrix | NOT RUN | No runtime request run. |
| FE tests | NOT RUN | No command run for this plan. |
| FE/BE authenticated task edit | NOT RUN | No browser/runtime flow run. |

Do not change NOT RUN without exact command or runtime evidence. Test plan and test report are separate; update actual outcomes in a corresponding dev-note when implementation evidence exists.
