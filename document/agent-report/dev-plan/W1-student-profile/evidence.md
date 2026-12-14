# W1 — Evidence

## Baseline evidence

Facts below were checked against baseline `main@5ad1e37` while preparing the implementation plan, before W1 implementation. They explain the planned integration points; they are not implementation test results.

| Baseline fact | Source | Planning implication |
|---|---|---|
| W0 integration fixture reads `DB_URL` and cleans `user_role`/`app_user`. | [BackendIntegrationTests.java](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/BackendIntegrationTests.java) | Before tests that delete fixtures, verify the effective Spring datasource as well as configured URL; with V3, clean dependent rows before parent rows. |
| Backend baseline has V1/V2, JWT and `CurrentUser.id`. | Backend source/config at baseline | Reuse current authentication identity and error envelope. |
| `/profile` view exists and calls a mock-only profile store. | [ProfileView.vue](../../../../FE/src/views/ProfileView.vue) | Add API mode while retaining mock mode. |
| HTTP client adds Bearer token and passes API errors to callers. | [httpClient.ts](../../../../FE/src/services/httpClient.ts) | Reuse the shared client for profile API calls. |

Implementation findings and all actual checks are recorded only in [W1 dev-note Evidence](../../dev-note/W1-student-profile/evidence.md) and [W1 dev-note Test Report](../../dev-note/W1-student-profile/test-plan-report.md).
