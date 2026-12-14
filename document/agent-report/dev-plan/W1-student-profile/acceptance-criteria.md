# W1 — AC (Acceptance Criteria)

## Migration và dữ liệu cũ

- Migration chạy từ DB sạch và từ V2 có tài khoản cũ; ứng dụng khởi động qua schema validation.
- Tài khoản cũ có thể tạo hồ sơ ở lần đầu.

## Quyền sở hữu

- Thiếu/hết hạn JWT trả 401.
- Tài khoản A/B chỉ đọc và sửa hồ sơ của mình; payload chèn `userId`/`ownerId` bị từ chối.
- Role admin không có quyền vượt owner để xem/sửa hồ sơ B.
- Mọi database persistence methods/queries được khai báo trên repository interfaces (ví dụ Spring Data derived methods hoặc `@Query`); services không gọi SQL, JPQL, `JdbcTemplate`, `EntityManager` hay ORM query trực tiếp.

## Validation và lưu

- 30/120 phút và 60/720 phút được chấp nhận; 29/121, 59/721 và enum không hợp lệ bị từ chối.
- Họ tên trống/độ dài sai được kiểm tra; PATCH phân biệt bỏ qua thuộc tính với xóa giá trị tùy chọn.
- Hồ sơ được lưu bền vững và đọc đúng sau reload/đăng nhập lại.
- DTO phẳng theo field names trong DD; POST lưu optional `studentCode`, `major`, `notes` và trả chúng đúng khi đọc lại.
- Defaults và null/omission semantics của POST/PATCH đúng theo DD; timezone là `Asia/Ho_Chi_Minh` cố định trong W1.

## Đồng thời và retry

- Hai POST đồng thời tạo nhiều nhất một hồ sơ.
- Retry cùng idempotency key/command replay kết quả; cùng key nhưng payload khác bị từ chối theo hợp đồng đã chốt.
- POST thiếu hoặc key dài hơn 128 trả lỗi validation theo contract; receipt scope theo owner + operation + key và lưu snapshot response gốc.
- Hai PATCH cùng version chỉ cho một ghi thành công; đọc lại xác nhận dữ liệu/version và không có ghi một phần.

## Browser

- Tài khoản mới tạo hồ sơ, reload, sửa, logout/login lại.
- Hai tab, dữ liệu A/B khác nhau, response đến muộn sau đổi tài khoản, validation/network errors được xử lý.
- Với 409, giữ dữ liệu đang nhập để đối chiếu bản mới.

Mã lỗi/status và header phải theo [DD](detail-design.md); các AC trên là hợp đồng triển khai W1, chưa phải cập nhật yêu cầu sản phẩm đã duyệt.
