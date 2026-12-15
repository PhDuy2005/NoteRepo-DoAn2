# W3 — Đối chiếu yêu cầu

[Chỉ mục kết quả](../W3-courses.md) · [Yêu cầu gốc và mức thẩm quyền](../../dev-plan/W3-courses/requirements.md)

| Nguồn | Phần đã triển khai |
|---|---|
| R1–R3 · FR-TASK-001, UC-03, UN-11 | Danh mục đang học theo chủ sở hữu, tên, mã và giảng viên tùy chọn, màu mặc định `#4765BC`, sửa và lưu trữ sau xác nhận. Giao diện hiển thị giá trị màu cạnh tên môn. |
| R4 · Kiến trúc và W3-03 | API lấy owner từ phiên đăng nhập. Các lệnh ghi dùng receipt và chung khóa, phiên bản đầu vào với W1/W2. |
| R5 · Roadmap W3/W4 | V5 tạo bảng `course` và khóa ghép cho W4. Provider source hiện có contract cho impact nhưng Task/Session chưa tích hợp thật. Xem [handoff W4](detail-design.md#cổng-tích-hợp-w4-và-phase-tiếp-theo). |

Finding archive impact không amend product requirements. D-09 đã được owner phê duyệt ngày 2026-12-15; implementation còn theo các milestone trong [quyết định chi tiết](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md). Xem [Minor ADR](minor-adr.md) để phân biệt approval và acceptance.
