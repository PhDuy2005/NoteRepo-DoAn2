# W3 — Thiết kế đã triển khai

[Chỉ mục kết quả](../W3-courses.md) · [Thiết kế kế hoạch](../../dev-plan/W3-courses/detail-design.md)

- PATCH phân biệt trường vắng mặt và null. Hash lệnh dùng đầu vào chuẩn hóa và thứ tự trường ổn định. Lệnh ghi kiểm tra quyền với tài nguyên trước khi replay. [Module backend](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course)
- V5 tạo FK vào `student_profile(user_id)`, unique `(owner_id,id)` và index `(owner_id,archived_at,name,id)`. [Migration V5](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V5__courses.sql)
- Preview phân biệt `linkedTaskIds`, `affectedTaskIds` và `affectedSessionIds`. Fingerprint ràng buộc owner, môn, phiên bản, ba danh sách ID đã sắp và trạng thái chặn. [CourseService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course/service/CourseService.java)
- `CoursesView` chọn view theo chế độ chạy. View API dùng store riêng và giữ nguyên lệnh khi cần thử lại. View mô phỏng dùng UUID và danh sách mẫu hiện hữu. [CoursesView](../../../../FE/src/views/CoursesView.vue)

## Bàn giao W4

Dùng `(owner_id,course_id)` của task tham chiếu `course(owner_id,id)`. Kiểm tra môn còn hoạt động dưới khóa hồ sơ trước khi gán. Thay reader W3 trong cùng đợt đưa bảng task vào. Reader W3 trả danh sách rỗng khi metadata xác nhận chưa có các bảng liên kết và chặn khi phát hiện schema mà chưa có luồng tính tác động.

### Thiết kế finding Archive Impact đã có trong source

Source hiện khai báo `CourseArchiveDependencyProvider` cho `TASK`/`SESSION`, chữ ký `read(ownerId, courseId)` trả `Dependencies`, và `ProviderCourseArchiveImpactReader` tổng hợp provider theo cấu hình. `application.yml` hiện đặt cả hai module `NOT_IMPLEMENTED`. Lifecycle source: trạng thái này cùng provider vắng mặt biểu thị module chưa phát hành; `INTEGRATED` đòi đúng một provider; empty list chỉ hợp lệ sau successful read; lỗi, null/ID không hợp lệ, provider thiếu/trùng/thừa hoặc trạng thái sai trả 503 `ARCHIVE_IMPACT_UNAVAILABLE`. Đây là mô tả source, chưa phải kết luận test PASS. Xem [evidence](evidence.md#finding-archive-impact).

Provider là read-only, nhận owner và course, chạy trong transaction caller; không tự áp dụng cascade hoặc thay đổi Task/Session. Javadoc contract yêu cầu mutation dependency dùng cùng profile lock, tăng `inputVersion` trong transaction, xác minh course active+cùng owner khi assignment, và đọc lại impact lúc confirm. Chưa có bằng chứng test/runtime để xác nhận transaction/concurrency behavior.

### Cổng tích hợp W4 và phase tiếp theo

- Tích hợp provider thật cho từng module khi sẵn sàng và cấu hình `INTEGRATED`; không thêm bảng placeholder.
- Kiểm owner isolation, truy vấn repository theo `(ownerId, courseId)`, transaction thật cùng archive, shared lock/version cho mọi mutation liên quan.
- Xác minh với linked entities thật: course rỗng vẫn archive; course có dependency trả impact đúng; lỗi rollback course/version/receipt; confirmation stale bị chặn khi dependency mutation cạnh tranh.
- Chỉ bật provider integrated sau khi module thực thi và kiểm chứng workflow archive theo chính sách owner đã chốt; provider read-only chỉ cung cấp impact và blocked signal.
- Kiểm assignment vào archived course, lịch sử, session đang diễn ra/tương lai/chưa check-in/check-in, draft theo quyết định D-09.
- Chỉ hoàn thành AC09/T08 khi tất cả domain modules liên quan và owner decisions cần thiết có mặt. Test doubles không chứng minh tích hợp thật.

D-09 đã được owner phê duyệt ngày 2026-12-15; xem [quyết định chi tiết](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md). Policy approval không chứng minh implementation. Không có W4 plan hiện hữu nên các milestone trên là gate tại W3 handoff, không tạo plan placeholder.
