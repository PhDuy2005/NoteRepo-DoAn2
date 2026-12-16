# Evidence baseline

[Chỉ mục](../W5-planning-foundation.md). Khảo sát tĩnh ngày 2026-12-16 tại `31223e5`; không chạy application tests.

Đây là baseline trước triển khai. [Evidence thực thi](../../dev-note/W5-planning-foundation/evidence.md) và [Test Report](../../dev-note/W5-planning-foundation/test-plan-report.md) là nơi ghi thay đổi và kết quả mới.

| Bằng chứng hiện hành | Ý nghĩa / giới hạn |
|---|---|
| [V6 academic tasks](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V6__academic_tasks.sql) và V1–V5 cùng thư mục | Inventory chỉ tới V6; chưa có migration plan/revision/session/run. V7 chỉ là số dự kiến. |
| [CourseArchiveDependencyProvider](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course/service/CourseArchiveDependencyProvider.java) | TASK/SESSION extension và contract owner lock/inputVersion có sẵn; không chứng minh SESSION workflow đã chạy. |
| [ProviderCourseArchiveImpactReader](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/course/service/ProviderCourseArchiveImpactReader.java) | Fail-closed khi config/provider không khớp; không bật INTEGRATED trước nghiệm thu. |
| [StudentProfileRepository](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/repository/StudentProfileRepository.java) | Tái sử dụng owner lock, không tạo lock riêng khiến mutation chạy đua. |
| [PlannerView](../../../../FE/src/views/PlannerView.vue) | generateSampleDraft/applyDraftProposal đang là flow mẫu; không phải backend Generate/Apply thật. |
| [FE package](../../../../FE/package.json) | Vue/Pinia/Vitest, type-check và build có scripts; không suy ra đã PASS. |
| [W4 note](../../dev-note/W4-tasks.md) và [W4 ADR](../W4-tasks/minor-adr.md) | Đọc actual results ở note; T07 được owner tạm hoãn không phải PASS hoặc miễn gate W5/W6. |
| [Envelope plan](../api-response-envelope.md) và [approved API](../../../approved-application-docs/system-design/04-api-contract.md) | Contract mới đã được cho phép; implementation acceptance cần đọc note tương ứng, không dùng D-10 direct DTO cũ. |

Điều tra dùng 3 agent Terra/Luna (không vượt cap 4), sau đó 1 6.3-Astra vẽ wireframe. Không đo DB, latency/provider hay kiểm chứng runtime. Không có dev-note W5/W6 ở giai đoạn lập plan.
