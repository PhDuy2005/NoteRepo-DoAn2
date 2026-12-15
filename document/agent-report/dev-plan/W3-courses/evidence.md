# W3 — Evidence

[Chỉ mục W3](../W3-courses.md) · [Thiết kế](detail-design.md)

Đối chiếu tĩnh baseline tại `261cc33` ngày 2026-12-15. Các ghi nhận dưới đây mô tả baseline trước triển khai W3. Finding archive impact bổ sung sau baseline được ghi ở [Evidence của dev-note](../../dev-note/W3-courses/evidence.md#finding-archive-impact).

| Bằng chứng | Hệ quả cho W3 |
|---|---|
| [V3](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V3__create_student_profile.sql) có command_receipt với khóa owner, operation và key. [V4](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V4__availability.sql) tham chiếu student_profile(user_id). Danh sách migration dừng ở V4. | Dùng lại receipt, dự kiến V5 cho course. Kiểm tra lại khi tích hợp. |
| [StudentProfileRepository](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/repository/StudentProfileRepository.java) có findByOwnerForUpdate. [AvailabilityService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/availability/service/AvailabilityService.java) kiểm tra phiên bản, tìm bản ghi theo owner và xử lý replay. [Controller](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/availability/controller/AvailabilityController.java) trả X-Input-Version. | Dùng quy ước W1/W2, tách operation của môn học. |
| [PageResponse](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/common/contract/PageResponse.java) có items, page, size, totalElements, totalPages. Chưa tìm thấy lớp Course trong [backend](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate). | Tạo module course và dùng kiểu phân trang hiện có. |
| [Router](../../../../FE/src/router/index.ts) đã có /courses. [CoursesView](../../../../FE/src/views/CoursesView.vue) chỉ thêm và liệt kê, gán UIT khi thiếu mã, mặc định #4765BC, thiếu giảng viên, sửa và xóa. | Nối API ngay tại màn hiện hữu, bỏ mã tự sinh. |
| [academicStore](../../../../FE/src/stores/academicStore.ts) sinh UUID tại máy và kiểm tra courseId khi thêm task. [planStore](../../../../FE/src/stores/planStore.ts) dùng cùng danh sách cho lịch mẫu. | Tránh thay danh sách mẫu bằng một trang kết quả thật khiến liên kết task bị mất. |

Xem [Test Plan](test-plan-report.md) để biết các kiểm tra dự kiến và [Test Report của dev-note](../../dev-note/W3-courses/test-plan-report.md#test-report) để xem bằng chứng thực thi.

## Finding Archive Impact — baseline và ranh giới

Finding đầu vào mô tả `SchemaCheckedCourseArchiveImpactReader` đọc `information_schema.tables`: không thấy bảng thì trả danh sách rỗng, thấy bảng liên quan thì trả 503 `ARCHIVE_IMPACT_UNAVAILABLE`. Đây là baseline trước sửa, không phải thiết kế đích; metadata không chứng minh impact thật. D-09 đã được owner phê duyệt ngày 2026-12-15 trong [quyết định chi tiết](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md); implementation evidence còn pending. Kế hoạch không suy ra chính sách ngoài decision được duyệt.
