# W8 · Minor ADR

[Chỉ mục](../W8-progress.md)

Theo [decision register](../../../approved-application-docs/system-design/08-decision-register.md) và [phạm vi W5 đã duyệt](../W5-planning-foundation/minor-adr.md). Các đề xuất dưới đây lập ngày 2026-12-22. Khi chốt ghi nguồn và ngày quyết định.

## W8-01 · OPEN · Ước lượng còn lại trong UC-08 tác động ra sao?

Đề xuất thu reportedRemainingMinutes riêng khi partial, chỉ để tham khảo. Dùng làm re-estimate cần lệnh và lịch sử điều chỉnh riêng. Bỏ trường sẽ thiếu luồng UC-08.

## W8-02 · OPEN · D-04 xử lý credit, task hết effort và sửa sai thế nào?

Đề xuất cap credit, giữ actual, đánh dấu hoàn thành khi về 0, không sửa ledger trong MVP. Phương án yêu cầu xác nhận hoàn thành riêng hoặc ghi bút toán bù cần quy tắc cho task đã đóng/archive và phiên tương lai còn dư. Chốt trước khi viết domain method.

## W8-03 · OPEN · Khi nào chốt tuần và tổng phút gồm gì?

Đề xuất chốt tại biên tuần địa phương bằng job idempotent, ledgerVersion tăng theo owner, không nhận ghi trễ sau chốt. Tổng phút kế hoạch gồm lịch sử đã bắt đầu và phần active tương lai, actual gồm mọi báo cáo tới asOf. Phương án chỉ tính phút phiên đã kết thúc hoặc cho thời gian ân hạn làm thay đổi số liệu hiển thị và thời điểm đóng. Restatement cần duyệt riêng theo D-09.
