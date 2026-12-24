# Evidence

[Chỉ mục](../W9-replan.md) · [Test Report](test-plan-report.md).

- Cây bắt đầu từ HEAD `95d064ca01b7ed13d4b393c77c67139013c77150` với thay đổi W9 chưa commit; HEAD không định danh đầy đủ cây đang thử.
- MySQL 8.4.9 trong container `edumate-w9-qa-db`, loopback port 13329: `edumate_test` cho suite, `app_test` cho thử SQL upgrade và `w9_flyway_upgrade` cho Flyway upgrade; không dùng fixture ứng dụng.
- Chạy tuần tự SQL V1–V14, seed owner giả lập và bốn run 801–804 trong `app_test`, sau đó chạy V15 qua MySQL CLI. Run 801 RUNNING còn hạn và tạo sớm nhất giữ status/claim; run 802 RUNNING cùng lane chuyển STALE/RUN_SUPERSEDED và xóa claim/lease; run 803 hết hạn và 804 ở tuần khác vẫn QUEUED. Cả bốn backfill GENERATE. Assertion đếm bốn điều kiện trả 4.
- [W9FlywayUpgradeTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W9FlywayUpgradeTest.java) chạy riêng Flyway target 14, seed hai run, migrate V15 và validate history: **PASS**.

## Vòng sửa findings F01–F04

- Review lấy `1927cb9c0d8cd23e0fe8e97a96bdd547219a824e` làm mốc. `w9` bắt đầu vòng sửa tại `1f0bccc`, có thêm cập nhật skill `commit-writer` ngoài phạm vi W9.
- Kiểm tra Git và hash từng file migration giữa checkout và bản sao backend dùng để chạy opt-in. Các migration giữ nguyên so với commit review. Lần kiểm tra mới chạy trên MySQL 8.4.13 cô lập, native Windows, tại loopback `13329`. [Kết quả T01 vòng sửa](test-plan-report.md#review-findings-f01-f04).

| Finding | Trước | Sau và nguồn triển khai |
|---|---|---|
| F01 | So sánh giá trị evidence giữa mọi loại ID khiến priority của công việc khác bị gán cho phiên ghim. | Phân loại theo mã và miền dữ liệu (phiên, công việc, ngày, cặp phiên). Bộ kiểm tra hard constraints trả chính xác hai phiên có xung đột khoảng cách. Priority comparator đứng ngoài đường phân loại. [ReplanPreflight](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanPreflight.java) · [SessionSpacing](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/SessionSpacing.java) |
| F02 | Feasibility dùng W7 manual validation, cho phép nghỉ ngắn dưới 15 phút. | Dùng chung structural verifier nghiêm ngặt, xét exact busy override hợp lệ và trả UNKNOWN khi chưa hoàn tất tìm kiếm trong budget. W7 tiếp tục dùng manual validation. [PlanningEngine](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningEngine.java) · [ReplanPreflight](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanPreflight.java) |
| F03 | Preflight dùng hard deadline thay compute deadline. Terminal write thiếu chốt đồng nhất cho phiên bản lịch, claim và thời điểm commit. | Dùng execution context W6, giữ ngân sách 55/60 giây từ accept. Khóa và kiểm claim trước khi ghi metadata, giữ terminal CAS, kiểm freshness và dùng guard commit để rollback khi qua biên tuần hoặc deadline. Query khóa nằm trong repository interface. [PlanningWorker](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorker.java) · [ReplanPreflightCoordinator](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanPreflightCoordinator.java) · [PlanningRunRepository](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/repository/PlanningRunRepository.java) |
| F04 | Kết quả không nháp chủ yếu hiện thông báo chung và thiếu chi tiết `replanWarnings`. | Hiển thị cảnh báo tiếng Việt từ run projection, gồm giờ, phiên, công việc, lý do và hướng xử lý khi có dữ liệu. Giữ cảnh báo khi đóng/mở modal, chỉ nhận phản hồi thuộc run/tuần hiện tại và giữ nhãn riêng cho W6 PARTIAL. [PlannerView](../../../../FE/src/views/PlannerView.vue) · [ReplanRunResult](../../../../FE/src/components/domain/ReplanRunResult.vue) |
