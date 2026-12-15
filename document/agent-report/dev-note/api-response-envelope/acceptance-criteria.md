# Acceptance Status

| ID | Status | Evidence / remaining work |
|---|---|---|
| AC01 200/201 envelope and matching status | PARTIAL PASS | BE focused envelope tests PASS; live unauthenticated 401 matches status. Successful HTTP 200/201 API paths not directly smoke-tested. |
| AC02 pagination unchanged and no double wrapping | PARTIAL PASS | FE client focused tests preserve a raw DTO with its own `data`; BE focused advice tests pass. Real paginated HTTP response still not verified. |
| AC03 excluded statuses/methods/content | PARTIAL PASS | Advice tests cover selected exclusions; complete HEAD/204/205/206/304, redirect, attachment, SSE/text, Actuator/OpenAPI matrix remains NOT RUN. Content-Length stale header behavior NOT VERIFIED. |
| AC04 MVC/security errors | PARTIAL PASS | Focused error tests and live unauthenticated 401 PASS; complete 400/403/404/409/500 matrix NOT RUN. |
| AC05 CORS and `/error` | PARTIAL PASS | `/error` fallback implemented; focused 2-case test PASS. CORS and full error dispatch matrix NOT RUN. |
| AC06 headers preserved | PARTIAL PASS | Live 401 preserved request/security/cache/auth headers; full header matrix including `X-Input-Version` and `Location` NOT RUN. |
| AC07 FE parsing paths | PASS, focused | FE focused client/service/Tasks tests PASS 35/35, including envelope errors and raw DTO compatibility. |
| AC08 version + 204 handling | PARTIAL PASS | Focused FE tests include 204 and error status mismatch; full coverage of version header preservation NOT established. |
| AC09 authenticated task edit runtime | PASS, isolated smoke | Synthetic user login 200, profile/course/task creates 201, FE task PATCH edit 200; rendered `[SIM] Envelope task edited`. Run `api-envelope-20261216-0005`; [sanitized scenario evidence](evidence/browser-smoke-2026-12-16.json). Startup commands recorded in Test Report; inline Playwright `node -e` harness was not saved. |
| AC10 owner decision and approved docs | PASS | Owner message 2026-12-15 resolved API-ENV-01; approved API contract amended. |

Overall acceptance remains PENDING; successful authenticated workflow and complete response matrix remain open.

