# Minor ADR — đề xuất và quyết định mở

[Chỉ mục](../W4-tasks.md)

Nguồn chính: [decision register](../../../approved-application-docs/system-design/08-decision-register.md). **W4-01–07 APPROVED 2026-12-15**: chủ dự án chỉ thị “approve thông tin trong plan nhé (chưa implement)”, chọn các phương án khuyến nghị dưới đây; alternative chỉ là phương án đã cân nhắc. Chỉ thị tiếp theo “oke, thực thi W4” cho phép triển khai. Phê duyệt này chỉ áp dụng phạm vi W4, không sửa trạng thái toàn bộ quyết định trong approved docs.

| ID / trạng thái | Câu hỏi | Lựa chọn / khuyến nghị | Hệ quả |
|---|---|---|---|
| W4-01 · APPROVED 2026-12-15 | Deadline sửa có được về quá khứ? | Theo D-03 đề xuất: tạo/sửa deadline phải tương lai; task đã overdue vẫn đọc được, sửa trường khác không bị buộc đổi deadline. Alternative cho phép nhập deadline quá khứ khi edit với cảnh báo. | Chốt validation edit và boundary tests; không coi D-03 đã duyệt. |
| W4-02 · APPROVED 2026-12-15 | Status là projection hay được PATCH trực tiếp? | Theo domain proposal: completed trước, rồi overdue (`deadline < now`), rồi credit thật>0 in progress, còn lại pending; Clock inject. Không direct arbitrary status. Alternative manual status cần transition policy. | W4 chưa có check-in nên không tạo credit giả; cần fixtures/domain tests cho projection, W8 tích hợp thật. |
| W4-03 · APPROVED 2026-12-15 | Estimate edit, explicit complete và reopen xử lý thế nào? | Theo D-04: trước credit sửa estimate reset remaining; sau credit reject ordinary estimate patch; explicit complete đặt remaining=0 không tạo actual; không reopen. Alternative explicit re-estimate/correction command cần ledger/version policy riêng. | W4 có thể làm contract an toàn, W8 vẫn phải chốt correction/remaining input; D-09 không duyệt thay D-04. |
| W4-04 · APPROVED 2026-12-15 | Migration và command port archive? | V6 riêng Task sau V5; reader impact giữ read-only, command port cascade dưới transaction CourseService; đổi sequence W5 sau khi phối hợp. Alternative gom writer vào reader bị loại vì trái contract W3. | Bật TASK INTEGRATED chỉ khi workflow Task thật đầy đủ; không đóng Session acceptance. |
| W4-05 · APPROVED 2026-12-15 | Estimate assistance trong MVP W4? | Manual estimate là baseline; defer endpoint/spike tùy chọn (D-11). Alternative rule-based suggestion người dùng chủ động xác nhận, không auto-save; LLM cần privacy/consent riêng. | Không tự gửi task text ra provider; nếu owner coi UN-12 bắt buộc phải mở deliverable/test riêng trước khi nghiệm thu. |
| W4-06 · APPROVED 2026-12-15 | Nhập giờ lẻ và API effort chính xác ra sao? | API integer minutes; UI đổi giờ sang phút và từ chối nếu không biểu diễn được phút nguyên, không silently round; title<=200 theo DB, enum thống nhất trước freeze. Alternative nhập trực tiếp phút hoặc giờ+phút. | Chốt form UX, bounds kỹ thuật và decimal conversion tests với Astra. |
| W4-07 · APPROVED 2026-12-15 | Có đổi môn khi sửa task không? | FR cho chỉnh sửa nhưng API mẫu PATCH chưa nêu courseId. Đề xuất cho đổi sang course active cùng owner dưới owner lock, tính lại archive impact/version; alternative khóa môn sau tạo và giải thích trong UI. | Chốt contract với Astra trước implement; nếu chọn khóa phải đánh giá có đáp ứng UC-04, không tự giới hạn quyền sửa từ thiếu sót API mẫu. |

## Quyết định đã có hiệu lực

- **W4-QA01 — APPROVED TEMPORARY DEFERRAL 2026-12-15:** nguồn owner “T07 tạm thời chưa test cũng được”. Giữ T07 trong test plan để chạy sau; ca chưa chạy ghi DEFERRED BY OWNER / NOT RUN, không thành PASS và không thay yêu cầu nhất quán/transaction. Skill W4-SK01 được duyệt riêng, giao agent độc lập dùng skill-creator; Astra vẫn chỉ điều phối/review.

- **Phân vai cập nhật — USER DIRECTIVE 2026-12-15:** Astra chỉ điều phối và review; không trực tiếp implementation, sửa lỗi hoặc chạy kiểm thử. Terra/Luna thực thi, cap 3 toàn W4 giữ nguyên. Yêu cầu tạm dừng sau khi sửa Markdown có hiệu lực; chỉ tiếp tục khi chủ dự án yêu cầu.

- **D-09 — APPROVED 2026-12-15:** nguồn owner tại [decision detail](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md); W4 áp dụng đúng policy, không hỏi lại archive completed/unfinished và không sửa approved content.
- **Phân vai — USER DIRECTIVE 2026-12-15:** 6.3-Astra điều phối UI; tối đa 3 Terra/Luna đồng thời trên toàn W4. Quyền triển khai được cấp riêng qua chỉ thị “oke, thực thi W4”; không tự commit.

D-06 reservations và D-13 unresolved privacy/deployment tiếp tục mở theo sổ quyết định; không tự đưa giải pháp W5/W8/public deployment vào W4. Phần check-in correction/summary N/A cho implementation W4 vì thuộc W8, nhưng giữ gate để không phá hợp đồng tương lai.
