# EduMate — System Design v0.1

**Trạng thái:** PROPOSED — bản thiết kế hoàn chỉnh để review, chưa được phê duyệt.  
**Baseline:** [NoteRepo-DoAn2 @ e8aaea7](https://github.com/PhDuy2005/NoteRepo-DoAn2/tree/e8aaea780d756e2cd46721249620010870383158), `main`.  
**Phạm vi:** MVP UC-01–UC-10; một sinh viên quản lý lịch học cá nhân; Java 21/Spring Boot 4/Gradle, Vue/TypeScript, MySQL, Spring AI và OpenAI via an OpenAI-compatible endpoint and Ollama.

## 1. Đọc theo thứ tự

| File | Vai trò |
|---|---|
| [01-system-architecture.md](01-system-architecture.md) | Context, module boundary, dependency, transaction, frontend/deploy |
| [02-domain-model.md](02-domain-model.md) | Aggregate, entity/value object, vòng đời, invariants, domain events |
| [03-database-design.md](03-database-design.md) | ERD vật lý, schema, FK ownership, indexes, migration, locks |
| [04-api-contract.md](04-api-contract.md) | REST, request/response, errors, concurrency, idempotency |
| [05-agent-architecture.md](05-agent-architecture.md) | Multi-agent, structured output, validator, fallback, privacy |
| [06-implementation-roadmap.md](06-implementation-roadmap.md) | Dependency graph, work packages, acceptance gates |
| [07-evaluation-strategy.md](07-evaluation-strategy.md) | Test, eval, business-rule traceability, performance |
| [08-decision-register.md](08-decision-register.md) | Decisions, contradictions, owner approval, source links |

## 2. Nguyên tắc không được phá vỡ

- Tái sử dụng backend đã có: `user`, `security`, `common`, MySQL/Flyway, PMD, Checkstyle, JaCoCo; không rewrite authentication. Sửa rủi ro integration test trước khi mở rộng schema.
- Modular monolith; mọi dữ liệu học tập thuộc một user, kiểm tra ownership ở service/repository, không chỉ RBAC.
- `WeeklyStudyPlan` là container theo tuần, `PlanRevision` là snapshot lịch; proposal không thay thế lịch đang dùng trước khi người dùng Apply. `StudySession` là định danh logic; `PlanSession` là allocation trong revision; check-in gắn định danh session và allocation đã thực thi.
- Lịch là dữ liệu đề xuất; tiến độ là dữ liệu thực tế. Sinh, ghim, dời, xóa lịch không tự làm giảm remaining effort.
- AI chỉ tạo đề xuất. Deterministic Validator + explicit Apply là cổng duy nhất để AI thay đổi lịch chính thức. Không cho AI ghi DB trực tiếp.
- Tuân thủ BR-PLAN-001–008, BR-USER-001–005, BR-PROGRESS-001–004. Không dùng trọng số môn học. Pin là MUST. Không bắt buộc tích hợp Portal UIT hoặc Google Calendar.

## 3. Cách đặt vào repository

Đề xuất đặt toàn bộ thư mục tại `document/draft-docs/system-design/`; giữ nguyên các approved requirements. Sau khi owner duyệt từng quyết định và thiết kế, mới hợp nhất phần đã duyệt theo workflow của repo. Không tự sửa requirements để khớp thiết kế.

## 4. Agent handoff

Đọc file 08 trước khi bắt đầu phần phụ thuộc quyết định chưa được duyệt. Nếu owner chấp thuận toàn bộ baseline đề xuất, triển khai theo file 06; mỗi PR phải ghi UC/FR/BR, migration, API contract, negative tests, kết quả `./gradlew clean check bootJar` và eval tương ứng. Không coi bản này là source code chạy được. Các ví dụ API và schema là contract thiết kế, cần compile/test khi hiện thực. Không tạo migration domain dựa vào suy đoán chưa được duyệt.
