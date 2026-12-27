# Detail Design · W10

[Index](../W10-explanation.md) · [Plan design](../../dev-plan/W10-explanation/detail-design.md) · [Report](test-plan-report.md)

## D2.1 · F07 sau Phase 2

Theo [D2.1](../../dev-plan/W10-explanation/detail-design.md), origin hiệu lực là ID allocation có audit trực tiếp đã xác minh. Quyền miễn BUSY còn phụ thuộc xung đột hiện tại. [Bằng chứng R01–R02](evidence.md#f07-phase2) và [test giao dịch](test-plan-report.md#f07-negative) ghi riêng hai phạm vi này.

- **Publish.** [ReplanBaseValidation](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanBaseValidation.java) đối chiếu capture với base live và giữ origin do resolver trả về theo logical ID. [ReplanIdentity.match](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanIdentity.java) ghép protected theo ID, giữ Instant gốc, rồi lấy từng exact editable một lần theo logical ID tăng dần. Bước dự kiến không cấp ID hoặc ghi DB. [PlanningWorkerTransactions](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorkerTransactions.java) truyền origin đã xác minh vào comparator. Khi có thay đổi, normalize ghép lại, đọc lại origin và kiểm raw của từng dòng trước saveAll.
- **Apply.** [ReplanApplyValidation](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanApplyValidation.java) kiểm cả pinned trên mọi ID giữ lại. Dòng có logical ID ngoài base phải có raw null và không có audit trực tiếp. Lỗi đọc dừng giao dịch. Kiểm tra diễn ra trước đổi pointer, xác nhận tín hiệu và lưu receipt.
- **NO_CHANGE.** [ReplanPublishDecision](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanPublishDecision.java) và Apply dùng [ReplanSemanticSlot](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanSemanticSlot.java) để đếm số lần xuất hiện của từng bộ task, Instant bắt đầu, Instant kết thúc, pinned và origin hiệu lực. Chỉ dòng ghép được với base mới nhận origin. Không dùng ID do provider đặt cho editable để cấp quyền.

## Các thay đổi trước Phase 2

Frontend đã thêm parser cho giải thích và summary, panel tải theo yêu cầu, hủy kết quả cũ và tích hợp Planner, Calendar, form chỉnh sửa và lịch sử. Các thay đổi và phạm vi kiểm chứng cụ thể nằm trong [báo cáo](test-plan-report.md).

Trong [lượt T10 cuối](test-plan-report.md#t10-final), các GET giải thích lịch sử T04 và F07 ở [PlanningWorkerRaceIntegrationTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java) dùng [E30ReadSideProbe](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/E30ReadSideProbe.java). Probe giữ nguyên kiểm tra HTTP, ghi cả lượt 404 và đo các kênh M08–M09 khi bật audit. HTTP loopback có cùng vòng đời với Spring context để các test kế thừa dùng được cùng cấu hình. Thay đổi chỉ ở test. Không đổi API, xử lý nghiệp vụ, fixture, evaluator hay UX.
