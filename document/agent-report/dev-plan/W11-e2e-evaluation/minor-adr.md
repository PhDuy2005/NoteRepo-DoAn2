# Minor ADR

## W11-02 A · Amendment Phase 4.3 · APPROVED C

Owner duyệt ngày 28/12/2026 trong yêu cầu Phase 4.3, base `3c83c59`. Câu hỏi là có chạy T07 khi hợp đồng cận token theo adapter và cap matched còn bỏ ngỏ hay không. Phương án A gốc yêu cầu cùng trần calls, tổng token và deadline. Owner chọn C cho Phase 4.3, chạy product offline trước và hoãn W11-P4-01 cùng W11-P4-02. Token reservation và policy product nằm ngoài phạm vi sửa. Matched giữ **NOT VERIFIED**, 120 ô matched giữ **NOT RUN** trong manifest gốc. Live **NOT RUN**. R01 áp dụng cho 15 lượt C12 product, gồm 12 product NFR và 3 E3 experimental. [Quyết định và hệ quả](../../dev-note/W11-e2e-evaluation/minor-adr.md#phase-43--product-budget-benchmark)

[Chỉ mục W11](../W11-e2e-evaluation.md)

## Quyết định đã có

| ID | Nguồn, ngày và hệ quả |
|---|---|
| W11-PLAN · ACCEPTED | Ngày 27/12/2026, owner trả lời “approved” sau khi nhận [kế hoạch W11](../W11-e2e-evaluation.md) gồm chỉ mục và sáu tài liệu. Cùng ngày, owner yêu cầu bỏ đề xuất tuyển người đo UX và ấn định cỡ mẫu vì thiếu người và thời gian. Việc triển khai và chạy benchmark live cần chỉ đạo riêng. |
| W11-K1 · KẾ THỪA | [Owner 20/12/2026, D-14–17](../../../approved-application-docs/system-design/08-decision-register.md) giữ bốn strategy, mặc định WORKFLOW, delegation động và deadline chung. E3/E4 là hai chế độ đo. Sau W11 mới xem xét default. |
| W11-K2 · KẾ THỪA | [Owner 21/12/2026](../../dev-note/W6-generation/minor-adr.md) giữ W5 floor đã triển khai dù [bảng metric ban đầu](../../../approved-application-docs/system-design/07-evaluation-strategy.md) mô tả ngưỡng là đề xuất. [Owner 22/12/2026](../W6.5-initial-evaluation/minor-adr.md) chọn báo riêng M1–M6 cho pilot. Đề xuất W11 tái dùng v1, không tự chốt trọng số D-07. |
| W11-K3 · KẾ THỪA | [W6.5, 22/12/2026](../../dev-note/W6.5-initial-evaluation/minor-adr.md) chọn OpenAI-compatible trước. Danh sách bắt buộc Gate B vẫn mở. Phê duyệt pilot cũ không cấp ngân sách W11. |

## Quyết định W11 đã duyệt

Nguồn chung cho ba quyết định dưới đây là chỉ đạo của owner ngày 27/12/2026 trong “W11 — Fix design review findings”, mục 2.

| ID | Câu hỏi và lựa chọn | Quyết định và hệ quả |
|---|---|---|
| W11-01 · APPROVED · A | Dùng executor tuần tự riêng hay chỉ phân tích các nhánh quan sát được? | Chọn executor tuần tự riêng cho E3 theo [thiết kế](detail-design.md), kiểm parity trước T07. Chỉ quan sát có nguy cơ thiên lệch chọn mẫu và thiếu E3. |
| W11-02 · APPROVED · A | Match cả tài nguyên và thời gian hay chỉ thời gian? | Dùng chung trần model calls, tổng token và deadline cho E1–E4. T00 kiểm khả năng cưỡng chế và đối soát. Thiếu bằng chứng thì matched budget vẫn NOT VERIFIED. |
| W11-03 · APPROVED · A | Chạy benchmark đầy đủ theo từng nhóm hay cùng lúc cả hai họ provider? | Canary cả OpenAI-compatible và Ollama. Chạy đủ ma trận trước cho một nhóm đạt capability. Báo riêng trạng thái từng họ, không ngoại suy kết quả hoặc tự mở rộng sang nhóm thứ hai. |

## R01 · APPROVED

Owner, yêu cầu W11 Phase 1 ngày 27/12/2026. Phạm vi PERF-01 là cả 30 click hay chỉ bốn strategy product? Chọn 12 click product E0/E1/E2/E4. Giữ 3 E3 product và 15 matched trong nhóm experimental riêng. Cả 30 vẫn bắt buộc cho so sánh. Xem [AC07](acceptance-criteria.md) và [T05/T07](test-plan-report.md).

**Còn mở trước khi chạy live, kể cả canary T06.** Owner cần chốt model cụ thể, cap tài nguyên (gồm số lần gọi và tổng token) và trần chi phí. Phê duyệt thiết kế không cấp quyền thực thi hay chi tiêu.
