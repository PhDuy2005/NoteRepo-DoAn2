# Detail Design

[Chỉ mục](../W5-planning-foundation.md). Thiết kế dưới đây **PROPOSED**; nguồn: [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md), [UC05/06](../../../approved-application-docs/use-case/use-cases.md), [BR](../../../approved-application-docs/business-rule/business-rules.md), [domain](../../../approved-application-docs/system-design/02-domain-model.md), [database](../../../approved-application-docs/system-design/03-database-design.md), [API](../../../approved-application-docs/system-design/04-api-contract.md), [agent](../../../approved-application-docs/system-design/05-agent-architecture.md), [decision register](../../../approved-application-docs/system-design/08-decision-register.md), [D-09](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md).

| Slice | Công việc / đầu ra | Gate |
|---|---|---|
| W5-A | Chốt ADR, schema/API snapshot và fixtures từng BR; map profile/free slots/tasks hiện có | Owner chọn chính sách trước code phụ thuộc |
| W5-B | StudyPlan unique owner/week; PlanRevision append-only, SessionAllocation snapshot và stable logicalSessionId; active/latestDraft pointers | FK/index/ownership, migration disposable DB |
| W5-C | PlanningSnapshot + normalized intervals, protected set, other-week reservations; validator thuần Clock/rulesVersion | Mỗi BR có negative và boundary fixture |
| W5-D | Fallback greedy deterministic, reason facts, capacity/shortfall | Output luôn chạy lại validator; invalid thì safe failure |
| W5-E | Owner-scoped query plan/revision; Session archive impact provider và future command contract | Không bật INTEGRATED trước khi workflow archive+Apply đầy đủ |

Migration tiếp theo dự kiến V7 sau V6; kiểm tra lại sequence lúc triển khai. Revision không update nội dung; lifecycle/pointers và audit thay đổi trong transaction riêng. DB constraint cho unique owner/week, revision numbering, mapping logical ID không trùng. Query nằm repository interfaces; service chỉ điều phối. Không SQL/EntityManager/JdbcTemplate trong services. JPA protected no-arg, không @Data/whole-entity setters.

Validator nhận snapshot + exact candidate + provenance, trả rule/code/ref/evidence: half-open overlap/adjacency; busy/sleep union; minute alignment, same day/week/cutoff; 30–180 phút và daily cap theo policy; end≤deadline theo ADR; eligible same-owner tasks; cumulative allocation≤remaining sau reservation; priority vector; break; protected/pin/history không đổi. Không coi preferred duration/time là hard constraint khi nguồn chỉ yêu cầu ưu tiên. Residual dưới min và no capacity trả cảnh báo; no eligible tasks khác với có task nhưng không có slot.

Fallback sort deadline ASC, importance DESC, stable ID; ghép slot/cap/remaining và buffer, tránh residual quá ngắn nếu khả thi. Không giảm remaining hay tạo progress. Đây là heuristic, không chứng minh tối ưu toàn cục. Facts reason lưu từ đầu cho W10, không triển khai explanation LLM.

GET /weeks/{weekStart}/plan và GET /plans/{planId}/revisions/{revisionId} theo API nguồn; owner từ auth, không body. Envelope và headers theo contract hiện hành; unknown cross-owner IDs không lộ dữ liệu. Week phạm vi current/next còn là ADR. W5 có thể dùng internal fixtures tạo draft để test pointers; endpoint generate thuộc W6.

D-09: provider phải đọc dữ liệu session thật, re-evaluate ongoing theo Clock dưới owner lock; giữ history, chặn ongoing, fingerprint có input/revision/version. Chưa có safe Apply thì giữ integrated archive unavailable; tuyệt đối không bật bằng config để né gate.
