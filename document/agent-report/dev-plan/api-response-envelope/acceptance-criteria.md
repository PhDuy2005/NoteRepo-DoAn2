# Acceptance Criteria

| ID | Acceptance criterion | Evidence required |
|---|---|---|
| AC01 | In-scope 200 and 201 responses have exactly the four outer fields and matching HTTP status. | BE serialization/integration tests |
| AC02 | Existing `data` shape, including pagination, remains unchanged; pre-enveloped data is not double wrapped. | BE tests for page and envelope |
| AC03 | 204/205/206/304, HEAD, redirect, attachment, SSE/text, Actuator, and OpenAPI behavior remains outside wrapping; no forbidden body is emitted. | BE integration tests |
| AC04 | 400 validation, 401/403 filter/security, 404, 409 STALE_INPUT with details, and 500 use the agreed envelope and preserve status. | MVC/security/filter tests |
| AC05 | CORS rejection and `/error` fallback for API requests follow the agreed error contract; status and headers are preserved. | Filter/error dispatch tests |
| AC06 | Existing headers including `X-Input-Version`, `Location`, `Cache-Control`, and security headers remain intact. | Response assertions |
| AC07 | FE `apiRequest()` and raw-response service paths share envelope parsing; DTO parser receives `data`; `HttpClientError` receives error/message. | FE unit tests |
| AC08 | FE preserves version headers and handles 204 before parsing; no shape-based legacy unwrap fallback. | FE unit tests/static inspection |
| AC09 | Authenticated FE/BE flow logs in and edits a task successfully with the new contract. | Real browser + backend evidence |
| AC10 | Owner resolves API-ENV-01 and approved contract documentation is amended only under that explicit resolution. | Recorded owner decision/date and approved-doc change if authorized |

All criteria remain PENDING until verified and decision status is resolved.
