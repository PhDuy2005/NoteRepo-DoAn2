# W8 · AC

[Chỉ mục](../W8-progress.md) · [AC gốc](../../dev-plan/W8-progress/acceptance-criteria.md)

| AC | Trạng thái |
|---|---|
| AC1 | PASS. MySQL kiểm actual/credit/remaining, cap, partial estimate chỉ tham khảo và tự hoàn tất. QA kiểm HTTP ba outcome 90 → 60 → 48 → 48 và từ chối sửa estimate thông thường sau credit. [Kiểm backend](test-plan-report.md#backend-sau-quyết-định-w8-010203) · [Log độc lập](../../../../.tmp/w78-qa/w8-accounting.log) |
| AC2 | PASS. Kiểm mã lỗi quyền owner, phiên tương lai, revision cũ, ngưỡng phút, đúng lúc bắt đầu và ghi sau chốt. [Kiểm backend](test-plan-report.md#backend-sau-quyết-định-w8-010203) · [Biên HTTP](../../../../.tmp/w78-qa/w8-boundaries.log) · [Chốt](../../../../.tmp/w78-qa/w8-finalization.log) |
| AC3 | PASS. Replay trả bản gốc, khác payload cùng key lỗi và giả lập lỗi ghi receipt rollback các cập nhật. Gửi hai lệnh ghi cùng logical ID có đúng một ledger và một credit. [Kiểm backend](test-plan-report.md#backend-sau-quyết-định-w8-010203) · [Ghi đồng thời](../../../../.tmp/w78-qa/w8-concurrent.log) |
| AC4 | PASS. Có kiểm MySQL và HTTP cho asOf, tỷ lệ 2/5, early complete chờ hết phiên, partial 12 và không phát sinh MISSED giả. [Kiểm backend](test-plan-report.md#backend-sau-quyết-định-w8-010203) · [HTTP](../../../../.tmp/w78-qa/w8-accounting.log) |
| AC5 | PASS. Archive và Apply qua API giữ allocation đã check-in, ledger, credit và tổng kết D-09 khi loại các phiên tương lai. Kiểm MySQL chốt và đọc lại sau khi đổi revision, cùng kiểm snapshot qua restart backend. [Archive API](../../../../.tmp/w78-qa/w8-archive-final.log) · [Restart](../../../../.tmp/w78-qa/w8-finalization.log) |
| AC6 | PASS. Browser dùng API thật, ghi một chạm, partial và missed. Mất phản hồi sau khi server đã ghi, dùng lại cùng key rồi tải lại lịch, task và tổng kết. [Log trình duyệt](../../../../.tmp/w78-qa/w8-browser.log) |
| AC-X | PASS. Ca upgrade V2 → V10 → V13 → V14 chạy thật, giữ dữ liệu lịch cũ và kiểm ràng buộc ledger/snapshot. Đã kiểm cách ly owner, rollback, kiến trúc repository và bốn thứ tự tranh chấp với Apply và W7 trên MySQL. [Migration XML](../../../../.tmp/w78-qa/release-build/test-results/test/TEST-com.uit.se.doan2.edumate.ProgressMigrationIntegrationTest.xml) · [Race](../../../../.tmp/w78-qa/w78-races.log) |

## F03 · Kiểm tra phân bổ lịch sử

**PASS có phạm vi:** test `PlanningCommandIntegrationTest.rescheduledHistoricalSessionKeepsOriginalProgressAndRejectsCheckIn` xác nhận revision gốc bất biến; phiên dời giữ logical ID, allocation mới không đủ điều kiện check-in tại thời điểm bắt đầu; backend từ chối revision cũ STALE_REVISION và allocation dời PROTECTED_SESSION. Mapping planned và eligible trỏ allocation gốc, ledger không phát sinh và remaining giữ 120 phút; tại thời điểm phiên dời bắt đầu plannedMinutes là 120 và eligibleSessionCount là 2. [Lệnh và kết quả](../W7-manual-edit/test-plan-report.md#f02--kiểm-tra-migration-tích-hợp-2026-12-23).

Hành vi này theo W7-01 đã duyệt: giữ identity và tránh check-in hồi tố sai. Nếu muốn cho phép check-in lần dời thì cần owner quyết định thay đổi semantics: tạo logical ID mới giữ sự kiện tách biệt nhưng thay đổi identity và mẫu số; giữ ID nhưng thay quy tắc chọn allocation cần giải quyết lịch sử và chống ghi credit hai lần. Kết quả trên phản ánh baseline 420399d trước amendment. Owner sau đó chọn Option B ngày 2026-12-23.

## Final Remediation · owner duyệt 2026-12-23

- **F03 · PASS trên MySQL.** Lịch sử giữ nguyên allocation và thời gian gốc, revision Active mới chỉ chứa replacement với ID riêng. Trước startAt, check-in bị từ chối. Tại startAt, check-in ghi đúng allocation thay thế, replay trả receipt gốc và chỉ có một ledger. Remaining 120 → 120 sau dời, 120 → 90 sau check-in và vẫn 90 khi replay.
- **D-09 · PASS trên MySQL.** Fixture có 150 phút kế hoạch trước và sau khi replacement kết thúc. Mẫu số tăng từ 2 lên 3 tại endAt, completed từ 0 lên 1, tỷ lệ 1/3, missed bằng 0. Snapshot trước endAt có ID allocation gốc và ID replacement trong phút kế hoạch, nhưng chỉ allocation gốc trong mẫu số.
- **Phiên tương lai · PASS trên MySQL.** Dời phiên chưa bắt đầu với cùng task giữ logical ID. [Báo cáo chạy](test-plan-report.md#final-remediation--owner-duyệt-2026-12-23).

- **Browser và API thật · PASS cho PATCH và check-in.** PATCH từ browser context tạo revision 117 với logical ID 273. Nút Hoàn thành ghi 201 cho ID đó. Harness chưa xác minh thao tác picker của form dời lịch. [Chi tiết và giới hạn fixture](test-plan-report.md#f03-dời-lịch-và-check-in-qua-api-thật-từ-trình-duyệt).
