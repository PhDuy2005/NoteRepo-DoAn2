# Detail Design

[Index](../W4-tasks.md) · [Thiết kế được duyệt](../../dev-plan/W4-tasks/detail-design.md)

Implementation và local verification hoàn tất, T07 bổ sung tạm hoãn theo owner. Final gate và final JAR browser PASS; source đã đóng băng, chưa commit.

## Thay đổi đã đối chiếu từ source

- [TaskService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/task/service/TaskService.java), entity, repository, validator và controller; migration V6. Controller yêu cầu USER; service dùng owner/profile lock, input version, idempotency receipt và Clock. Queries ở repository interfaces, service không truy vấn ORM/SQL trực tiếp.
- [CourseService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course/service/CourseService.java) gọi Task command port riêng trong cùng transaction. Reader lấy linked/affected IDs thật; chỉ unfinished cascade, giữ effort/history và completed. Snapshot receipt giữ impact trước cascade. TASK INTEGRATED; SESSION NOT_IMPLEMENTED. Cascade dùng injected Clock.
- FE tách mock/API view, thêm [TaskForm](../../../../FE/src/components/domain/TaskForm.vue), Task API/store và [TasksApiView](../../../../FE/src/views/TasksApiView.vue). Shell mở /tasks trong API mode, không fallback dữ liệu giả. Store reset theo account generation, giữ uncertain command và stale draft. Course preview liệt kê tên/tác động, version-check đủ các trang và fail closed khi snapshot thiếu.
- Baseline fixtures thêm cleanup Task trước Course/User dưới guard datasource; Course failure injection chuyển sang command port; provider giả chuyển SESSION để không trùng Task thật. .gitignore thêm alternate build output; local credentials vẫn ignored.

## Kiểm chứng và giới hạn

[Test Report](test-plan-report.md) ghi full backend gate, FE183 tests và final live browser3 scenarios trên đúng JAR SHA. Astra ở Phase C chỉ điều phối/review; Terra thực thi. Không có production module Session/check-in/revision/summary; gate tương lai không bị đóng bởi W4. CI/MySQL8.4 chưa chạy; EXPLAIN có filesort, không có performance SLA claim.
