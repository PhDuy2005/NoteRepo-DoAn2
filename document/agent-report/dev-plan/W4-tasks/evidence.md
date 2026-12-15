# Evidence — baseline khảo sát

[Evidence triển khai hiện hành](../../dev-note/W4-tasks/evidence.md) · [Actual Test Report](../../dev-note/W4-tasks/test-plan-report.md).

[Chỉ mục](../W4-tasks.md)

Các ghi nhận dưới đây là **static source inspection 2026-12-15**, không phải runtime PASS. Baseline `main@9aa6800`; `git status --short` không có thay đổi trước khi tạo plan.

| Bằng chứng | Quan sát và hệ quả |
|---|---|
| [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) | W4 phụ thuộc W3, có Tasks/status/archive; không bao gồm plan persistence/check-in. |
| [CourseService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course/service/CourseService.java) | Có lock/version/receipt/impact/fingerprint, archive hiện sửa Course; cần bổ sung cascade command Task thật. |
| [Provider contract](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course/service/CourseArchiveDependencyProvider.java) và [reader](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course/service/ProviderCourseArchiveImpactReader.java) | Provider read-only không thực hiện archive; integrated read không đủ chứng minh D-09. |
| [V5](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V5__courses.sql) | Course schema đã có owner/course composite reference; W4 cần migration kế tiếp, không sửa migration cũ. |
| [TasksView](../../../../FE/src/views/TasksView.vue), [academicStore](../../../../FE/src/stores/academicStore.ts) | Task screen hiện lấy planStore; addTask local bị giới hạn mock mode. Chưa coi màn hình hiện hữu là API integration. |
| [Course API view](../../../../FE/src/views/CoursesApiView.vue), [store](../../../../FE/src/stores/coursesStore.ts) | Tiền lệ tách API/mock, xử lý stale và retry để W4 tái sử dụng pattern. |
| [W3 report](../../dev-note/W3-courses/test-plan-report.md) và [handoff](../../dev-note/W3-courses/detail-design.md) | Báo cáo lịch sử có gate Task/Session thực chưa hoàn tất. Không dùng các PASS W3 làm kết quả kiểm thử W4. |
| [FE scripts](../../../../FE/package.json) | Có type-check, Vitest, build; lên kế hoạch chạy với worker cap phù hợp Windows. |
| [App shell](../../../../FE/src/App.vue), [router](../../../../FE/src/router/index.ts), [UI components](../../../../FE/src/components/ui), [focus helper](../../../../FE/src/composables/useDialogFocus.ts) | Astra rà source: `/tasks` có route nhưng shell API chưa mở; badge lấy mock. Có component và focus pattern để tái dùng. |

Lệnh khảo sát: `git status --short`, `git branch --show-current`, `git rev-parse --short HEAD`; `rg --files` và `rg -n` trên approved docs/FE/BE; đọc file nguồn bằng `Get-Content -Encoding utf8`. Không chạy application, migration hay test suite. Chưa có implementation outcomes nên không tạo dev-note W4 hoặc link note chưa tồn tại.
