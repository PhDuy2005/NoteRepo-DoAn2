# D-09 — Tác động lưu trữ và tỷ lệ hoàn thành

- **Trạng thái quyết định:** ĐÃ DUYỆT trong đúng phạm vi tài liệu này.
- **Nguồn quyết định:** Chủ dự án chọn đồng thời việc cập nhật chính sách D-09 và tiếp tục xử lý finding W3 sau khi điều phối viên nêu lựa chọn/phạm vi và trình bày phần rà soát cuối.
- **Ngày quyết định:** 2026-12-15.
- **Trạng thái triển khai:** ĐANG CHỜ — phân kỳ W3, W4, W5, W6, W8 và W9. Duyệt chính sách không đồng nghĩa đã triển khai hoặc nghiệm thu.
- **Sổ quyết định:** [D-09](../08-decision-register.md#decisions-requiring-owner-approval).
- **Thiết kế liên quan:** [Domain model](../02-domain-model.md), [API contract](../04-api-contract.md).

## 1. Lưu trữ môn học và task

1. Mọi lệnh lưu trữ Course đều yêu cầu xác nhận tác động rõ ràng, kể cả khi Course không có task liên kết. Dùng soft archive hiện có; không xóa vật lý Course.
2. Preview W4 liệt kê toàn bộ task liên kết, gồm task đã hoàn thành và chưa hoàn thành. Không cascade archive task đã hoàn thành; giữ nguyên trạng thái và lịch sử hiện có. Task chưa hoàn thành được soft-archive cùng Course. Thao tác archive không đặt effort còn lại về 0, không đánh dấu task hoàn thành và không xóa lịch sử.
3. Session đang diễn ra chặn archive. “Đang diễn ra” được xác định bằng `startAt <= serverNow < endAt`. Trạng thái task `IN_PROGRESS` mà không có session đang chạy không tự chặn archive.
4. Bảo toàn allocation quá khứ và check-in, gồm COMPLETED, PARTIALLY_COMPLETED và MISSED; cũng giữ allocation quá khứ chưa được báo cáo. Không tạo check-in MISSED giả cho session quá khứ chưa check-in.
5. Chỉ loại session tương lai chưa check-in bằng cách tạo và áp dụng revision được sinh viên xác nhận. Quy tắc này gồm cả allocation tương lai đã pin. Giữ revision cũ cùng lịch sử allocation. Nếu đã có session thật nhưng chưa thể áp dụng revision an toàn thì fail closed. Không cấu hình provider dependency thành `INTEGRATED` trước khi workflow thực có thể áp dụng an toàn các quy tắc này.

## 2. Xác nhận, cạnh tranh và tính nguyên tử

- Preview và confirm đọc impact thực theo owner và Course. Tính lại impact khi confirm.
- Version đầu vào, confirmation fingerprint hoặc active revision đã cũ thì từ chối confirm. Nếu thời gian phía server vượt qua thời điểm bắt đầu session giữa preview và confirm, từ chối và yêu cầu preview mới vì session có thể đã thành session đang diễn ra.
- Draft cũ trở thành stale và không được apply sau khi input archive thay đổi. Active revision giữ nguyên cho tới khi revision archive được sinh viên xác nhận apply.
- Việc archive Course, archive task chưa hoàn thành, apply revision, cập nhật input version và ghi command receipt phải commit nguyên tử. Bất kỳ lỗi nào cũng rollback toàn bộ.
- Replay lệnh archive đã thành công trả kết quả cũ, không tạo mutation, tăng version, revision hoặc receipt trùng.

## 3. Định nghĩa tỷ lệ hoàn thành

Tính summary tuần đã chốt theo khoảng tuần và `asOf` của summary đó. Deduplicate theo logical session ID. Dùng allocation snapshot của revision đã ở trạng thái ACTIVE khi session bắt đầu; draft revision không tham gia.

- **Tử số (N):** số logical session đủ điều kiện có check-in COMPLETED.
- **Mẫu số (D):** tất cả logical session đã commit trong tuần có `endAt <= asOf`, gồm COMPLETED, PARTIALLY_COMPLETED, MISSED và allocation quá khứ chưa báo cáo.
- Session tương lai và đang diễn ra bị loại. Check-in COMPLETED sớm cũng chưa đủ điều kiện vào tử số hoặc mẫu số cho tới khi `endAt <= asOf`.
- Allocation bị dời hoặc bỏ trước thời điểm bắt đầu không bị tính là một missed session quá khứ trong revision cũ. Sau khi session đã bắt đầu, việc có tính vào thống kê được cố định theo allocation snapshot đã commit; chỉnh sửa active plan sau đó không tự thay đổi mẫu số.
- Phút thực tế của session PARTIALLY_COMPLETED được báo riêng, không tính vào tử số hoàn thành. Session quá khứ chưa được báo cáo vẫn vào mẫu số nhưng không tạo ledger MISSED giả.
- `completionRate = N / D`; nếu `D = 0` thì trả null.
- Summary tuần đã chốt lưu snapshot và ledger version; không tính lại từ active revision mới nhất. Nếu sau này cho phép check-in trễ hoặc chỉnh sửa, cần chính sách đã duyệt riêng và thao tác restatement có version tường minh.

**Áp dụng amendment W7-01 · F03 Option B (owner duyệt 2026-12-23).** Khi dời phiên đã kết thúc, chưa check-in sang tương lai, giữ allocation gốc trong revision lịch sử và trong D. Allocation thay thế mang logical ID mới, được check-in theo điều kiện thông thường và vào D độc lập tại endAt của nó. Tổng phút kế hoạch gồm cả hai allocation ngay khi bản thay thế có hiệu lực. Dời lịch không sinh MISSED, ledger hay credit, và không đổi remaining effort. Check-in phiên thay thế ghi credit một lần dựa trên allocation thay thế. Dời phiên chưa bắt đầu mà giữ nguyên task tiếp tục dùng cùng logical ID. Xem [quyết định W7](../08-decision-register.md#w7-owner-decisions-and-w7-01-amendment--2026-12-23).

**Ví dụ:** hai session hoàn thành, một session quá khứ MISSED và hai session tương lai cho tỷ lệ `2 / 3`; các session tương lai không được tính.

Quyết định này không xác định việc có được sửa/chỉnh check-in đã commit hay không. Phần đó tiếp tục theo D-04 và cần owner phê duyệt riêng.

## 4. Mốc triển khai và nghiệm thu

| Mốc | Hạng mục và bằng chứng bắt buộc |
|---|---|
| W3 | Course soft archive có xác nhận; trường hợp không có dependency vẫn hoạt động. Contract test doubles chỉ kiểm lifecycle provider, không thay acceptance tích hợp thật. |
| W4 | T08 với entity Task thật: preview mọi task, giữ nguyên task hoàn thành, archive task chưa hoàn thành mà không đổi effort/history, kiểm tra owner/course isolation. |
| W5 | Kiểm session và history thật: session đang chạy chặn; session tương lai chưa check-in (kể cả pinned) chỉ bị bỏ qua qua revision đã được sinh viên xác nhận và apply; giữ lịch sử/check-in quá khứ. Nếu chưa apply revision an toàn thì integrated archive vẫn unavailable. |
| W6 | Workflow Apply thật chứng minh archive cùng revision apply nguyên tử, từ chối fingerprint/version/revision cũ, rollback và idempotent replay. |
| W8 | Kiểm progress/check-in theo `asOf`: mẫu số, tử số, phút partial, session chưa báo cáo, deduplication và hành vi snapshot/ledger version đã chốt. |
| W9 | Kiểm replan chứng minh session quá khứ tiếp tục được tính ổn định, chỉnh active plan không viết lại summary đã chốt. |

AC09/T08 vẫn chờ bằng chứng end-to-end trên module thật ở các mốc tương ứng. Contract test dùng doubles không đủ để hoàn tất acceptance.
