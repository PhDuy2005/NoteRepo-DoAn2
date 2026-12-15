# Acceptance Criteria

[Chỉ mục](../W4-tasks.md) · [Test Plan](test-plan-report.md)

Plan và W4-01–07 đã được duyệt; implementation/verification đã bàn giao cục bộ, có T07 tạm hoãn theo owner; không tự thay owner acceptance. Trạng thái thực tế từng AC và bằng chứng nằm ở [dev-note AC](../../dev-note/W4-tasks/acceptance-criteria.md), không suy từ phê duyệt plan sang kiểm thử PASS.

| AC | Điều kiện nghiệm thu | Nguồn | Kiểm tra |
|---|---|---|---|
| AC01 | CRUD owner-scoped; foreign task/course, ADMIN bypass, thiếu profile bị từ chối; composite FK chặn cross-owner. | R1,R5,R6 | T01,T02 |
| AC02 | Validate required fields, loại task, deadline tạo tương lai, positive integer minutes, importance 1..5 bước .1; không làm tròn sai; PATCH absent/null đúng. | R1,W4-01/06 | T01,T03 |
| AC03 | Remaining khởi tạo bằng estimate, không âm; allocation không trừ effort; estimate edit/complete theo quyết định duyệt, không tạo actual/check-in giả. | R2,W4-03 | T03,T04 |
| AC04 | Completed/overdue/pending/in-progress projection theo Clock và quy tắc đã duyệt; archive độc lập status; deadline equality kiểm rõ. | R3,W4-01/02 | T03,T04 |
| AC05 | List/filter/pagination deterministic; archived vẫn đọc được theo quyền, completed task của archived course còn tra cứu, không dùng archived course cho task assignment. | R1,R4,R5 | T02,T05 |
| AC06 | Course preview Task thật đủ completed+unfinished; cascade chỉ unfinished; giữ effort/history; Course rỗng hoạt động; direct Task archive preview/confirm. | R4,R6 | T06 |
| AC07 | Confirm đọc lại impact; mutation cạnh tranh khiến version/fingerprint stale; lỗi rollback Course/Task/version/receipt; replay không mutation lần hai; provider failure fail closed. | R4,R6 | T06,T07 |
| AC08 | UI dùng catalog/API thật ở API mode, component project và tiếng Việt; create/edit/filter/complete/archive; đủ loading/empty/error/stale/retry/profile/no-course states; keyboard/mobile phù hợp. | R1–R3,R7 | T08,T09 |
| AC09 | Sau reload/hai tab/account switch dữ liệu đúng; response cũ không ghi nhầm account; 409 giữ user edits, retry uncertain dùng command cũ. | R5,R7 | T07,T08,T09 |
| AC10 | Migration fresh+upgrade giữ W1–W3; repository-only queries, quality gates và regression đạt; exact report và independent review có bằng chứng. | R6,AGENTS | T01,T02,T10 |

Không đóng W3 AC09/T08 tổng thể bằng W4 tests: Session/revision Apply/progress snapshot/replan tiếp tục chờ W5/W6/W8/W9. Optional estimate assistance N/A nếu không được duyệt; không tính thiếu optional thành PASS.

**Gate liên module D-09 — OUTSIDE W4 / NOT VERIFIED:** W5 phải chứng minh session đang chạy (`startAt <= serverNow < endAt`) chặn archive; giữ allocation/check-in quá khứ kể cả chưa báo cáo. Future unchecked sessions kể cả pinned chỉ bị loại qua revision do sinh viên xác nhận Apply. Chưa có Apply an toàn phải fail closed, không bật SESSION INTEGRATED. W6 phải kiểm server time vượt session start giữa preview/confirm, active revision/version/fingerprint cũ và atomic archive+revision Apply. W8/W9 chứng minh snapshot/ledger summary không bị viết lại. Hoàn tất AC01–10 không tự đóng những gate này.
