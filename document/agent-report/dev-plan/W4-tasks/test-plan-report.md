# Test Plan / Test Report

[Actual Test Report trong dev-note](../../dev-note/W4-tasks/test-plan-report.md). Phần Test Report bên dưới là baseline lúc lập kế hoạch.

[Chỉ mục](../W4-tasks.md) · [AC](acceptance-criteria.md)

## Test Plan

**W4-QA01, owner 2026-12-15:** T07 được phép tạm hoãn kiểm thử. Kịch bản vẫn giữ để thực hiện sau; xem actual report cho phần đã chạy. Ca còn thiếu ghi **DEFERRED BY OWNER / NOT RUN**, không suy thành PASS hay thay invariant nghiệp vụ.

| ID | Kịch bản và bằng chứng dự kiến |
|---|---|
| T01 | Unit validators/domain: blank/null/unknown fields, enum, importance 1/5/.1/sai bước, effort 0/âm/phân số/overflow; invariants và repository-only architecture review. |
| T02 | Isolated MySQL thật: fresh migration và upgrade V5 có profile/availability/course, FK cross-owner, filters/page bounds/index, cleanup đúng FK. Kiểm actual datasource trước context/Flyway/fixtures; không H2 thay SQL acceptance. |
| T03 | Clock cố định: create deadline trước/bằng/sau now; offset UTC/local; overdue tại equality và sau deadline; sửa deadline quá khứ theo W4-01; estimate edits theo credit/completion; archived mutation. |
| T04 | Complete remaining=0, completedAt, không fake ledger; no reopen theo decision; planned allocation không thay remaining; chuẩn bị contract cho W8 credit mà không tạo check-in module giả. |
| T05 | API owner A/B, USER/ADMIN/anonymous, missing profile, own/foreign/archived course; filters/status/deadline/pagination; completed task gắn archived course vẫn đọc đúng. |
| T06 | D-09 W4 với Task thật: empty course, completed/unfinished/already archived mix, linked vs affected IDs, cascade và direct archive giữ remaining/history, reader failure/command failure rollback toàn bộ; không chỉ mocked provider. |
| T07 | Hai transaction dùng cùng owner lock: create/reassign/edit/complete/archive cạnh tranh preview-confirm; stale token; same key/same command replay, different hash conflict; response lost retry; receipt không tăng version lần hai. |
| T08 | Vitest API/store/view: DTO conversion, changed-field PATCH, request errors, 409 giữ edits, uncertain retry, late response sau logout/switch account, mock/API separation, course pagination/prerequisite states. |
| T09 | Browser API mode desktop/mobile, keyboard/focus/form errors, loading/empty/error, course/create/edit/complete/archive+cancel, reload/hai tab/hai account, held late response thực sự delivery. Chụp screenshot và ghi scenario/run evidence. |
| T10 | Full backend/FE regression, review độc lập, W1/W2/W3 không đổi hành vi, quality checks/token checks theo skill. Session/history/revision checks chưa thể chạy phải ghi NOT RUN với milestone. |
| G-D09 | **OUTSIDE W4 / NOT RUN**, bàn giao W5/W6: ongoing start<=now<end block; time crosses start giữa preview/confirm; past allocation/check-in kể cả unreported giữ nguyên; future unchecked kể cả pinned chỉ bỏ qua confirmed Apply; thiếu Apply an toàn fail closed; stale active revision và rollback archive+Apply. W8/W9: summary asOf/snapshot/ledger ổn định. Không dùng T06 Task-only thay cho gate này. |

Lệnh dự kiến từ `BE/EduMate/EduMate`: `.\gradlew.bat --no-daemon clean check bootJar` với DB kiểm thử cô lập đã được xác minh. Lệnh từ `FE`: `npm.cmd run type-check`, `npm.cmd test -- --maxWorkers=2`, `npm.cmd run build`. Chỉ thêm focused command theo tên test thật khi implementation tồn tại. Nếu checkout lock hoặc dùng bản sao, ghi rõ thất bại gốc và chứng minh source equivalence; không thay thế lặng lẽ. CI phải kiểm riêng trên commit thực, không suy ra từ local.

## Test Report

**NOT RUN:** T01–T10 và mọi lệnh build/test/migration/browser nêu trên; lượt này chỉ lập plan. Link/path/static inspection không chứng minh ứng dụng PASS. Chưa có test count hoặc runtime acceptance W4.

Khi có kết quả triển khai, dev-note W4 sẽ sở hữu report thực: exact command, cwd, commit/working-tree, DB isolation, PASS/FAIL/NOT RUN từng scenario, run ID/artifacts, defect và milestone còn thiếu. Plan chỉ giữ intent và dẫn link khi note đó thực sự tồn tại.
