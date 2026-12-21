# Acceptance Criteria

[Chỉ mục W6.4](../W6.4-multi-agent.md) · [Yêu cầu](requirements.md) · [Kế hoạch kiểm thử](test-plan-report.md#test-plan)

| ID | Điều kiện kiểm chứng | Yêu cầu và ca test |
|---|---|---|
| AC01 | Cấu hình Multi-Agent khởi tạo run qua Generate hiện hành. Policy/receipt được freeze và replay theo owner/key. Policy thiếu hoặc không khớp kết thúc trước lượt model đầu, với lỗi hiện hành. Dữ liệu lịch sử và default WORKFLOW hoạt động. | R1 · T1, T11 |
| AC02 | Từ hai chuỗi tool call khác nhau của Supervisor, hệ thống thực thi hai đường điều phối khác nhau. Có ca tuần tự và ca song song độc lập, với request Planner và Critic chồng thời gian qua transport trong cùng run. Bỏ qua Critic theo lựa chọn vẫn có thể SUCCESS. | R2, R5 · T2, T3 |
| AC03 | Planner là vai trò duy nhất gửi được allocations. Critic chỉ trả góp ý hợp lệ. Supervisor chỉ gửi ID đã xác minh, đúng run. Tool sai quyền, alias lạ, ID chéo run, DTO sai và native batch sai bị chặn. | R2, R4 · T2, T7, T9 |
| AC04 | Budget Planner giữ trần một initial và tối đa ba repair toàn run, trần model/tool/delegation theo policy, hai child đồng thời mỗi run và trần app. Hủy, shutdown và executor reject không làm rò slot hoặc nhả slot khi request vẫn đang hoạt động. Không có transaction DB trong model call. | R3 · T3–T6, T8 |
| AC05 | Queue tính vào 55/60 giây. Không bắt đầu lượt lý luận và không đăng ký/submit muộn. Worker giữ submit đã chốt hợp lệ trước cutoff, reject callback muộn và chặn publish sau execution deadline bằng guard hiện có. | R3, R5–R6 · T5, T6, T8 |
| AC06 | Candidate cho rescue đã qua cùng verifier và W5 gate, chọn theo vector ưu tiên trước và phá hòa ổn định. Critic lỗi hoặc hết compute với pool có lịch hợp lệ trả PARTIAL. Pool rỗng đi W5 FALLBACK hoặc FAILED. Outcome, actual strategy và provenance phản ánh đúng đường thực thi. | R4–R6 · T4, T6–T9 |
| AC07 | Generate công bố tối đa một draft hợp lệ. Input đổi, mất claim hoặc sai owner không tạo revision sai. Planner nhận kết quả qua HTTP/SSE, phục hồi đúng run và chỉ Apply khi sinh viên xác nhận. Ba strategy cũ qua gate hồi quy. | R1, R4, R6 · T1, T8, T10, T11 |
| AC08 | Bằng chứng liên kết run, role, invocation, interval, budget và outcome. Artifact loại raw prompt/response, chain-of-thought, PII và secrets. Usage thiếu được thể hiện. | R6 · T3, T6, T9 |
| AC09 | Báo cáo rõ từng capability trên OpenAI-compatible và Ollama, gồm round trip, đối số sai, concurrency và mức quan sát cancellation. Capability thiếu bằng chứng giữ **NOT VERIFIED**. | R7 · T12 |

W6.4 cần kết quả trực tiếp cho AC01–AC08 và báo cáo giới hạn AC09. W6.5 tổng hợp bằng chứng đủ bốn strategy, corpus so sánh, E2E và Gate B v2. [AC chung W6](../W6-generation/acceptance-criteria.md) · [Evaluation](../../../approved-application-docs/system-design/07-evaluation-strategy.md#w6-initial-comparison-and-w11-full-benchmark)
