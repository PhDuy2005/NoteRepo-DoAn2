# W8 · Minor ADR

[Chỉ mục](../W8-progress.md)

Theo [decision register](../../../approved-application-docs/system-design/08-decision-register.md) và [phạm vi W5 đã duyệt](../W5-planning-foundation/minor-adr.md). Đề xuất lập ngày 2026-12-22. Ngày 2026-12-23, owner phản hồi “approved” với ba phương án W8-01, W8-02 và W8-03 trong lượt điều phối thực thi W7/W8.

## W8-01 · APPROVED · Ước lượng còn lại trong UC-08 tác động ra sao?

Thu `reportedRemainingMinutes` riêng khi partial để tham khảo. Phương án re-estimate cần lệnh và lịch sử điều chỉnh riêng. Giá trị báo cáo không ghi đè remaining của task.

## W8-02 · APPROVED · D-04 xử lý credit, task hết effort và sửa sai thế nào?

Giới hạn credit ở phần effort còn lại và giữ đủ actual. Task chuyển sang hoàn thành khi remaining về 0. Ledger ghi một lần trong MVP. Yêu cầu xác nhận hoàn tất riêng hoặc bút toán bù sẽ cần chính sách và ràng buộc dữ liệu khác.

## W8-03 · APPROVED · Khi nào chốt tuần và tổng phút gồm gì?

Chốt tại biên tuần địa phương bằng job idempotent. `ledgerVersion` tăng theo owner. Sau biên chốt, lệnh mới bị từ chối và replay thành công vẫn trả kết quả gốc. Tổng phút kế hoạch gồm lịch sử đã bắt đầu và phiên tương lai của lịch Active, actual gồm mọi báo cáo tới `asOf`. Đếm một lần theo logical ID. Phương án chỉ tính phút phiên đã kết thúc hoặc có thời gian ân hạn sẽ thay đổi số liệu và thời điểm đóng. Restatement cần duyệt riêng theo D-09.
