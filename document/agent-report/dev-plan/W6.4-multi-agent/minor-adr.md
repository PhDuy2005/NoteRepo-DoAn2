# Minor ADR

[Chỉ mục W6.4](../W6.4-multi-agent.md) · [Thiết kế](detail-design.md) · [Bằng chứng](evidence.md)

## Phê duyệt kế hoạch

**W6.4-PLAN · OWNER APPROVED.** Ngày 2026-12-21, owner trả lời “approved” sau khi nhận plan W6.4 và yêu cầu publish tài liệu lên branch `w6.4`. Phê duyệt áp dụng cho kế hoạch W6.4. W6.4-02, W6.4-03 và W6.4-04 giữ trạng thái hiện tại cho đến khi có quyết định riêng. [Chỉ mục W6.4](../W6.4-multi-agent.md)

## Quyết định kế thừa

| ID và trạng thái | Câu hỏi và quyết định | Hệ quả và nguồn |
|---|---|---|
| W6.4-01 · KẾ THỪA | Chọn topology nào? Owner chấp nhận Supervisor điều phối Planner và Critic tùy chọn, hỗ trợ tuần tự và song song có giới hạn. Backend config chọn strategy và mặc định WORKFLOW. | W6.4 mở Multi-Agent trong Generate, giữ chung lifecycle. [D-14–D-17, owner ngày 2026-12-20](../../../approved-application-docs/system-design/08-decision-register.md) |
| W6.4-05 · KẾ THỪA | W5 là ngưỡng loại hay chỉ để so sánh? Giữ ngưỡng PRIORITY_BELOW_FALLBACK theo quyết định mới hơn của owner. | Câu mô tả “proposal” ở Architecture §4 còn lệch với quyết định P2. W6.4 kiểm thử verifier hiện hành. [W6.2-P2-01, owner ngày 2026-12-21](../../dev-note/W6-generation/minor-adr.md#w62-p2-01--ngưỡng-w5-fallback) |
| W6.4-06 · KẾ THỪA | Mỗi strategy có Budget Planner riêng hay dùng chung? Owner chọn dùng chung, giới hạn riêng theo policy. | Giữ 12 bước của SINGLE_AGENT. Multi-Agent có tham số riêng và chịu trần 55/60 giây cùng một initial, tối đa ba repair. [W6.3-02, W6.3-06, owner ngày 2026-12-21](../W6.3-single-agent/minor-adr.md#quyết-định-w63) · [D-08](../../../approved-application-docs/system-design/08-decision-register.md) |

## Đề xuất chờ chốt

W6.5-F01 cập nhật riêng mặc định runtime từ 3 lên 6 lượt mỗi lần giao việc Planner. Dòng W6.4-02 ghi lại đề xuất ban đầu. [Quyết định W6.5-F01](../W6.5-initial-evaluation/minor-adr.md)

| ID và trạng thái | Câu hỏi, lựa chọn và đề xuất | Hệ quả và nguồn |
|---|---|---|
| W6.4-02 · OPEN | Ngân sách bao nhiêu? Đề xuất cấu hình thử **20 model calls, tối đa 20 tool calls, 6 delegation/run**, với tối đa 8 lượt Supervisor, 3 lượt mỗi Planner invocation, 1 lượt mỗi Critic invocation, 4 lần giao Planner và 2 lần giao Critic. Giữ giới hạn thấp hơn nếu config repair hiện hành thấp hơn 3. Cấp chỗ ở một Budget Planner và tính lượt sinh/sửa khi nhận việc Planner. Phương án chặt hơn giảm lượt để đo nhanh, phương án nới cần thêm evidence chi phí và deadline. | Một đường gồm bốn Planner chạy đủ 3 lượt, hai Critic và năm lượt Supervisor cần 19 model calls. Các trần role vẫn chịu trần tổng và deadline. Đề xuất dùng byte/token cap W6.3 làm điểm xuất phát, pool tối đa bốn candidate. Đây là tham số chạy thử. [W6.3 handoff](../../dev-note/W6-generation/minor-adr.md#w63) · [NFR-PERF-01](../../../approved-application-docs/requirements_analysis.md#nfr-perf-01-performance--thời-gian-sinh-kế-hoạch) |
| W6.4-03 · ĐỀ XUẤT | Giữ topology và mức song song ban đầu thế nào? Đề xuất một Planner và một Critic cho mỗi batch song song, với **hai slot subagent mỗi tiến trình** trong deployment hiện tại. Lựa chọn khác là pool lớn hơn hoặc cho hai Planner chạy hai nhánh. | Đủ chứng minh overlap độc lập trong một run. Khi slot bão hòa, Supervisor có thể thử tuần tự trong budget. Nếu triển khai nhiều replica, cần xác minh giới hạn toàn hệ thống trước khi dùng cấu hình đó. [D-15](../../../approved-application-docs/system-design/08-decision-register.md) · [E6](evidence.md) |
| W6.4-04 · OPEN | Giải hòa rescue khi vector ưu tiên bằng nhau thế nào? Đề xuất dùng thứ tự grant Planner đã cấp trước khi chạy cho baseline W6.4. Phương án thêm soft metric như fragmentation hoặc preference cần công thức và thứ tự được version hóa trước đánh giá. | Quyết định rescue ổn định khi thứ tự callback thay đổi. Điểm/góp ý Critic không thay ngưỡng hard rules. Handoff phương án và version sang W6.5. [Architecture §4, §6](../../../approved-application-docs/system-design/05-agent-architecture.md) · [D-07](../../../approved-application-docs/system-design/08-decision-register.md) |

**Ngoài phạm vi quyết định W6.4.** D-07 vẫn mở thứ tự và trọng số chất lượng mềm. D-08 còn tuning theo đo đạc. D-13-A–D còn các mục retention, xóa dữ liệu ngoài hệ thống và điều kiện triển khai công khai. Giữ giới hạn DB lock/commit acknowledgement và expiry trace đã được owner chấp nhận. [D-13](../../../approved-application-docs/system-design/decisions/D-13-data-privacy-lifecycle.md) · [W6.2-CLOSE-01](../../dev-note/W6-generation.md#w62-final-closure--owner-decision)
