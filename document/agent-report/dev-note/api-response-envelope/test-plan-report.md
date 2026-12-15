# Test Plan and Test Report

## Test plan

Planned BE checks, response matrix, FE suite/build, and authenticated runtime flow are specified in [dev-plan Test Plan](../../dev-plan/api-response-envelope/test-plan-report.md). This section records actual outcomes separately.

## Test report

Commands ran from the stated module directory.

| Check | Result | Exact command and evidence |
|---|---|---|
| BE focused envelope tests | PASS, 11 tests | From `BE/EduMate/EduMate`: `./gradlew.bat test --no-daemon --tests com.uit.se.doan2.edumate.common.RestResponseTest --tests com.uit.se.doan2.edumate.common.FormatRestResponseTest --tests com.uit.se.doan2.edumate.common.ErrorDispatchFallbackTest`. Includes 2 `/error` dispatch cases. |
| BE full check | PASS | From `BE/EduMate/EduMate`: `./gradlew.bat check --no-daemon`; BUILD SUCCESSFUL, 10 tasks, 153 tests, 0 failures/errors, 1 skipped. Used `.env.w4` `DB_URL=jdbc:mysql://127.0.0.1:3306/edumate_test`; isolated datasource guard passed; DB released. Checkstyle main/test, PMD main/test, JaCoCo report passed. |
| BE Checkstyle focused | PASS | From `BE/EduMate/EduMate`: `./gradlew.bat checkstyleMain checkstyleTest --no-daemon`. |
| Header Content-Length behavior | NOT VERIFIED | Code removes `Content-Length`; mock did not verify stale-header removal behavior. |
| FE focused client/service/Tasks | PASS, 35/35 | From `FE`: `npx vitest run src/services/httpClient.spec.ts src/services/authApi.spec.ts src/services/profileApi.spec.ts src/services/coursesApi.spec.ts src/services/availabilityApi.spec.ts src/views/TasksApiView.spec.ts`. Covers 200/201, error details, mismatched error status, 204, and raw DTO containing its own `data`. |
| FE type-check | PASS | From `FE`: `npm run type-check`. |
| FE build | PASS | From `FE`: `npm run build`. |
| FE full suite | FAIL, 3/189 | From `FE`: `npm test -- --maxWorkers=2`; 186 passed, 3 failures in unchanged `BaseTextField` picker/native-validity tests. Isolated reproduction. `git diff --exit-code HEAD -- FE/src/components/ui/BaseTextField.vue FE/src/components/ui/BaseTextField.spec.ts` exit 0; no clean worktree baseline, so attribution is unresolved. Earlier unbounded `npm test` failed 6/183 including three shell/auth timeouts, which do not persist in the worker-limited run. |
| Live unauthenticated API smoke | PASS, limited | Read-only `curl.exe --max-time 5 -sS -i http://localhost:8080/api/v1/tasks` returned 401 envelope with `statusCode:401`, `UNAUTHENTICATED`, request ID, null data, `WWW-Authenticate`, `Cache-Control:no-store`, and security headers. Verifies only unauthenticated error path; running process identity versus final source is unverified. |
| FE and Actuator reachability | PASS, limited | `curl.exe ... /actuator/health` and `http://localhost:5173/` returned 200; not proof of authenticated task workflow. |
| Full HTTP response matrix | PARTIAL PASS | Isolated real FE/BE browser flow on DB `edumate_test` (FE 5174/BE 18081): login 200/statusCode 200; profile/course/task create 201/statusCode 201; Task edit PATCH 200/statusCode 200, with `X-Input-Version: 1`, `If-Match`, and `Idempotency-Key`; rendered `[SIM] Envelope task edited` visible. Does not cover all statuses/content types/CORS/header exceptions. |
| Authenticated FE/BE task edit | PASS, isolated smoke | Same isolated flow: synthetic user registered and logged in, created profile/course/task, then opened `/tasks`, chose detail → “Sửa” → “Lưu thay đổi”; edited task appeared. Credentials/tokens not logged; services stopped after run. Evidence: [browser-smoke-2026-12-16.json](evidence/browser-smoke-2026-12-16.json), run `api-envelope-20261216-0005`. Harness was inline Playwright `node -e`; no reusable harness script was saved, limiting direct reproducibility. |
| `/error` fallback | PASS, focused only | Covered by `ErrorDispatchFallbackTest` above; full integration matrix remains pending. |

Overall acceptance remains evidence-gated despite the successful focused runtime flow. Startup from repository root: backend imported `.env.w4`, generated ephemeral `JWT_SECRET_BASE64`, set `CORS_ALLOWED_ORIGINS`, then `cd BE/EduMate/EduMate; .\\gradlew.bat bootRun --no-daemon --args='--server.port=18081'`; FE set `VITE_API_BASE_URL` then ran `npm.cmd run dev -- --host 127.0.0.1 --port 5174`. Harness was inline Playwright `node -e`, no reusable script saved. See linked JSON evidence. This smoke does not establish full status/content/header matrix coverage.

