# Detail Design · W10

[Index](../W10-explanation.md) · [Plan design](../../dev-plan/W10-explanation/detail-design.md) · [Report](test-plan-report.md)

Frontend đã thêm parser cho giải thích và summary, panel tải theo yêu cầu, hủy kết quả cũ và tích hợp Planner, Calendar, form chỉnh sửa và lịch sử. Các thay đổi và phạm vi kiểm chứng cụ thể nằm trong [báo cáo](test-plan-report.md).

Trong [lượt T10 cuối](test-plan-report.md#t10-final), các GET giải thích lịch sử T04 và F07 ở [PlanningWorkerRaceIntegrationTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java) dùng [E30ReadSideProbe](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/E30ReadSideProbe.java). Probe giữ nguyên kiểm tra HTTP, ghi cả lượt 404 và đo các kênh M08–M09 khi bật audit. HTTP loopback có cùng vòng đời với Spring context để các test kế thừa dùng được cùng cấu hình. Thay đổi chỉ ở test. Không đổi API, xử lý nghiệp vụ, fixture, evaluator hay UX.
