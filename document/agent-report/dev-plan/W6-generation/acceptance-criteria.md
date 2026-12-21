# Acceptance Criteria

[Chỉ mục](../W6-generation.md). Tất cả **PENDING**. Trace: [requirements](requirements.md), [design](detail-design.md).

| ID | Điều kiện | Planned evidence |
|---|---|---|
| W6-AC01 | Four genuine strategies; dynamic delegation, bounded parallel, privacy and strict untrusted output | Contract tests and real provider capability tests |
| W6-AC02 | Run durable, bounded queue/lease/recovery, late result không publish | Restart/CAS/deadline fault injection |
| W6-AC03 | Chỉ validated fresh draft publish, active không đổi trước Apply | Integration và provider timeout/429/malformed fallback |
| W6-AC04 | UC06 review/Apply/discard explicit; stale/race/replay an toàn | MySQL transactional tests, exact digest/precondition |
| W6-AC05 | D-09 archive+Apply atomic, ongoing/history/pin đúng, rollback/replay | Failure injection mỗi bước + concurrent edit/check boundary |
| W6-AC06 | FE dùng API thật, poll dừng, no tasks/no capacity/overload/fallback/error/stale có UI | Component/API tests và browser evidence |
| W6-AC07 | Owner isolation và envelope/status/headers/204 đúng | Security + OpenAPI/runtime contract |
| W6-AC08 | Ghi measured latency, fallback rate, model/config/prompt/rule version; không tuyên bố NFR khi chưa đo | Benchmark raw samples + percentile report |

Gate B v2.0 is PENDING: four genuine strategies, delegation and overlap evidence, deadline, rescue/fallback, ownership, stale and Apply protection, privacy, provider capability, comparative corpus and full regression/E2E. Fallback does not establish AI success.

