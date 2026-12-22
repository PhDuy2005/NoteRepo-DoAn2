# Theo dõi agent tạo lịch · Evidence

[Chỉ mục](../W6-agent-progress-ui.md)

[Bằng chứng triển khai](../../dev-note/W6-agent-progress-ui/evidence.md)

## Đối chiếu source · 5b6781d · 2026-12-22

| Nguồn hiện hành | Kết luận cho thiết kế |
|---|---|
| [PlannerView](../../../../FE/src/views/PlannerView.vue) · trackRealRun và StateView | Đã có lưu runId, theo dõi và tải lại draft. Loading dùng chung, danh sách Active nằm trước vùng loading. Cần tách lúc Generate. |
| [planningApi](../../../../FE/src/services/planningApi.ts) · streamRun và waitForRun | Parse status nhưng chỉ trả kết quả terminal cho view. Có một lượt mở lại SSE. Cần chuyển cả trạng thái trung gian lên UI. |
| [PlanningRunService.View](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningRunService.java) | Chỉ có runId, weekStart, status, revisionId và errorCode. Không suy ra tác nhân đang chạy từ RUNNING. |
| [PlanningRunEvents](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/controller/PlanningRunEvents.java) | View trùng gửi heartbeat. Đưa snapshot vào View để thay đổi pha có thể được phát trong cùng RUNNING. |
| [PlanningWorker](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorker.java) | capture, compute, decide và publish là các điểm có thể gắn mốc. Có đường lỗi và dự phòng. |
| [MultiAgentPlanningStrategy](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/MultiAgentPlanningStrategy.java) | Planner và Critic có thể chạy song song. Không thể mặc định mọi lượt đều có Critic. |
| [W6-07](../W6-generation/implementation-contract.md) và [spec SSE](../../../../FE/src/services/planningApi.spec.ts) | Giữ lựa chọn SSE của owner và hồi quy khi EOF, mất kết nối, abort. |

Đây là baseline đọc code. Chưa đo độ trễ cập nhật, tải ghi DB hoặc giao diện thực tế của đề xuất.
