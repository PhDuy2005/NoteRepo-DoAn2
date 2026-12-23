# W7 · Test Plan / Report

[Chỉ mục](../W7-manual-edit.md)

## Test Plan

Theo [chiến lược kiểm thử](../../../approved-application-docs/system-design/07-evaluation-strategy.md), chuẩn bị MySQL riêng, hai sinh viên, hai tuần liền nhau, clock cố định, active và draft chung base. Dùng API thật và so dữ liệu trước/sau bằng fixture độc lập.

- T1 → AC1 (unit và MySQL). Tạo, dời, đổi task, ghim, bỏ ghim rồi xóa trên từng loại. So snapshot cũ, ID và remaining sau từng bước. Draft chỉ đổi pointer nháp, Apply mới kích hoạt. Active tăng version đúng một lần và làm draft trước đó stale.
- T2 → AC2 (integration). Thử 29/30/180/181 phút, đúng hạn và muộn một phút, chạm biên và chồng một phút, nghỉ 14/15, vượt cap hoặc reservation một phút, task đã xong và đổi tuần. Xác nhận busy không được bỏ qua lỗi cứng.
- T3 → AC3 (integration). Trùng hai block, hủy, gửi cờ thiếu fingerprint, đổi block trước xác nhận, xác nhận hợp lệ rồi replay. Chỉ lần hợp lệ có đúng một audit. Apply bản sao nguyên vẹn thành công, thay giờ hoặc nguồn phải kiểm lại.
- T4 → AC4 (integration). Hai tab cùng sửa một revision, chỉ một thắng. Gây lỗi sau insert audit phải rollback cả pointer, version và receipt. Kiểm phiên đang học, đã báo cáo và quá khứ theo W7-01.
- T5 → AC5 (trình duyệt và API). Thao tác bằng bàn phím trên lịch và review, kiểm thông báo tiếng Việt, giữ form sau 409, tải lại đúng lịch. Generate không dịch ghim, ghim tương lai bất hợp lệ chặn đề xuất và giữ active.
- TX → AC-X. Nâng V2 có user và V10 có lịch lên latest. Kiểm FK, lịch sử và dữ liệu cũ. Đổi owner trên từng ID qua API và service, kỳ vọng 404. Thiếu If-Match trả 428, revision cũ trả 409. Review repository interface và transaction boundary.
- TX → AC-X. Dùng hai kết nối và barrier cho check-in đối đầu Apply hoặc sửa active ở biên startAt. Nếu check-in thắng, draft stale và phiên được bảo vệ. Nếu revision đổi trước, lệnh mới trên revision cũ bị từ chối. Kiểm cả hai thứ tự, không có ledger mồ côi hoặc credit lặp.

- T1/T4 bổ sung theo F03 Option B và W7-02. Kiểm phiên dời từ quá khứ có ID mới và bất biến lịch sử, move tương lai giữ ID, key thiếu/sai bị từ chối trên cả ba route, replay sau commit, xung đột key, cạnh tranh và rollback receipt. Kiểm check-in phiên thay thế trên trình duyệt thật cùng [W8](../W8-progress/test-plan-report.md).

Lệnh dự kiến từ root trên môi trường test tách biệt, chạy từng lệnh và lưu log riêng.

```powershell
Push-Location BE/EduMate/EduMate
.\gradlew.bat test --rerun-tasks
Pop-Location
Push-Location FE
npm.cmd run type-check
npm.cmd run test
npm.cmd run build
Pop-Location
```

Đối chiếu XML để xác nhận suite MySQL thực sự chạy. Kiểm tra UI riêng trên trình duyệt với mock tắt, lưu request ID, ảnh và revision trước/sau.

## Test Report

Lệnh thực tế, fixture và bằng chứng PASS/FAIL/NOT RUN nằm trong [Test Report W7](../../dev-note/W7-manual-edit/test-plan-report.md#test-report).
