# W1 — Minor ADR

Các ADR dưới đây ghi nhận lựa chọn tiện ích trong kế hoạch. Chúng không thay đổi yêu cầu đã duyệt và vẫn phụ thuộc quyết định hợp đồng trong [DD](detail-design.md).

## ADR-W1-01 — Dùng hồ sơ theo owner hiện tại

- **Trạng thái:** Đã chọn cho W1, 2026-12-14; không phải D-01/D-02 được duyệt toàn cục.
- **Bối cảnh:** Mỗi người dùng có tối đa một hồ sơ; danh tính có sẵn trong JWT/current user.
- **Lựa chọn:** `student_profile.user_id` làm PK/FK và mọi query ràng buộc theo `CurrentUser.id`; USER chỉ own data, ADMIN không bypass.
- **Lý do:** Ràng buộc uniqueness ở DB và tránh tin owner do client gửi.
- **Hệ quả/đối chiếu:** Test admin không vượt owner. W2 quyết định sleep policy/editability; W1 không lưu field nghỉ.

## ADR-W1-02 — Giữ nguyên nội dung form khi conflict

- **Trạng thái:** Được triển khai trong UI W1.
- **Bối cảnh:** PATCH dùng version; người dùng có thể sửa cùng lúc ở tab khác.
- **Lựa chọn:** Khi nhận stale/profile-exists conflict, tải bản mới và giữ draft hiện tại để người dùng so sánh/xác nhận.
- **Lý do:** Không âm thầm mất thay đổi người dùng.
- **Hệ quả/đối chiếu:** `If-Match: "input-<n>"`; missing 428, malformed 400 `VALIDATION_FAILED`, stale 409 `STALE_INPUT`; response có body version và `X-Input-Version`.

## ADR-W1-03 — Idempotency receipt trong V3

- **Trạng thái:** Đã chọn cho W1, 2026-12-14.
- **Lựa chọn:** Receipt gắn `app_user`, scope owner + operation + key, lưu snapshot response gốc để retry POST trả kết quả gốc.
- **Lý do:** Lệnh tạo có thể được gửi lại sau khi client mất response; retry không được tạo hồ sơ thứ hai hoặc trả response khác.
- **Hệ quả:** Cùng key với request khác là `IDEMPOTENCY_CONFLICT`; không áp dụng một TTL/retention policy chung khi chưa có quyết định riêng.

## ADR-W1-04 — Handoff kiểm chứng theo lớp

- **Trạng thái:** Đề xuất quy trình.
- **Lựa chọn dự kiến:** Báo cáo riêng migration/backend, frontend, API và browser thật; mỗi ca PASS/FAIL/NOT RUN.
- **Lý do:** Build/test lớp đơn lẻ không chứng minh luồng toàn ứng dụng.
- **Hệ quả:** Cần ghi command, commit, CI/artifact và giữ nguyên giới hạn kiểm chứng.

## ADR-W1-05 — Database access qua repository interfaces

- **Trạng thái:** Quy tắc kiến trúc bắt buộc theo hướng dẫn user ngày 2026-12-14.
- **Lựa chọn:** Khai báo persistence methods/queries trên repository interfaces; services chỉ phối hợp business/transaction qua interfaces.
- **Lý do:** Giữ boundary kiến trúc dự án và tránh nhúng SQL trực tiếp vào service.
- **Hệ quả:** Nếu service gọi SQL, JPQL, `JdbcTemplate`, `EntityManager` hay ORM query trực tiếp, ghi finding và chưa chấp nhận W1.
