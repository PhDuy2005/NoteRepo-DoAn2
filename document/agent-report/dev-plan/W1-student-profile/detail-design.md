# W1 — DD (Detail Design)

Các quyết định dưới đây là hợp đồng triển khai cục bộ cho W1, chốt theo rà soát Terra và điều phối viên ngày 2026-12-14. Chúng không sửa requirements đã duyệt và không tuyên bố đã giải quyết các quyết định tổng quát D-01/D-02. Các điểm về sleep policy/editability vẫn để W2 quyết định.

| ID | Chủ đề | Hợp đồng W1 | Ranh giới / hệ quả |
|---|---|---|---|
| W1-DD-01 | Owner, role, defaults | `student_profile.user_id` là PK/FK tới `app_user`; USER chỉ đọc/sửa dữ liệu mình, ADMIN không có bypass. Timezone cố định `Asia/Ho_Chi_Minh`; mặc định 60 phút/phiên, 240 phút/ngày, `ANY`. | Lựa chọn triển khai W1; không đóng D-01/D-02 toàn cục. Sleep policy/editability do W2 quyết định; không có field giờ nghỉ trong W1. |
| W1-DD-02 | Fields và JSON | Flat JSON: `fullName`, `studentCode`, `major`, `notes`, `timezone`, `targetSessionMinutes`, `maxDailyMinutes`, `preferredPeriod`; response thêm `inputVersion`, `createdAt`, `updatedAt`. `studentCode` nullable tùy chọn, không uniqueness/format; major/notes nullable. | POST fullName bắt buộc, nonblank, <=120; studentCode <=32; major <=120; notes <=1000. Omitted timezone/target/max/period dùng defaults; non-null fields được validate. PATCH omission giữ nguyên; studentCode/major/notes cho phép null để clear, field khác reject null; timezone cố định. |
| W1-DD-03 | Version PATCH | Bắt buộc `If-Match: "input-<n>"`; success trả `X-Input-Version` và body `inputVersion`. | Header thiếu: 428 `PRECONDITION_REQUIRED`; sai input/header: 400 `VALIDATION_FAILED`; version cũ: 409 `STALE_INPUT`. |
| W1-DD-04 | Idempotency POST | `Idempotency-Key` bắt buộc, tối đa 128 ký tự. Migration V3 có receipt gắn `app_user`; scope owner + operation + key. Cùng key/command phát lại snapshot response gốc. | Cùng key khác request: 409 `IDEMPOTENCY_CONFLICT`; hồ sơ đã tồn tại cho lệnh mới: 409 `PROFILE_EXISTS`; GET chưa có: 404 `PROFILE_REQUIRED`. Không mặc định hóa TTL/retention policy chung. |

## Trình tự và chi tiết thiết kế triển khai

| Endpoint | Kết quả |
|---|---|
| `GET /api/v1/profile` | 200 profile DTO; 404 `PROFILE_REQUIRED` nếu chưa có hồ sơ. |
| `POST /api/v1/profile` | 201 profile DTO; idempotency replay trả snapshot gốc; 409 `PROFILE_EXISTS` nếu request tạo mới sau khi hồ sơ đã tồn tại. |
| `PATCH /api/v1/profile` | 200 DTO với version mới; 428 `PRECONDITION_REQUIRED` nếu thiếu If-Match; 400 `VALIDATION_FAILED` nếu header/input sai; 409 `STALE_INPUT` nếu version cũ. |

1. **Chốt hợp đồng và migration.** Đối chiếu DB/API design và migration Flyway hiện hành; V3 tạo hồ sơ và receipt, có PK/FK owner và bounds cho preferences. Kiểm chứng V1/V2 → V3 với tài khoản cũ trước khi đóng migration.
2. **Backend/MySQL.** Module profile cung cấp GET/POST/PATCH `/api/v1/profile`, kế thừa JWT và error envelope. `@PreAuthorize(hasRole('USER'))` chặn ADMIN; controller truyền duy nhất `CurrentUser.id`, không nhận owner từ request. Khai báo persistence methods/queries trên repository interfaces (Spring Data derived methods/`@Query`); service chỉ điều phối nghiệp vụ/transaction qua interfaces. Không đặt SQL, JPQL, `JdbcTemplate`, `EntityManager` query trong service. POST khóa hàng owner, kiểm tra receipt rồi hồ sơ hiện hữu; insert hồ sơ và receipt chứa snapshot response trong cùng transaction. Receipt unique theo owner + operation + key. Cùng hash phát lại snapshot, khác payload là `IDEMPOTENCY_CONFLICT`; lệnh tạo mới khi hồ sơ tồn tại là `PROFILE_EXISTS`.
3. **Ownership/version và handoff.** Repository query hồ sơ theo owner với `FOR UPDATE`, service so sánh `If-Match` trước khi yêu cầu update, tăng `input_version` một lần và cập nhật cùng transaction. Thiếu If-Match trả 428 `PRECONDITION_REQUIRED`, sai header/input trả 400 `VALIDATION_FAILED`, version cũ trả 409 `STALE_INPUT`. Thời gian tạo/cập nhật ghi bằng `UTC_TIMESTAMP(6)` và serialize thành instant UTC. W2/W3 nhận handoff semantics owner-lock/version cho input của owner.
4. **Frontend — hạng mục riêng.** Thêm typed profile client dùng `apiRequest`/Bearer token và tái sử dụng route/component form. `PROFILE_REQUIRED` mở form tạo; lỗi khác hiển thị theo trạng thái. Gửi version/idempotency key theo contract; chuyển giờ sang phút nguyên, period theo enum; lỗi field hiển thị tiếng Việt. Khóa nút khi đang gửi, giữ draft khi conflict để so sánh. Reset state và bỏ response cũ sau đổi tài khoản/logout. API mode đọc/ghi backend; mock mode tiếp tục dùng store/fixture dev.
5. **Tích hợp và bàn giao.** Backend đi trước để khóa schema/API; FE làm song song sau khi contract ổn định. Chạy backend/MySQL, hai tài khoản/hai tab và reload trên browser; bàn giao semantics owner-lock/version và preferences cho W2/W3; W6 xác nhận Planning Agent nhận và sử dụng preference.

## N/A

- Xóa hồ sơ không thuộc use case create/view/update đã nêu cho W1; không thiết kế DELETE endpoint hoặc hard-delete policy trong hạng mục này.
