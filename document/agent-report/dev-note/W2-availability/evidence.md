# Evidence — W2 implementation

[Index](../W2-availability.md) · [Plan baseline evidence](../../dev-plan/W2-availability/evidence.md) · [Test report](test-plan-report.md)

## Environment and artifacts

QA ran on isolated MySQL 8.0.45 bound to `127.0.0.1:33322`; browser API used port 18781 and Vite port 15173. Browser and legacy schemas/users were distinct. Browser registration used fictional usernames (the signup form has no email field); API fixtures used `example.invalid` addresses. Credentials and scripts remain under the temporary QA directory and are not included here.

Sanitized evidence files: [browser 17 checks](evidence/browser-e2e-results.json), [mobile 5 checks](evidence/mobile-validation-results.json), [API 12 checks](evidence/api-matrix-results.json), [supplemental API 33 checks](evidence/supplemental-api-results.json), [overlap/concurrency 10 checks](evidence/supplemental-concurrency-results.json), [audit immutability](evidence/audit-immutability-result.json), [V3 upgrade](evidence/legacy-upgrade-result.json), [DB constraints: 9 rejections](evidence/database-constraint-results.json), [final FE summary](evidence/frontend-final.json).

Selected screenshots: [weekly grid](evidence/browser/weekly-grid-empty-desktop.png), [mobile grid](evidence/browser/weekly-grid-mobile-fresh.png), [conflict confirmation](evidence/browser/conflict-confirmation.png), [retry after committed response loss](evidence/browser/retry-confirmed-write.png), [sleep validation](evidence/browser/validation-sleep-24-05-59.png), [quick mark](evidence/browser/weekly-grid-quick-mark.png).

Blank-schema V1–V4 migration and health were checked on the pre-final jar; V4 SQL was unchanged thereafter. V3→V4 upgrade, final backend gate, and API/browser runs used the final implementation. The V3 fixture retained profile and legacy receipt; login and receipt replay succeeded. MySQL rejected invalid sleep bounds, invalid busy bounds, and an invalid owner FK with CHECK/FK errors. Audit JSON remained byte-for-byte unchanged across PATCH and DELETE in the independent API check.

## Verified findings and retests

| Finding | Initial evidence | Resolution and retest |
|---|---|---|
| F-W2-BE01 | Initial independent Gradle gate failed PMD on duplicate test literal. | Test helper/constants corrected; final clean check bootJar passed 110 tests and quality gates. |
| F-L03-01 / F-L03-02 | Initial UI lacked shared 24-hour grid/sleep overlays and used minute-of-day inputs. | Grid, overlays, HH:mm and 24:00 retested in browser; PASS. |
| F-W2-UI03 | Week changes could leave quick date stale; initial week used browser locale. | HCM week initialization and quick-date reset retested; PASS. |
| F-W2-UI04 | Late old-account mutation failure could reopen a conflict dialog. | Real held 409 delivered after account switch; no stale dialog; PASS. |
| F-W2-FE05 | Ambiguous write could hide retry while retaining pending command. | Dropped response after server commit; same-key retry replayed one write; PASS. |
| F-W2-FE06 | Reactive DTO cloning raised DataCloneError before confirmed write reached API. | Explicit DTO copy; conflict confirmation persisted both blocks; PASS. |
| F-W2-UI07 | Half-day labels implied shorter periods than actual 00–12 and 12–24 ranges. | Labels now state exact ranges; focused 9/9 and type-check PASS; browser quick-mark evidence verifies persisted range. |

All listed findings were fixed and retested. No unresolved product defect was found in this QA pass. D-13 remains an owner decision on retention policy, outside this QA scope.

## PR #3 follow-up

[Review regression evidence](evidence/review-regressions.md) records three failures reproduced on the reviewed commit, the successful follow-up browser run and direct MySQL verification. See [R01–R13 results](test-plan-report.md#regression-mapping).
