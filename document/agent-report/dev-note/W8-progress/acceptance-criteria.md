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
