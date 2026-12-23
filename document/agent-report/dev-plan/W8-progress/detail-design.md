# W8 · Detail Design

[Chỉ mục](../W8-progress.md)

## Trình tự đề xuất

Chốt [ADR](minor-adr.md), DTO, migration và interface đọc check-in trước khi tách việc. Đề xuất tích hợp W7 trước W8, cấp số Flyway theo HEAD lúc merge. Theo [kiến trúc](../../../approved-application-docs/system-design/01-system-architecture.md), lấy owner từ principal, khóa profile → course/task theo ID → week → session/check-in. Query chỉ đặt trên repository interface. Service điều phối một transaction, planning đọc qua port, không phụ thuộc ngược progress service. Dùng envelope hiện hành, lỗi tiếng Việt, không tự retry lệnh ghi.

### 8.1 · Ledger và hợp đồng

Theo [API mục Check-in and progress](../../../approved-application-docs/system-design/04-api-contract.md), POST `/api/v1/plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId}/check-in` với If-Match và Idempotency-Key trả 201. Nhận outcome, actualMinutes theo loại, note tùy chọn và xử lý ước lượng theo W8-01. Trả bản ghi gốc, remaining trước/sau và version để đồng bộ UI.

Tạo session_check_in theo thiết kế DB, unique riêng logical_session_id và executed_allocation_id, FK ghép khớp owner/plan/logical/allocation. Bổ sung index đích nếu thiếu. Ràng buộc actual ≥ credited ≥ 0, after = before − credited ≥ 0. Đề xuất lưu snapshot tuần theo owner, weekStart, asOf, ledgerVersion với tập allocation đủ điều kiện và tổng số để truy nguyên. Dùng projection đọc theo lô cho lịch, Apply, archive và kiểm tra reservation, thay dữ liệu giả trước nghiệm thu.

### 8.2 · Một lần lưu

1. Xác thực owner, khóa và kiểm replay trước kiểm stale. Cùng key khác nội dung trả IDEMPOTENCY_CONFLICT. Với key mới, nếu cùng logical session đã ghi, đối chiếu lệnh gốc chuẩn hóa và trả bản gốc khi trùng, nếu khác trả CHECK_IN_EXISTS. Không trừ lần hai kể cả khi revision thay đổi.
2. Lệnh mới cần allocation thuộc revision Active hiện hành và startAt ≤ giờ server. Kiểm task và lịch sử theo D-09, không nhận ID allocation tùy ý. Chặn thay đổi tuần đã chốt khi chưa có chính sách restatement.
3. Theo đề xuất D-04, COMPLETED lấy toàn bộ thời lượng, MISSED lấy 0, từ chối actual mâu thuẫn. PARTIALLY_COMPLETED nhận số phút nguyên dương nhỏ hơn thời lượng. credited = min(actual, remainingBefore). Lưu đủ actual, không cộng thêm effort cho missed hoặc chưa báo cáo.
4. Gọi domain method trên AcademicTask, ghi ledger, version tiến độ, tăng inputVersion một lần kể cả missed và ghi receipt cùng transaction. Cập nhật trạng thái task theo W8-02. Draft cũ stale, không sửa ngược revision. Không tính phiên đã check-in lần nữa như một reservation. Đọc lại task và lịch sau commit.

### 8.3 · Tổng kết và giao diện

GET `/api/v1/weeks/{weekStart}/progress` đọc nhất quán theo tuần địa phương và asOf. Từ lịch sử appliedAt, chọn revision có hiệu lực tại startAt của từng allocation (phá hòa bằng revisionNo), loại draft và phiên đã bỏ trước giờ bắt đầu. Dedup logical ID. Chỉ lấy endAt ≤ asOf cho mẫu số D, kể cả chưa báo cáo. N chỉ gồm COMPLETED đủ điều kiện. Trả null khi D = 0. Đọc bản đã chốt theo snapshot và ledger version, không suy ngược từ pointer mới nhất.

Trả plannedMinutes, actualMinutes, completedCount, eligibleSessionCount, completionRate, missedCount, replanSuggested và đề xuất thêm partialActualMinutes. Phạm vi tổng phút theo W8-03. Theo amendment W7-01, sau khi dời phiên đã kết thúc chưa check-in sang tương lai, allocation gốc vẫn là lịch sử D-09. Bản thay thế có ID riêng, cộng vào phút kế hoạch ngay khi Active, vào mẫu số tại endAt và được check-in theo điều kiện thông thường. Ledger và credit quy về allocation thực hiện của bản thay thế, đúng một lần. Trên lịch cho hoàn thành một chạm, mở SessionCheckInDialog cho hai loại còn lại. Khóa nút khi gửi, hiển thị nhãn và màu xám/đỏ khi bỏ lỡ, giữ form nếu lỗi. Góc lịch hiển thị giờ thực tế/kế hoạch và tỷ lệ hoặc “Chưa có phiên kết thúc”. Với partial/missed hiện thông báo chậm và gợi ý “Tái lập kế hoạch”, mô tả rõ khi W9 chưa khả dụng, không tự chạy.

### Bàn giao

Chạy [kiểm tra tích hợp](test-plan-report.md) với [W7-manual-edit](../W7-manual-edit.md). Bàn giao cho W9 logical ID, trạng thái bảo vệ, inputVersion và phần việc còn lại sau khi đối chiếu dữ liệu thật.
