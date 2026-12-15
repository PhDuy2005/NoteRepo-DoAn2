# W3 — Bằng chứng triển khai

[Chỉ mục kết quả](../W3-courses.md) · [Baseline trong kế hoạch](../../dev-plan/W3-courses/evidence.md) · [Kết quả kiểm thử](test-plan-report.md#test-report)

| Nhóm file | Lý do thay đổi |
|---|---|
| [Module Java course](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course), [V5](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V5__courses.sql) | API theo owner, kiểm tra đầu vào, phân trang, khóa phiên bản, receipt, xem trước và lưu trữ. |
| [CourseInputValidatorTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/course/service/CourseInputValidatorTest.java), [CourseApiIntegrationTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/CourseApiIntegrationTest.java), [BackendIntegrationTests](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/BackendIntegrationTests.java) | Biên đầu vào, HTTP trên MySQL và rollback receipt. Thêm course vào cleanup đã có guard datasource, cập nhật kỳ vọng số migration. |
| [App.vue](../../../../FE/src/App.vue), [CoursesView](../../../../FE/src/views/CoursesView.vue), [CoursesApiView](../../../../FE/src/views/CoursesApiView.vue), [MockCoursesView](../../../../FE/src/views/MockCoursesView.vue), [CourseForm](../../../../FE/src/components/domain/CourseForm.vue), [ConfirmationDialog](../../../../FE/src/components/ui/ConfirmationDialog.vue) | Mở route trong API shell, tái sử dụng biểu mẫu, giữ danh mục mẫu và thêm xác nhận lưu trữ. |
| [coursesApi](../../../../FE/src/services/coursesApi.ts), [coursesStore](../../../../FE/src/stores/coursesStore.ts), [academicStore](../../../../FE/src/stores/academicStore.ts) | Tách state và định danh API, phục hồi lệnh mất phản hồi, giữ liên kết UUID mẫu và cho phép mã trống. |
| [apiAppShell.spec](../../../../FE/src/__tests__/apiAppShell.spec.ts), [CoursesView.spec](../../../../FE/src/views/CoursesView.spec.ts), [coursesApi.spec](../../../../FE/src/services/coursesApi.spec.ts), [coursesStore.spec](../../../../FE/src/stores/coursesStore.spec.ts), [planStore.spec](../../../../FE/src/stores/__tests__/planStore.spec.ts) | Hồi quy route, hợp đồng, lệnh mất phản hồi, đổi danh tính, thông báo và liên kết dữ liệu mẫu. |

## Finding Archive Impact

Source thay đổi hiện thấy trong working tree: xóa `SchemaCheckedCourseArchiveImpactReader.java` và `CourseArchiveImpactRepository.java`; thêm [CourseArchiveDependencyProvider](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course/service/CourseArchiveDependencyProvider.java) và [ProviderCourseArchiveImpactReader](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course/service/ProviderCourseArchiveImpactReader.java); `application.yml` khai báo `TASK`/`SESSION` là `NOT_IMPLEMENTED`. Course API integration tests đã chạy; chi tiết, command và giới hạn ở [Test Report](test-plan-report.md#báo-cáo-finding-archive-impact-11-mục).

Đọc source xác nhận contract nhận owner/course và read-only trong transaction caller; Javadoc nêu profile lock, inputVersion và active-course check cho future dependency mutation. Đây là bằng chứng source, không chứng minh provider thật, DB owner isolation, transaction participation hoặc race behavior. Business policy chuẩn nằm ở [D-09 đã duyệt](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md). W3 không khẳng định các hành vi đó đã được thực thi bởi module thật.

Luna phát triển backend và Terra phát triển frontend. QA trình duyệt và HTTP do agent độc lập thực hiện. Xem [Test Report](test-plan-report.md#test-report) để đối chiếu lệnh, kết quả và phạm vi chứng cứ.
