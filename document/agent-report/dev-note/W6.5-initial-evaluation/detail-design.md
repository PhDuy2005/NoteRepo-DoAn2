# Detail Design

[Chỉ mục](../W6.5-initial-evaluation.md)

Hai suite W6.3/W6.4 chạy trên Java 21 và Spring AI 2.0.3. Các biến `OPENAI_BASE_URL`, `OPENAI_MODEL` và `OPENAI_API_KEY` được nạp từ `.env` local vào tiến trình chạy. Hai biến chọn canary đặt thành `openai`. Fixture đi qua strategy/transport trực tiếp và dùng thư mục Gradle riêng dưới `.tmp`.

Prompt `w6.4-multi-agent-v3` yêu cầu khởi đầu bằng một Planner job không kèm reference, rồi mô tả các lựa chọn tự điều phối khi candidate đã được xác minh. Schema mô tả nguồn, vai trò và quan hệ giữa `candidateRef`, `attemptRef` và `critiqueRef`. Khi từ chối đối số ở Supervisor, backend trả `code`, `reason` và `hint`. Hint dựa trên trạng thái có candidate, với hướng dẫn cụ thể cho từng loại reference. Kiểm tra scope theo run, binding, verifier, loop detection và các budget vẫn dùng đường thực thi hiện hành.

F01 cho Multi Agent canary khởi tạo bean `PlanningProvider` bằng Spring và cấu hình provider của fixture. Harness ghi phiên bản, số lượt Planner và cửa sổ deadline lấy từ policy trước khi gọi strategy. [Báo cáo F01](test-plan-report.md#f01)
