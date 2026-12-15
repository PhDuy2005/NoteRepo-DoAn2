# Test Plan and Report — W2

[Index](../W2-availability.md) · [Plan test cases](../../dev-plan/W2-availability/test-plan-report.md) · [Evidence](evidence.md)

## Test Plan

Planned scenarios remain in the [dev-plan T01–T08](../../dev-plan/W2-availability/test-plan-report.md#kịch-bản-và-kết-quả-kỳ-vọng). The actual report below records executed commands and distinct harness totals; API suites may cover overlapping behaviors and are not deduplicated into one unique-case count.

## Test Report

**Backend — PASS.** From `BE/EduMate/EduMate`, ran `& "$env:TEMP\edumate-w2-isolated\run-test.ps1" --no-daemon clean check bootJar`. Final: `BUILD SUCCESSFUL`, 110 JUnit (64 unit, 46 integration), no failures/errors/skips; Checkstyle, PMD, JaCoCo and bootJar passed. JaCoCo line coverage 823/901 (91.34%), branch 446/615 (72.52%). An earlier run exposed F-W2-BE01; after test-only correction, final gate passed. Explicit Spring binding names and `@Repository` declarations were checked in source.

**Frontend — PASS.** In `FE`, ran `npm.cmd ci`, then the final post-UI07 chain `npm.cmd run type-check`, `npm.cmd test -- --run`, and `npm.cmd run build`; 18 files / 91 tests passed, build successful. The UI07 focused run was 9/9 plus type-check. See [final FE summary](evidence/frontend-final.json). `npm ci` reported existing dependency advisories (8 moderate, 2 critical); dependency files were not changed.

**Migration/constraints — PASS.** Blank schema reached V1–V4 and healthy service (blank migration used pre-final jar; V4 SQL unchanged). Final jar upgraded a V3 schema containing a profile and legacy receipt; data survived and the old receipt replayed. Nine direct MySQL rejection cases passed, covering sleep bounds, busy range and recurrence shape, owner FK, and composite audit FK. Each invalid insert/update was isolated in a transaction and rolled back. See [migration](evidence/legacy-upgrade-result.json) and [constraints](evidence/database-constraint-results.json).

**HTTP — PASS.** Independent harnesses on the isolated app: 12/12 API checks, 33/33 supplemental validation/idempotency checks, 10/10 overlap/concurrency checks, and 5/5 audit immutability steps. These are separate harness totals, not unique scenarios. Together they exercise T03–T06/T08; dedicated DB assertions for rollback/concurrency are supplied by the backend integration suite, not by the supplemental HTTP harnesses.

**Browser — PASS.** Playwright against real Vite + API: 17/17 main checks and 5/5 fresh mobile/validation checks. Covered registration/login, sleep defaults and edit/relogin, grid, CRUD, conflict cancel/confirm, totals, quick marking, week navigation, account isolation, stale tab, held 409 after account switch, committed-write lost response and same-key retry, mobile horizontal scroll, and Calendar route. No page errors. Screenshots and sanitized result JSON are linked in [Evidence](evidence.md).

### Executed runtime harnesses

All scripts and logs below remained under `%TEMP%\edumate-w2-isolated`; no credentials are embedded in the report. The sanitized result artifacts are linked above.

| Layer | Executed command / steps | Result |
|---|---|---|
| Main browser | `node %TEMP%\edumate-w2-isolated\browser-e2e.cjs` against Vite `http://127.0.0.1:15173` and API `http://127.0.0.1:18781/api/v1` | 17/17 PASS |
| Mobile/validation browser | `node %TEMP%\edumate-w2-isolated\mobile-validation.cjs` in fresh 390px Chrome context | 5/5 PASS |
| Independent API | `node %TEMP%\edumate-w2-isolated\api-matrix.cjs` against isolated API | 12/12 PASS |
| Supplemental API | `python %TEMP%\edumate-w2-isolated\supplemental-api.py` against same isolated app/schema | 33/33 PASS |
| Overlap/concurrency API | `python %TEMP%\edumate-w2-isolated\supplemental-concurrency.py` against same isolated app/schema | 10/10 PASS |
| Audit snapshot API | `node %TEMP%\edumate-w2-isolated\audit-immutability.cjs` | 5/5 steps PASS; snapshot unchanged after PATCH and DELETE |
| Legacy migration | `node %TEMP%\edumate-w2-isolated\legacy-upgrade-check.mjs` plus V3 fixture registration/receipt seed and final-app restart | V3→V4 PASS, legacy receipt replay PASS |
| Direct DB constraints | `java --class-path <mysql-connector-j-9.6.0.jar> %TEMP%\edumate-w2-isolated\ConstraintFollowup.java` using temporary environment credentials | 9/9 expected CHECK/FK rejections PASS, all rolled back |

### T01–T08 mapping

| ID | Result | Evidence / limit |
|---|---|---|
| T01 | PASS | Unit plus API/browser totals: defaults 112h, initial busy arithmetic 110h next week/108h after Monday overlap; confirmed overlap retains both. |
| T02 | PASS | Unit and API boundary/adjacency/full-day coverage. |
| T03 | PASS | Supplemental HTTP malformed/null/type/bounds/week/auth cases; owner isolation also browser checked. |
| T04 | PASS | HTTP overlap matrix, changed/stale confirmation fingerprints, self-edit, and audit immutability check. |
| T05 | PASS | Integration rollback/concurrency plus HTTP missing headers, replay/body/version and concurrent same-version write. |
| T06 | PASS | Blank/V3 migrations, repository/service boundary and all nine targeted direct DB rejection cases passed. |
| T07 | PASS | Real browser CRUD, dialogs, mobile, week/account changes, retry and route regression. |
| T08 | PASS | Default/one-field sleep patch, invalid sleep variants, relogin and recalculation; wrong type and constraints checked. |

### User E2E checklist

**PASS:** A/B login and ownership; initial sleep/profile values; 24-hour week grid; weekly CRUD; one-off date scope; conflict cancel/confirm; totals and overlap union; sleep update/restore; week navigation; whole-day and half-day quick mark/archive; mobile scroll; validation error and unchanged profile; relogin persistence; stale-tab draft preservation; held 409 after account switch; lost-response same-key retry; Calendar route regression; legacy receipt replay via API; zero browser page errors. See the linked browser results and selected screenshots. Browser evidence does not replace DB rollback evidence or prove every listed HTTP input independently; those layers are identified above.

All planned T01–T08 scenarios have evidence recorded. Approval of D-13 retention policy remains outside the test matrix and open in the decision register.

## PR #3 review regressions

### Executed checks

| Layer | Command | Result |
|---|---|---|
| Backend, from `BE/EduMate/EduMate` | `& "$env:TEMP\edumate-w2-isolated\run-test.ps1" --no-daemon clean check bootJar` | PASS. 110 tests, zero failures/errors/skips. Checkstyle, PMD, JaCoCo report and bootJar passed on isolated MySQL 8.0.45. |
| JaCoCo, from `BE/EduMate/EduMate` | `& .\gradlew.bat --no-daemon jacocoTestCoverageVerification` | PASS. Report recorded 823/901 lines (91.34%) and 446/615 branches (72.52%). The build declares no minimum coverage rule. |
| Frontend, from `FE` | `npm.cmd run type-check`, `npm.cmd test -- --run`, `npm.cmd run build` | PASS. 18 files, 112 tests, zero failures. Store 16 tests, view 21. Earlier integration run failed because the view mocks lacked the new lifecycle methods. Final run used the updated mocks and opened-dialog assertion. |
| Browser plus real API, from repository root | `node --test FE/scripts/w2-availability-browser.test.cjs` | PASS 5/5 on Chrome, Vite and Spring Boot backed by MySQL. Fixture run `713ce190`. |
| Reviewed baseline, from repository root | `node --test --test-name-pattern 'R01\|R05\|R10' FE/scripts/w2-availability-browser.test.cjs` with `W2_TEST_UI=http://127.0.0.1:15174` | Expected FAIL 3/3 on `9a7ea6b`, run `00a107ab`. The retry control disappeared on return, the real 409 did not open a dialog, and Quick Mark revision left the form in the original edit state. |
| Direct DB replay check | Run the [SQL in the review evidence](evidence/review-regressions.md#mysql-verification) on fixture run `713ce190` | PASS. One archived block, input version 3, exactly one availability receipt for each of POST, PATCH and DELETE. |
| Restart persistence of an uncertain command | N/A | NOT RUN. Recovery applies within the current authenticated SPA session. |
| Repeat historical populated V3 upgrade and direct constraint matrix | See earlier QA commands above | NOT RUN in this review pass. The rebuilt jar was checked on a fresh V1–V4 schema; backend and migration files have no follow-up changes. |

### Regression mapping

| ID | Finding | AC | Result and exercised layer |
|---|---|---|---|
| R01 | 01 | AC01 | PASS. Store and view successful reload, Chrome reload before route round-trip. |
| R02 | 01 | AC01 | PASS. Store, view and Chrome intentionally failed week read. |
| R03 | 01 | AC01 | PASS. View remount and Chrome route round-trip in the same session. |
| R04 | 01/02 | AC07 | PASS. Store verifies exact arguments including confirmation fingerprint. Chrome compares request URL, body, key and version across POST/PATCH/DELETE replays. |
| R05 | 02 | AC04 | PASS. View and Chrome real 409. View also exercises a conflict arriving after unmount. |
| R06 | 02 | AC04, AC07 | PASS. View checks changed fingerprint and explicit reconfirmation. Chrome confirms the real fingerprint with a newly keyed command. |
| R07 | 02 | AC01, AC07 | PASS. View exercises stale retry and original draft recovery. Existing backend integration covers stale version handling. |
| R08 | 02 | AC01, AC07 | PASS. Store, view and Chrome verify a successful replay followed by read failure enters reload-only recovery. |
| R09 | 01/02 | AC01, AC07 | PASS. Store and Chrome repeat a network failure and recover the same command. |
| R10 | 03 | AC02, AC04, AC05 | PASS. View and Chrome verify editable original inputs, 00:00–24:00 boundaries and no implicit write. |
| R11 | 03 | AC04, AC05 | PASS. View verifies parked draft across remount. Chrome restores an existing edit and verifies the underlying block remains unchanged. |
| R12 | 01/02 | AC06 | PASS. Store checks the result of an in-flight retry after identity change. Chrome switches accounts while an uncertain command is pending. |
| R13 | 01/02 | AC07 | PASS. Store and view prevent duplicate retry. Chrome double-click and MySQL row, version and receipt counts corroborate single application. |

The changed-fingerprint and stale-retry UI branches have automated view coverage. The new live browser suite exercises a real stable-fingerprint 409 and representative recovery paths. See [review evidence](evidence/review-regressions.md) for reproducibility, the observed database state and remaining verification limits.

### Calendar-first UI verification · 2026-12-15

The API-backed `/availability` screen now opens on the weekly calendar. The mock route retains its existing form. The following checks used a local development server and synthetic accounts. They do not change the approval status of W2.

**Chrome — PASS**. Run `337c76e5` passed all six scenarios with the local API. From the repository root, the PowerShell command was

```powershell
$env:NODE_PATH="$env:TEMP\edumate-w2-isolated\pw\node_modules"
$env:W2_TEST_CHROME='C:\Program Files\Google\Chrome\Application\chrome.exe'
$env:W2_TEST_UI='http://localhost:5173'
$env:W2_TEST_API='http://localhost:8080/api/v1'
node --test FE/scripts/w2-availability-browser.test.cjs
```

| Browser scenario | Result | Evidence |
| --- | --- | --- |
| POST, PATCH and DELETE after lost responses | PASS | Each replay reused the command and version. The API returned the expected saved titles and versions. |
| Conflicting write on retry | PASS | Explicit confirmation used a new key. Two coincident one-hour cards occupied separate lanes and counted as one busy hour. |
| Read failure after a replay | PASS | Reload recovered the committed result without a fourth write. |
| Quick mark during an unsaved edit | PASS | Revision showed 00:00–24:00 and restored the parked edit without changing the saved record. |
| Account switch | PASS | The second account started with empty data and no previous pending command. |
| Calendar interactions | PASS | Reversed drag selected 09:00–10:00. Week navigation, list view, Today, 375 px day selection and touch input worked. Computed top and bottom borders were 2 px or more, and adjacent cards in the fixture had a 4 px gap within browser rounding. |

**Visual review — PASS**. Local Chrome fixture `f296c590` rendered three consecutive weekly blocks from 08:00 to 11:00. See the [desktop calendar](evidence/browser/availability-adjacent-1366.png) and [mobile calendar](evidence/browser/availability-adjacent-375.png). Intervals under 15 minutes use narrower borders and reduced spacing to fit the time scale. The list view preserves exact times. Physical mobile devices and other browser engines were **NOT RUN**.

**Earlier failures**. Run `1681ddae` failed five scenarios because an open drawer blocked recovery actions or lacked a reachable draft restore action. The revised screen closes blocking overlays on uncertain writes and places restore inside the drawer. Intermediate Vue runs failed while selectors still targeted the removed inline form. Intermediate type checks also caught unsupported array methods and test helper types.

**Frontend gates — PASS**. In `FE`, `npm.cmd run type-check` and `npm.cmd run build` succeeded. A concurrent `npm.cmd test` run had three 5-second timeouts in authStore, appShell and apiAppShell. A standalone rerun of `npm.cmd test` passed all 146 tests in 25 files, including 21 AvailabilityView regressions. The backend suite was **NOT RUN** for this frontend change.
