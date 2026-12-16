# Acceptance Criteria

[Chỉ mục](../W5-planning-foundation.md). Tất cả **PENDING**; nguồn và policy chờ duyệt ở [requirements](requirements.md), [ADR](minor-adr.md).

| ID | Điều kiện nghiệm thu | Planned evidence |
|---|---|---|
| W5-AC01 | Owner/week duy nhất, immutable revision/session, stable IDs và pointers nhất quán | MySQL migration + constraints + transaction tests |
| W5-AC02 | Query không lộ dữ liệu owner khác kể cả ADMIN; envelope đúng | Controller/security integration |
| W5-AC03 | Mỗi BR validator có pass/fail/boundary; model không bypass | Table-driven pure tests và fixture rule IDs |
| W5-AC04 | Demand/reservation/protected sets đúng, schedule không giảm effort | Cross-week/boundary fixtures + persisted effort unchanged |
| W5-AC05 | Fallback deterministic, mọi output revalidated; no-capacity/residual có warning | Repeatability + adversarial/generated cases |
| W5-AC06 | Session archive history/ongoing policy đọc dữ liệu thật; capability chưa an toàn vẫn unavailable | Provider integration, Clock/race fixtures; Apply closure ở W6 |
| W5-AC07 | Persistence queries chỉ ở repository interfaces; migration và audit không phá W1–W4 | Static review + regression |

W5-AC06 không đóng toàn bộ D-09: [W6 AC](../W6-generation/acceptance-criteria.md) phải chứng minh atomic Apply. Không có miễn T07 W4 tự động cho các race tests mới.
