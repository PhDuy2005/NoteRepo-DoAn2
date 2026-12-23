# W8 · Test Plan / Report

[Chỉ mục](../W8-progress.md)

## Test Plan

Theo [chiến lược kiểm thử](../../../approved-application-docs/system-design/07-evaluation-strategy.md), chuẩn bị MySQL riêng, hai sinh viên, hai tuần liền nhau, clock cố định, active và draft chung base. Dùng API thật và so dữ liệu trước/sau bằng fixture độc lập.

- T1 → AC1 (unit và MySQL). Task còn 90, ba phiên 30 phút lần lượt completed, partial 12, missed cho remaining 60 → 48 → 48. Kiểm riêng remaining 10, actual 30 cho credit 10 theo W8-02. Lưu trước/sau và kiểm estimate patch.
- T2 → AC2 (integration). Phiên 60 phút thử partial 0/1/59/60, chỉ nhận 1 và 59. Chặn draft, tương lai một giây, nhận đúng startAt, thử actual mâu thuẫn và báo cáo sau chốt.
- T3 → AC3 (integration). Gửi đồng thời hai key cùng phiên, đổi outcome, dùng lại key khác payload và retry sau đổi revision. Một ledger, một credit, một lần tăng version. Gây lỗi ghi receipt và xác nhận task, ledger cùng rollback.
- T4 → AC4 (integration). Hai completed, một missed đã kết thúc và hai tương lai cho 2/3. Thêm partial 12 phút và một chưa báo cáo cho 2/5, không sinh missed giả. Chỉ có completed sớm cho null rồi 1/1 đúng endAt.
- T5 → AC5 (integration). Dời hoặc bỏ trước start, sao chép sau start, archive rồi đổi active. Đối chiếu ID với timeline độc lập, không đếm đôi. Chốt và đọc lại sau restart, snapshot và ledgerVersion giữ nguyên.
- T6 → AC6 (trình duyệt và API). Kiểm một chạm, nhập phút, lý do, gợi ý, trạng thái task và tổng kết sau reload. Mô phỏng mất phản hồi, retry cùng key, không giảm effort lần hai.
- TX → AC-X. Nâng V2 có user và V10 có lịch lên latest. Kiểm FK, lịch sử và dữ liệu cũ. Đổi owner trên từng ID qua API và service, kỳ vọng 404. Thiếu If-Match trả 428, revision cũ trả 409. Review repository interface và transaction boundary.
- TX → AC-X. Dùng hai kết nối và barrier cho check-in đối đầu Apply hoặc sửa active ở biên startAt. Nếu check-in thắng, draft stale và phiên được bảo vệ. Nếu revision đổi trước, lệnh mới trên revision cũ bị từ chối. Kiểm cả hai thứ tự, không có ledger mồ côi hoặc credit lặp.

- T1/T3/T4/T5 bổ sung theo F03 Option B. Đối chiếu immutable history, ID và allocation thực hiện, mẫu số và phút kế hoạch trước và sau endAt của phiên thay thế, remaining sau dời và sau check-in. Kiểm replay một credit và một ledger, không tạo MISSED cho phiên gốc.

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

[Test Report thực tế](../../dev-note/W8-progress/test-plan-report.md#test-report)
