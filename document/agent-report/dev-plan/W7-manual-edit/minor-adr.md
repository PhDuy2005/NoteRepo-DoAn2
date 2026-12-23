# W7 · Minor ADR

[Chỉ mục](../W7-manual-edit.md)

Theo [decision register](../../../approved-application-docs/system-design/08-decision-register.md) và [phạm vi W5 đã duyệt](../W5-planning-foundation/minor-adr.md). Các đề xuất dưới đây lập ngày 2026-12-22. Khi chốt ghi nguồn và ngày quyết định.

## W7-01 · APPROVED · D-05 cho phép sửa những phiên nào?

Khóa phiên đang học hoặc đã check-in, chỉ sửa quá khứ chưa báo cáo trong tuần active hiện tại, giữ snapshot D-09 và không cho tạo check-in hồi tố sai allocation. Sinh viên chủ động bỏ ghim trước khi dời hoặc xóa. Phương án khóa toàn bộ quá khứ đơn giản hơn nhưng thu hẹp UC-07.

Nguồn quyết định: owner phản hồi “approved” ngày 2026-12-23 sau khi điều phối viên trình bày bốn đề xuất W7-01, W8-01, W8-02 và W8-03. W7 ghi snapshot lịch mới trong khi W8 đọc allocation gốc đã có hiệu lực tại startAt.

### Amendment W7-01 · F03 Option B · APPROVED 2026-12-23

Owner phê duyệt Option B trong *W7–W8 — Final Remediation with Owner Approval* trên HEAD 420399d. Dời phiên đã kết thúc, chưa check-in sang tương lai bỏ allocation cũ khỏi revision Active mới, giữ nguyên snapshot gốc trong lịch sử và cấp logical ID mới cho allocation thay thế. Áp dụng đầy đủ validator. Phiên chưa bắt đầu vẫn giữ ID khi dời cùng task. Giữ bảo vệ phiên đang học, ghim và đã check-in.

W8 giữ phiên gốc trong mẫu số D-09, đếm bản thay thế độc lập tại endAt, cho check-in theo điều kiện thông thường và quy credit duy nhất về bản thay thế. Dời lịch không sinh MISSED hay thay đổi remaining effort. Owner chọn tách identity thay cho cách giữ ID và thay quy tắc tìm allocation thực hiện, vốn cần giải quyết lại cách quy lịch sử và chống trừ effort hai lần.

## W7-02 · APPROVED 2026-12-23 · D-10 truyền xung đột và chống gửi lặp thế nào?

Owner duyệt details trong envelope hiện hành, If-Match và Idempotency-Key bắt buộc cho POST/PATCH/DELETE trong *W7–W8 — Final Remediation with Owner Approval*. Giữ receipt gốc để phục hồi khi mất phản hồi. Phương án preview riêng và chỉ key POST cần thêm đường dẫn và cách khôi phục PATCH/DELETE mất phản hồi.

## W7-03 · APPROVED 2026-12-23 · Ngoại lệ thủ công nào được chấp nhận?

Owner duyệt chính sách hiện có trong *W7–W8 — Final Remediation with Owner Approval*. Nghỉ dưới 15 phút tạo cảnh báo theo BR-PLAN-007. Chỉ trùng giờ bận được phép xác nhận bằng fingerprint và ghi audit. Các điều kiện cứng khác vẫn bắt buộc. Nới deadline hoặc cap cần thay đổi quy tắc và validator riêng.
