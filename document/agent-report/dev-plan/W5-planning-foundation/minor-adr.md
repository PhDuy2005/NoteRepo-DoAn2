# Minor ADR

[Chỉ mục](../W5-planning-foundation.md). Các mục OPEN ngày 2026-12-16 là đề xuất của agent, chưa có owner decision. Nguồn: [D-04–07](../../../approved-application-docs/system-design/08-decision-register.md). Khi chốt ghi nguồn lời duyệt và ngày, không tự sửa trạng thái approved docs.

| ID / status | Câu hỏi | Options / khuyến nghị | Hệ quả |
|---|---|---|---|
| W5-01 APPROVED 2026-12-16 | Protected/pin và xung đột mới? | Khuyến nghị copy exact past/ongoing/check-in và future pin; invalid future pin chặn đề xuất; alternative cho AI dịch pin cần đổi BR | Chốt validator/provenance; manual rights W7 vẫn mở |
| W5-02 APPROVED 2026-12-16 | Cross-week demand/versioning? | Khuyến nghị current/next week, reserve outstanding future allocations mọi active week khác, immutable snapshots; alternative không reservation có nguy cơ overcommit | Apply cần kiểm live reservations; check-in W8 phải invalidate phù hợp |
| W5-03 APPROVED 2026-12-16 | Ưu tiên khi khan hiếm? | Deadline ASC/importance DESC/ID, so allocation vector với fallback; alternative solver tối ưu tốn công | Chỉ bảo đảm không tệ hơn heuristic, không global optimum |
| W5-04 APPROVED 2026-12-16 | Deadline/min/break/residual? | End≤deadline, half-open, 30–180, break15, residual<30 warning theo proposal; alternative strict-before cần boundary khác | Freeze table từng BR, kế thừa W1/W2 actual profile contract thay vì reset defaults |
| W5-05 APPROVED 2026-12-16 | Ranh giới còn lại của D-04? | Schedule không credit; giữ W4 scoped estimate/completion policy; correction/re-estimate W8 chưa chốt | Không tự coi D-04 approved toàn bộ; schema/ports không tạo actual giả |

D-09 đã APPROVED 2026-12-15 theo [detail](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md), không hỏi lại policy archive. Cơ chế tích hợp Apply xem W6-03. Không có skill mới được tạo; N/A vì chưa ghi nhận thao tác triển khai lặp lại.
