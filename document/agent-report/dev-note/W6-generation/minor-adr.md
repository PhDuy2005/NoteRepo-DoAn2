# Minor ADR

## W6.4

W6.4 owner decisions W6.4-02, W6.4-03 and W6.4-04 remain OPEN in the [approved decision record](../../dev-plan/W6.4-multi-agent/minor-adr.md). Verified implementation outcomes are in the [W6.4 test report](test-plan-report.md#w64); no proposal here resolves those decisions.

## W6.3

Quyết định owner áp dụng theo [W6.3-01–06](../../dev-plan/W6.3-single-agent/minor-adr.md), phê duyệt ngày 2026-12-21.

| ID, trạng thái | Câu hỏi / lựa chọn | Hệ quả và nguồn |
|---|---|---|
| W6.3-I01 · Đã chọn khi triển khai | Chu kỳ ngắn nào coi là có khả năng lặp? Phát hiện `AAA`, `ABAB` không tiến triển theo đề xuất W6.3-05, thay vì đợi hết bước. | `SingleAgentLoop` chuẩn hóa dấu hiệu cục bộ, bỏ call ID và candidate ID phát sinh; ghi `POSSIBLE_LOOP`. Hai ngưỡng 3/2 nằm trong agentPolicy. Đây là lựa chọn chi tiết triển khai theo plan, ngày 2026-12-21. |
| W6.3-I02 · Đã chọn khi triển khai | Future hoàn tất muộn sau submit hợp lệ xử lý ra sao? | Context lưu đúng kết quả đã submit dưới khóa đồng bộ trước cutoff. Worker dùng kết quả đó và vẫn giữ execution deadline cùng kiểm tra live/CAS. Test clock kiểm chứng trước/vào cutoff, xem report. |
| W6.3-I03 · Đã chọn khi sửa T9 | Dùng server endpoint mới để tìm run đang chạy hay lưu ID đã biết ở tab Planner? | Dùng `sessionStorage` sau receipt hợp lệ, với scope phiên/tài khoản/tuần và GET/SSE hiện có. Giữ tách phiên và tránh thay đổi protocol. Phạm vi phục hồi bắt đầu sau receipt. [Test Report](test-plan-report.md#w63). |
| W6.3-06 · OPEN cho W6.4 | Tổng lượt model/delegation cho multi-agent thực tế chưa chốt. | Budget Planner hỗ trợ hạn mức tham số mô phỏng; giữ trần hai nhánh đồng thời và ngân sách repair chung. Dừng ở phạm vi W6.3. |
| W6.3-VER-01 · PENDING phần thiếu | Năng lực tool calling thật đã được chứng minh cho từng provider/model chưa? | Chỉ ghi PASS từng phép thử có bằng chứng thật; model giả dùng cho kiểm chứng adapter và workflow. Phần còn thiếu giữ chờ theo AC09, Gate B v2 ở W6.5. [Report](test-plan-report.md#w63). |

## W6.2

Các quyết định sản phẩm áp dụng theo [W6.2-D01–D06](../../dev-plan/W6.2-shared-harness/minor-adr.md).

- Hai deadline cố định 55 và 60 giây tính từ accept. Biến `PLANNING_COMPUTE_BUDGET` từ runtime W6 v1 hết hiệu lực. `PLANNING_STRATEGY` mặc định `WORKFLOW`.
- Base URL của provider phải là HTTP(S) và có host. URL chứa user-info, query hoặc fragment làm cấu hình provider không khả dụng cho WORKFLOW. API key truyền qua cấu hình riêng.
- `usageAvailable` cho biết số liệu usage đã thu đủ ở phạm vi run. Các trường token thiếu để trống, còn bộ đếm model call và repair đã quan sát được vẫn lưu. Khi worker dừng giữa lúc tính toán, expiry lưu phần thông tin đã biết từ bản ghi.

### W6.2-P2-01 — Ngưỡng W5 fallback

- **Câu hỏi.** Dùng W5 fallback làm ngưỡng loại lịch hay làm mốc tham chiếu khi xếp hạng các lịch đã qua verifier?
- **Quyết định.** Owner đã chốt giữ ngưỡng loại hiện hành vì quy tắc đã được triển khai. Nguồn là phản hồi ngày 2026-12-21 trong trao đổi về P2 của PR #8, “giữ như hiện tại, vì đã implement rồi”.
- **Hệ quả.** Ở task đầu tiên có số phút chênh lệch theo thứ tự ưu tiên BR-PLAN-006, verifier tiếp tục trả `PRIORITY_BELOW_FALLBACK` nếu lịch đề xuất cấp ít phút hơn W5 fallback. [PlanningEngine](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningEngine.java#L214-L227)
- **Đồng bộ tài liệu.** Cách diễn đạt về ngưỡng trong [Architecture Document §4–5](../../../approved-application-docs/system-design/05-agent-architecture.md#4-deterministic-constraint-validator) còn chờ cập nhật theo quyết định này.

## W6 v1 — Quyết định lịch sử

[Index](../W6-generation.md). Owner decisions and sources are in the [plan ADR](../../dev-plan/W6-generation/minor-adr.md) and [contract](../../dev-plan/W6-generation/implementation-contract.md). A bounded executor was added to avoid a provider blocking the scheduler indefinitely; verification is complete for the supported transport. Interrupt alone is not treated as proof of resource release; the final suite also checks a real stalled HTTP connection.

## W6-F decision reconciliation — 2026-12-17

- **Owner-decided, not open:** configurable OpenAI models `cx/gpt-6-luna` and `cx/gpt-6.2-sol`, Ollama `qwen3:4b-instruct`, and the ordinary-empty-Apply block with the explicitly confirmed archive exception. Source: direct owner replies in this W6 thread; plan ADR W6-02/W6-06 records the scope. Do not ask for these again.
- **Implementation choice, verified:** one initial candidate plus at most three repair iterations, under the absolute compute budget. [FR-PLAN-003](../../../approved-application-docs/functional-requirement/planning-generation.md#fr-plan-003) describes at most three adjustment loops after a generated plan violates validation; the chosen implementation follows that reading. This records the implemented interpretation, not a newly approved product amendment or achieved latency target. The plan's original D-08 uncertainty remains visible for review rather than being converted into owner approval.
- **Implementation choices, not new product policy:** dedicated fingerprint-bound archive preparation/final command, durable DB queue and receipts, quoted input-version preconditions and explicit draft/active review. The implementation contract defines these for the authorized work. These choices passed technical gates and coordinator UX review; they do not amend approved product requirements.
- **Still unresolved outside a local runtime claim:** D-13 public deployment/privacy retention and provider deletion policy. Local tests do not establish public readiness or silently choose retention.


## Final verification decisions

W6-01/03/04/05 implementation choices are selected under the authorized implementation scope and verified in the final report; historical plan proposals are not relabeled as new owner product approvals. W6-02/06 retain the direct owner decisions above. D-13 public deployment/retention remains outside local W6 completion.

Fault coverage uses meaningful transaction boundaries: failures before/after task mutation and after receipt persistence/flush assert rollback of every affected course/task/revision/version/receipt, including both weeks and history/pins. Pure managed-entity mutations share that transaction; late persistence failure checks their full rollback rather than adding production-only test hooks after each assignment. Forced edit-first and archive-first DB lock waits complete the concurrency checks. This is a test-strategy adjustment, not a relaxation of atomicity or stale protection.

## Remediation decision - 2026-12-17

Decision: reuse the domain `supersede` transition for both a replaced DRAFT and a replaced ACTIVE revision. Explicit discard remains DRAFT to DISCARDED. Rationale: both are historical replacements under the approved lifecycle, while preserving separate explicit user intent. Illegal transitions remain rejected. This is an implementation choice, not an amendment to approved requirements.
