# W3 — Thiết kế đã triển khai

[Chỉ mục kết quả](../W3-courses.md) · [Thiết kế kế hoạch](../../dev-plan/W3-courses/detail-design.md)

- PATCH phân biệt trường vắng mặt và null. Hash lệnh dùng đầu vào chuẩn hóa và thứ tự trường ổn định. Lệnh ghi kiểm tra quyền với tài nguyên trước khi replay. [Module backend](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course)
- V5 tạo FK vào `student_profile(user_id)`, unique `(owner_id,id)` và index `(owner_id,archived_at,name,id)`. [Migration V5](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V5__courses.sql)
- Preview phân biệt `linkedTaskIds`, `affectedTaskIds` và `affectedSessionIds`. Fingerprint ràng buộc owner, môn, phiên bản, ba danh sách ID đã sắp và trạng thái chặn. [CourseService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course/service/CourseService.java)
- `CoursesView` chọn view theo chế độ chạy. View API dùng store riêng và giữ nguyên lệnh khi cần thử lại. View mô phỏng dùng UUID và danh sách mẫu hiện hữu. [CoursesView](../../../../FE/src/views/CoursesView.vue)

## Bàn giao W4

Dùng `(owner_id,course_id)` của task tham chiếu `course(owner_id,id)`. Kiểm tra môn còn hoạt động dưới khóa hồ sơ trước khi gán. Thay reader W3 trong cùng đợt đưa bảng task vào. Reader W3 trả danh sách rỗng khi metadata xác nhận chưa có các bảng liên kết và chặn khi phát hiện schema mà chưa có luồng tính tác động.

W4 cần đưa cả task hoàn thành vào danh sách liên kết, bảo toàn lịch sử và kiểm tra lại tập chịu tác động dưới khóa. Các mốc lịch xử lý phiên đang diễn ra, phiên tương lai chưa check-in và bản nháp theo [W3-01 và D-09](../../dev-plan/W3-courses/minor-adr.md).
