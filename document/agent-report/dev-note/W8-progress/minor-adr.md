# W8 · Minor ADR

[Chỉ mục](../W8-progress.md) · [Quyết định của owner ngày 2026-12-23](../../dev-plan/W8-progress/minor-adr.md)

| ID | Trạng thái và phần còn lại |
|---|---|
| W8-01 | **APPROVED**. Ledger lưu `reportedRemainingMinutes` riêng khi partial. API chấp nhận bỏ trống theo hợp đồng; giao diện UC-08 yêu cầu nhập. |
| W8-02 | **APPROVED**. Credit có giới hạn, giữ đủ actual, tự hoàn tất task khi remaining về 0, replay trả ledger gốc. |
| W8-03 | **APPROVED**. Chốt theo biên tuần địa phương, lưu snapshot và ledger version. Từ chối ghi mới kể từ biên chốt. |

Hai đường hoàn tất trong [domain model](../../../approved-application-docs/system-design/02-domain-model.md) tương thích với ràng buộc V6. W4-03 giữ lệnh hoàn tất tường minh. Check-in hợp lệ trên phiên lịch sử của task đã archive áp dụng credit và giữ `archivedAt`. Cách xử lý này dựa trên điều kiện Active/bắt đầu của UC-08 và D-09 §1, các mục 2 và 4 về bảo toàn effort khi chạy lệnh archive và giữ allocation lịch sử. Check-in của task đã hoàn thành có credit 0 và giữ thời điểm hoàn tất.
