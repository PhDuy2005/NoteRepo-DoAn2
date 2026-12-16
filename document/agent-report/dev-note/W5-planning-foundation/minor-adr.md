# Minor ADR

[Chỉ mục](../W5-planning-foundation.md) · [Owner decisions W5-01–05](../../dev-plan/W5-planning-foundation/minor-adr.md).

| ID / status | Câu hỏi | Quyết định triển khai / lý do | Hệ quả |
|---|---|---|---|
| W5-I01 VERIFIED 2026-12-16 | Làm sao đọc session thật trước atomic Apply? | READ_ONLY provider đăng ký runtime; ongoing/future allocation chặn archive; capability từ chối INTEGRATED. | Giữ no-session archive, không bỏ sót session thật, không coi W6 đã hoàn thành. |
| W5-I02 VERIFIED 2026-12-16 | Lịch sử còn hợp lệ khi profile/task đổi? | Copy exact protected lịch sử; future pin vẫn cần kiểm quy tắc hiện hành. Ongoing chưa check-in giữ reservation. | Không sửa quá khứ, không overcommit demand; ledger/check-in thật cần W8. |
| W5-I03 VERIFIED SOURCE | Build nào có thẩm quyền? | `build.gradle.kts` và backend CI hiện hành dùng Gradle. | Thay lệnh Maven dự kiến cũ; không đổi build system. |

Các mục trên là lựa chọn implementation trong yêu cầu đã duyệt, không sửa approved documents. Chưa tạo skill mới; N/A vì chưa cần thêm quy trình tái sử dụng ngoài skills hiện có.
