# W1 — Root Requirements

Đây là phạm vi yêu cầu nguồn cho kế hoạch triển khai, không phải bản sửa yêu cầu ứng dụng. Liên kết trỏ tới nguồn được duyệt.

| Nguồn được duyệt | Phần liên quan W1 | Diễn giải phạm vi triển khai |
|---|---|---|
| [UC-01 — Manage Student Profile](../../../approved-application-docs/use-case/use-cases.md#uc-01-manage-student-profile) | Tạo, xem, cập nhật hồ sơ và thông báo kết quả lưu; UC nhắc MSSV tùy chọn. | Hỗ trợ tạo, xem và cập nhật hồ sơ theo owner đã xác thực, bao gồm MSSV tùy chọn được lưu và hiển thị. Không thêm thao tác xóa hồ sơ vào phạm vi UC-01/W1. |
| [FR-PROFILE-001](../../../approved-application-docs/functional-requirement/profile-preferences.md#fr-profile-001) | Họ tên, chuyên ngành, ghi chú cá nhân; dữ liệu bền vững và hiển thị khi quay lại. | Lưu và đọc hồ sơ từ MySQL; cho phép cập nhật. |
| [FR-PROFILE-002](../../../approved-application-docs/functional-requirement/profile-preferences.md#fr-profile-002) | Thời lượng phiên mong muốn 30–120 phút; học tối đa 1–12 giờ/ngày; khung giờ sáng/chiều/tối; tham số được truyền làm ràng buộc cho Planning Agent. | W1 lưu/cung cấp sở thích; việc Planning Agent nhận và sử dụng chúng được kiểm chứng ở W6. |
| [Implementation roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) | W1: V3 StudentProfile, owner guard/inputVersion, profile create/read/update/preferences validation, profile screen; kiểm thử quyền, bounds, uniqueness và stale update. | Availability thuộc W2, courses thuộc W3, planner thuộc W6. |

## Biên giá trị

FR-PROFILE-002 đặt giới hạn chính thức 30–120 phút/phiên và 60–720 phút/ngày. Ví dụ 15 phút và 16 giờ trong FR là dữ liệu bị chặn, không phải biên hợp lệ. Giới hạn cứng phiên 30–180 phút thuộc validator lập lịch và không thay thế giới hạn sở thích hồ sơ.
