# Minor ADR

[Chỉ mục W6.3](../W6.3-single-agent.md) · [Thiết kế](detail-design.md) · [Nguồn code E1–E11](evidence.md)

## Kế thừa quyết định đã chốt

| ID và trạng thái | Câu hỏi đã được giải quyết | Hệ quả và nguồn |
|---|---|---|
| D-14, D-16, D-17 · ACCEPTED · owner 2026-12-20 | Ai điều khiển tool và chọn strategy? Model chọn hành động trong vòng lặp do ứng dụng giới hạn. Backend cố định strategy theo run. | Giữ WORKFLOW mặc định, dùng Spring AI native, không thêm framework. [Decision register](../../../approved-application-docs/system-design/08-decision-register.md) |
| W6.2-D02–D06 · APPROVED cho W6.2 · owner 2026-12-20 | Replay, policy drift, cứu candidate và thông báo FE hoạt động thế nào? | Giữ replay trước chặn tính năng, xử lý policy không khả dụng, so vector rồi thứ tự đăng ký khi cứu, giữ summary và SSE. [ADR W6.2](../W6.2-shared-harness/minor-adr.md) |
| W6.2-P2-01 · DECIDED · owner 2026-12-21 | W5 là ngưỡng loại hay chỉ để tham chiếu? | Vẫn loại phương án kém hơn ở task ưu tiên đầu tiên có chênh lệch. Áp dụng cả khi model không gọi tool baseline. [Quyết định P2](../../dev-note/W6-generation/minor-adr.md) |
| W6.2-CLOSE-01 · ACCEPTED LIMITATION · owner 2026-12-21 | Chốt chặn trước commit và delivery trace bảo đảm đến đâu? | Giữ kiểm tra hạn, không cam kết thời điểm DB trả ACK hoặc luôn ghi được expiry. [Closure](../../dev-note/W6-generation.md#w62-final-closure--owner-decision) |

## Quyết định W6.3

**Nguồn cho W6.3-01–06** là phản hồi trực tiếp của owner ngày 2026-12-21 trong phiên review W6.3, “tôi cho phép 12 step có loop possible detection”, “tôi cũng muốn có Budget Planner dùng chung cho cả 4 strategy” và “các điểm còn lại: approve”. Owner duyệt phần còn lại của plan, thay giới hạn cũ bằng 12 bước và bổ sung hai yêu cầu dưới đây.

| ID | Câu hỏi và lựa chọn | Quyết định và hệ quả |
|---|---|---|
| W6.3-01 · APPROVED | Submit mang lại toàn bộ lịch hay chỉ mang mã phương án đã kiểm tra? | Chọn `validate_plan(allocations)` rồi `submit_plan(candidateRef)`. Tốn thêm một lượt model nhưng tránh thay lịch sau khi kiểm tra và cho phép cứu khi chưa submit. Tool đọc W5 chỉ trả tổng theo alias, không cấp mã. [R2, R4](requirements.md), [E3, E6–E7](evidence.md) |
| W6.3-02 · APPROVED WITH CHANGE | Đếm bước và sửa lịch thế nào? | Tối đa **12 bước SINGLE_AGENT** thay mức 8 ban đầu. Mỗi bước gọi model một lần và chạy tối đa một tool. Mỗi lần vào `validate_plan` kể cả sai đối số tiêu một lần đề xuất. Đọc và submit không tiêu repair. Giữ một lần sinh và tối đa ba lần sửa. Giữ các mức thử nghiệm byte và token ở [thiết kế §1](detail-design.md). [R3, R8](requirements.md), [E4](evidence.md) |
| W6.3-03 · APPROVED | Lưu policy bổ sung bằng cột mới hay mở rộng JSON hiện tại? | Thêm phần tùy chọn có phiên bản trong `policy_json` cho agent. Giữ nguyên cách đọc hai baseline khi thiếu phần này. Thử dữ liệu V9/V10 và replay trước khi kết luận không cần migration. Sai khác policy dẫn tới `POLICY_UNAVAILABLE`. [R1](requirements.md), [E2](evidence.md) |
| W6.3-04 · APPROVED | Làm gì khi model trả text, nhiều lệnh hoặc ID không dùng được? | Dừng an toàn nếu không ghép cặp được, không thực thi một phần batch. Với một tool hợp lệ có ID hợp lệ nhưng sai đối số, trả mã lỗi tối thiểu để model tự sửa trong ngân sách. Ít linh hoạt hơn hỗ trợ batch, đổi lại dễ kiểm chứng số lượt và cô lập. [R2, R6](requirements.md), [E5, E9](evidence.md) |
| W6.3-05 · OWNER DIRECTED | Chỉ chờ hết bước hay phát hiện hành vi lặp sớm? | SINGLE_AGENT phải phát hiện khả năng lặp, kể cả khi vẫn còn bước. Phân biệt lặp vô ích với sửa lịch có tiến triển. [R8](requirements.md) |
| W6.3-06 · OWNER DIRECTED | Quản lý hạn mức riêng từng strategy hay dùng chung? | Một Budget Planner cho cả bốn strategy, giữ quy tắc riêng từng chiến lược. W6.3 chuẩn bị cả hợp đồng MULTI_AGENT, giữ chặn enqueue tới W6.4. [R9](requirements.md), [E11](evidence.md) |

**Chi tiết triển khai đề xuất cho 05–06.** [Thiết kế §1 và §3](detail-design.md) đề xuất cách cấp ngân sách và dừng sớm khi lặp cùng hành động ba lần hoặc lặp một cặp hai lần mà không tiến triển. Owner chưa chỉ định thuật toán, ngưỡng hay mã dừng cụ thể. Chọn ngưỡng quá thấp có thể cắt nhầm lượt đọc lại, quá cao có thể lãng phí ngân sách. Kiểm tra cả hai hướng ở [T12–T13](test-plan-report.md).

**OPEN ngoài W6.3.** [D-07 và D-08](../../../approved-application-docs/system-design/08-decision-register.md) còn thứ tự, trọng số chất lượng mềm và tuning theo đo đạc. [D-13-A–D](../../../approved-application-docs/system-design/decisions/D-13-data-privacy-lifecycle.md) còn thời hạn lưu, xóa dữ liệu ngoài hệ thống và điều kiện triển khai công khai. Không chọn thay owner trong plan này.
