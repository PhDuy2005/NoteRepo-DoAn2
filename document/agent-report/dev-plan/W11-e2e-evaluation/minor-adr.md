# Minor ADR

[Chỉ mục W11](../W11-e2e-evaluation.md)

## Quyết định đã có

| ID | Nguồn, ngày và hệ quả |
|---|---|
| W11-PLAN · ACCEPTED | Ngày 27/12/2026, owner trả lời “approved” sau khi nhận [kế hoạch W11](../W11-e2e-evaluation.md) gồm chỉ mục và sáu tài liệu. Cùng ngày, owner yêu cầu bỏ đề xuất tuyển người đo UX và ấn định cỡ mẫu vì thiếu người và thời gian. W11-01 đến W11-03 vẫn OPEN. Việc triển khai và chạy benchmark live cần chỉ đạo riêng. |
| W11-K1 · KẾ THỪA | [Owner 20/12/2026, D-14–17](../../../approved-application-docs/system-design/08-decision-register.md) giữ bốn strategy, mặc định WORKFLOW, delegation động và deadline chung. E3/E4 là hai chế độ đo. Sau W11 mới xem xét default. |
| W11-K2 · KẾ THỪA | [Owner 21/12/2026](../../dev-note/W6-generation/minor-adr.md) giữ W5 floor đã triển khai dù [bảng metric ban đầu](../../../approved-application-docs/system-design/07-evaluation-strategy.md) mô tả ngưỡng là đề xuất. [Owner 22/12/2026](../W6.5-initial-evaluation/minor-adr.md) chọn báo riêng M1–M6 cho pilot. Đề xuất W11 tái dùng v1, không tự chốt trọng số D-07. |
| W11-K3 · KẾ THỪA | [W6.5, 22/12/2026](../../dev-note/W6.5-initial-evaluation/minor-adr.md) chọn OpenAI-compatible trước. Danh sách bắt buộc Gate B vẫn mở. Phê duyệt pilot cũ không cấp ngân sách W11. |

## Quyết định W11 đang mở

| ID | Câu hỏi và lựa chọn | Khuyến nghị, hệ quả và thời điểm |
|---|---|---|
| W11-01 · OPEN | Dùng executor tuần tự riêng hay chỉ phân tích các nhánh quan sát được? | Chọn executor test theo [thiết kế](detail-design.md), kiểm parity trước T07. Chỉ quan sát có nguy cơ thiên lệch chọn mẫu và thiếu E3. |
| W11-02 · OPEN | Match theo calls và token hay chỉ thời gian? | Chọn cả hai trần tài nguyên cùng deadline. T00 công bố cap số cụ thể và khả năng đo của từng model trước live. Chỉ bằng thời gian phải ghi rõ giới hạn, không tuyên bố ngang chi phí. |
| W11-03 · OPEN | Một hay cả hai họ provider bắt buộc cho benchmark và Gate B? Dùng model nào, trần request/token/chi phí nào? | Đề xuất canary cả hai, benchmark đủ một nhóm đạt capability trước, mở rộng nhóm thứ hai khi được duyệt. Chốt model, phạm vi gate và trần trước T06 live. Thiếu nhóm bắt buộc giữ NOT VERIFIED. |

Chỉ chuyển sang ACCEPTED khi ghi được phản hồi owner, ngày và phạm vi áp dụng. Có thể duyệt plan riêng với việc triển khai và chạy live.
