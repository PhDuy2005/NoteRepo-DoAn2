# Acceptance Criteria

[Chỉ mục W6.3](../W6.3-single-agent.md) · [Nguồn R1–R9](requirements.md) · [Thiết kế](detail-design.md) · [Ma trận test](test-plan-report.md)

**Kế hoạch đã duyệt, chưa nghiệm thu.** Đánh giá từng dòng sau triển khai theo [ADR 01–06](minor-adr.md). Ngưỡng phát hiện lặp cụ thể là phương án kiểm thử đề xuất.

| ID | Điều kiện đạt quan sát được | Nguồn | Test |
|---|---|---|---|
| AC01 | Mặc định WORKFLOW. SINGLE_AGENT tạo đúng một run cho cùng owner, tuần và key. Replay giữ policy gốc sau khi đổi cấu hình. MULTI_AGENT bị chặn trước khi lưu run mới. Policy không thực thi được kết thúc rõ ràng. Dữ liệu cũ đọc được. | R1, E1–E2 | T1, T8 |
| AC02 | Hai chuỗi tool khác nhau do model chọn đi qua Spring AI native. Request kế tiếp có đúng assistant call và tool response theo ID. Không có lượt ngầm. Chỉ submit mã hợp lệ mới tạo SUCCESS của agent. | R2, E3, E5 | T2, T3 |
| AC03 | Không thể truy vấn owner khác, ghi dữ liệu hoặc gọi Apply từ tool. Từ chối batch, ID lỗi, schema sai, dữ liệu quá giới hạn và mã candidate ngoài claim. Không thay đổi dữ liệu nghiệp vụ khi bị từ chối. | R2, R6, E5–E6 | T3, T7 |
| AC04 | Mọi lịch đề xuất qua cùng verifier, giữ nguyên protected và dự trữ tuần khác. Chặn `PRIORITY_BELOW_FALLBACK`. Tool đọc W5 không tạo candidate AI. Mọi bản nháp được xác minh lại trên dữ liệu hiện hành. | R4, E6–E7 | T4, T6 |
| AC05 | Phân biệt model, tool, lần sinh và repair. Một lần sinh cộng tối đa ba lần sửa kể cả khi còn lượt model. Không đặt lại ngân sách sau queue. Không bắt đầu reasoning từ giây 55, không nhận kết quả muộn, giữ chốt hạn 60 giây và terminal bất biến. | R3, E3–E4 | T2, T5, T6 |
| AC06 | Submit hợp lệ chọn đúng mã. Lỗi trước submit cứu bản đã xác minh tốt nhất thành PARTIAL. Nếu không còn bản AI hợp lệ, W5 phải qua kiểm tra để được dùng làm FALLBACK. W5 lỗi thì FAILED. STALE hoặc mất claim không công bố lịch. | R4–R5, E3, E7 | T4, T5, T6 |
| AC07 | DB và trace khi bật phản ánh đúng requested/actual, outcome, provenance, lý do dừng, token có sẵn, model/tool và repair thực tế. Summary AI khớp prompt của run. Không rò dữ liệu qua model input, output ghi log hoặc trace. Trace tắt/lỗi không làm đổi kết quả. | R5–R6, E8–E9 | T7, T8 |
| AC08 | Không đổi API và SSE. FE hiển thị đúng PARTIAL/FALLBACK sau reload. Chỉ Apply tường minh và hợp lệ mới đổi ACTIVE. Replay, conflict, owner, archive và hai baseline không hồi quy. Truy vấn runtime chỉ ở repository interface. | R1, R5, R7, E7–E10 | T6, T8, T9, T11 |
| AC09 | Có báo cáo riêng cho từng provider/model về round trip, đối số lỗi, cạnh tranh và hủy. Chỉ đánh dấu năng lực đã xác minh khi có bằng chứng thật cho từng mục. | R2, R6, [D-16](../../../approved-application-docs/system-design/08-decision-register.md#d-16---native-tool-calling---accepted) | T10 |
| AC10 | SINGLE_AGENT chạy tối đa 12 bước. Submit ở bước 12 vẫn có thể thành công. Không gọi bước 13. Phát hiện lặp khi còn ngân sách, không dừng nhầm khi lịch thay đổi. Ghi đúng lý do và đi qua đường cứu hoặc fallback có kiểm tra. | R3, R8, E4, E9, E11 | T2, T5, T7, T12 |
| AC11 | Budget Planner bảo toàn deadline và giới hạn riêng cho cả bốn strategy. Ba đường runtime dùng chung cơ chế cấp lượt. Nhánh MULTI_AGENT giả lập không thể nhân đôi lượt sửa hoặc vượt hai subagent đồng thời. Giữ chặn Generate mới cho MULTI_AGENT. | R1, R3, R9, E1–E4, E11 | T1, T5, T8, T13 |

Nếu phát hiện vi phạm kiến trúc, publish sai hoặc rò dữ liệu thì giữ nghiệm thu liên quan ở trạng thái chờ xử lý. Thiếu bằng chứng thật thì AC09 vẫn chờ xác minh cho phần thiếu. W6.3 không đủ điều kiện kết luận [Gate B v2](../../../approved-application-docs/system-design/06-implementation-roadmap.md).
