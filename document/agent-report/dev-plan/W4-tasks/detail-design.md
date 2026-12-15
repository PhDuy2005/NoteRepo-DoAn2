# Detail Design — approved W4 plan

[Chỉ mục](../W4-tasks.md) · [Nguồn](requirements.md) · [Quyết định](minor-adr.md)

Thiết kế theo W4-01–07 đã được owner duyệt; actual implementation và kết quả ở dev-note. Astra chỉ điều phối/review, Terra/Luna thực thi. W4-QA01 cho phép tạm hoãn kiểm thử T07 chưa chạy, không sửa invariant.

## Backend và migration

Theo R1/R2/R5 thêm module task tương tự course: controller, validator/DTO, domain entity, repository interfaces và service. V6__academic_tasks.sql dành riêng Task sau V5; không sửa V5 đã áp dụng, phối hợp sequence W5 khi bắt đầu milestone đó thay vì sao chép sequence cũ.

academic_task gồm id, owner_id, course_id, title VARCHAR(200), type VARCHAR(16), deadline_at DATETIME(6) UTC, estimated_minutes INT, remaining_minutes INT, importance_tenths TINYINT, completed_at nullable, archived_at nullable. Estimate>0, remaining>=0, importance10..50, completed timestamp iff remaining=0; composite FK(owner_id,course_id) tới course(owner_id,id), unique(owner_id,id). Index owner/archive/completion/deadline/importance/id và owner/course; kiểm EXPLAIN trên fixture đại diện, không tự khẳng định hiệu năng. Status là Clock projection, không thêm cron hoặc cột overdue.

Entity giữ protected no-arg constructor, invariant trong factory/domain methods; không @Data, whole-entity setters hay generated relationship traversal. Runtime queries kể cả filter, impact và archive nằm trên repository interfaces. Service chỉ điều phối business/transaction, không SQL/JPQL/JdbcTemplate/EntityManager.

## API và nhất quán

Bám [API reference](../../../approved-application-docs/system-design/04-api-contract.md): /api/v1/tasks GET phân trang/filter courseId/status/deadline range/archived, POST tạo; /{id} GET/PATCH; /{id}/complete POST; /{id}/archive-impact GET; /{id}/archive POST. Estimate assistance deferred theo W4-05, không tự thêm endpoint.

Input courseId,title,type,deadlineAt có offset,estimatedMinutes integer dương,importance decimal chính xác. Lưu tenths, từ chối bước sai thay vì rounding. Output thêm remainingMinutes,status,completedAt,archivedAt. Không PATCH owner/remaining/status. PageResponse hiện hành, page>=0,size1..100, sort deadline ASC/importance DESC/id ASC ổn định; enum freeze ASSIGNMENT/PROJECT/EXAM_PREP/OTHER. Không tự phát minh business maximum ngoài giới hạn kỹ thuật INT/title200. GET trả X-Input-Version; writes dùng If-Match input version và Idempotency-Key, error envelope/field errors theo project.

Mọi mutation khóa StudentProfile theo owner trước; permission/resource ownership trước receipt replay, replay trước stale precondition. Validate input version và business state, mutation/version bump đúng một lần cùng receipt trong transaction. Không nhận owner từ client, foreign ID không lộ dữ liệu. Create/reassign chỉ tới active course cùng owner dưới cùng lock. PATCH absent khác null; reject null trường bắt buộc và unknown fields. Archived/completed task không edit/complete lại; không reopen.

Sau409 FE giữ user edits, reload version và tạo command mới. Retry khi mất response giữ payload/key/precondition ban đầu. Account generation chặn response cũ sau logout/account switch. Không double-submit. Permission vẫn kiểm tra khi replay; response snapshot ổn định không lấy lại trạng thái đã thay đổi để giả replay.

## Effort, projection và archive

R2/W4-02/03: remaining=estimate khi tạo. Status ưu tiên completed, rồi deadline<serverNow overdue, rồi credited effort thật>0 in progress, còn lại pending; equality deadline chưa overdue. Inject Clock để kiểm các biên/offset. Planning/allocation không giảm remaining. Trước credit, estimate edit reset remaining; sau credit reject ordinary estimate edit tới khi có policy correction W8. Explicit complete remaining=0/completedAt, không fake actual/check-in, không reopen. Create và changed deadline phải tương lai; task overdue vẫn đọc và sửa trường khác mà không buộc đổi deadline.

R4/R6: CourseArchiveDependencyProvider TASK là reader read-only owner+course, trả mọi linked IDs và affected unfinished IDs. Command port riêng cascade unfinished dưới transaction CourseService, không ghép writer vào reader. Chỉ bật TASK INTEGRATED khi cả read thật và atomic workflow đầy đủ; không giả SESSION integrated. Course rỗng phải archive được.

Confirm đọc lại impact dưới owner lock; stale version/fingerprint từ chối. Course + unfinished Task + version + receipt commit/rollback cùng nhau. Completed giữ nguyên; already archived giữ history/effort, không zero remaining. Receipt Course lưu snapshot impact trước cascade để replay không mất affected IDs. Direct Task archive có preview/confirm, giữ effort/history; W4 chỉ chứng minh nhánh chưa có Session. Khi có Session thật, fail closed nếu chưa có safe revision Apply; không no-op adapter báo đã xử lý dependency chưa hỗ trợ. Giữ các gate W5/W6/W8/W9 trong AC/test plan, không đóng W3 AC09/T08 tổng thể.

## Giao diện

Astra giao việc và review theo R7; Terra/Luna hiện thực bằng components/tokens/ngôn ngữ project. Tách TasksView chọn MockTasksView/TasksApiView như Courses, thêm tasksApi/tasksStore/TaskForm; API mode mở shell /tasks, badge từ API hoặc ẩn khi chưa biết tổng. API mode dùng real Task/Course/profile, không fallback planStore. Reset task/course state khi đổi account. Catalog đọc đủ các trang với giới hạn từng trang/version-consistent snapshot.

Tái dùng BaseTextField/BaseSelect/BaseButton/StateView/StatusBadge/TabBar/FeedbackBanner/ConfirmationDialog/useDialogFocus và CourseForm conventions. BaseSelect emit string nên adapter kiểm ID/type. UI tiếng Việt, enum wire/display rõ (Quiz/Exam với EXAM_PREP), không hiển thị mã FR hoặc chi tiết kỹ thuật nội bộ. Giờ đổi chính xác sang phút nguyên, reject fractional minutes không rounding; cho nhập giờ+phút để biểu diễn mọi integer minute. Create/edit/filter/page/detail/complete/archive+cancel, no-course dẫn /courses, profile-required dẫn profile.

Course archive preview liệt kê task completed giữ lại, unfinished bị archive và already archived giữ history; không chỉ count/IDs. Lấy title/status owner-scoped theo paginated version-checked projection, không unbounded N+1. Loading/empty/no-results/error/retry/401/404/stale409 phải rõ; giữ draft, khóa submit, uncertain retry đúng command. Dialog quản lý focus/Tab/Escape; mobile không overflow. Unavailable Session/revision hiện đúng trạng thái chặn, không giả workflow.

UI thực thi theo component/UI review/browser skills của project. Terra/Luna chạy checks/browser và gửi bằng chứng, Astra review độc lập; không tự chứng nhận review độc lập của phần mình viết. Mock/component/browser-live evidence báo riêng, cap3 workers toàn W4.
