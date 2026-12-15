# W3 — Ghi nhận quyết định triển khai

[Chỉ mục kết quả](../W3-courses.md) · [W3-01–W3-05 đã duyệt](../../dev-plan/W3-courses/minor-adr.md)

| Mục | Lựa chọn và hệ quả | Trạng thái |
|---|---|---|
| Hợp đồng tác động | Tách danh sách task liên kết khỏi task bị ảnh hưởng để W4 hiện được cả task đã hoàn thành. | Triển khai W3 ngày 2026-12-15. |
| Finding · Lifecycle reader | Thay schema metadata check bằng provider TASK/SESSION với cấu hình `NOT_IMPLEMENTED`/`INTEGRATED`; empty chỉ sau successful read, lỗi/misconfiguration trả 503 fail-closed. | Source hiện triển khai; test owner chưa xác nhận. Xem [evidence](evidence.md#finding-archive-impact) và [Test Report](test-plan-report.md#báo-cáo-finding-archive-impact-11-mục). |
| Finding · Consistency contract | Provider nhận ownerId+courseId, read-only trong transaction caller. Mutation liên quan phải khóa StudentProfile và tăng inputVersion cùng transaction; đọc lại khi confirm. | Yêu cầu source/Javadoc; behavior concurrency/real DB **chưa VERIFIED**. Cổng W4. |
| D-09 · Phạm vi tác động | Áp dụng chính sách D-09 được duyệt ngày 2026-12-15, không tự mở rộng ngoài decision. | Policy APPROVED; W4/W5/W6/W8/W9 implementation evidence còn pending. |
| D-13 · Dữ liệu lưu trữ | Chủ dự án còn cần quyết định thời hạn giữ và xóa dữ liệu trước khi dùng công khai. | Mở theo [sổ quyết định](../../../approved-application-docs/system-design/08-decision-register.md). |
