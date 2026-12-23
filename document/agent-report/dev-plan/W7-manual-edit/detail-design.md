# W7 · Detail Design

[Chỉ mục](../W7-manual-edit.md)

## Trình tự đề xuất

Chốt [ADR](minor-adr.md), DTO, migration và interface đọc check-in trước khi tách việc. Đề xuất tích hợp W7 trước W8, cấp số Flyway theo HEAD lúc merge. Theo [kiến trúc](../../../approved-application-docs/system-design/01-system-architecture.md), lấy owner từ principal, khóa profile → course/task theo ID → week → session/check-in. Query chỉ đặt trên repository interface. Service điều phối một transaction, planning đọc qua port, không phụ thuộc ngược progress service. Dùng envelope hiện hành, lỗi tiếng Việt, không tự retry lệnh ghi.

### 7.1 · Hợp đồng và lưu trữ

Theo [API mục Manual session edits](../../../approved-application-docs/system-design/04-api-contract.md), lấy B = `/api/v1/plans/{planId}/revisions/{revisionId}/sessions`. POST B nhận taskId, startAt, endAt, pinned và trả 201. PATCH B/{logicalSessionId} nhận tập con khác rỗng, DELETE cùng đường dẫn trả 200 như PATCH. Trả revision mới và mapping allocation để FE thay đúng lịch. Kiểm If-Match với ID trên URL và con trỏ hiện tại. W7-02 yêu cầu Idempotency-Key và receipt cho cả ba lệnh. Kiểm key bắt buộc trước ghi. Sau khóa owner, tìm replay trước khi kiểm revision hiện hành. Ghi receipt nguyên tử cùng revision và audit.

Mở rộng [manual_override_audit V4](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V4__availability.sql) bằng migration mới. Giữ bản ghi BUSY_BLOCK_OVERLAP và tên cột action/details_json, cho phép SESSION_BUSY_OVERRIDE với FK owner/allocation, kiểm đúng một đích busy_block_id hoặc allocation_id. Audit chỉ thêm mới, liên kết owner, revision, allocation, thời điểm, thao tác, snapshot khoảng xung đột và nguồn xác nhận. Kiểm tra khả năng tái dùng receipt hiện có trước khi thêm bảng. Không sửa V7. Tạo projection trạng thái check-in theo owner và tập logical ID cho cả validator và Apply. Khi tích hợp W8, lỗi đọc phải dừng ghi.

### 7.2 · Tạo revision

1. Sau khóa và replay, đọc lại pointer, base active, input version, task, busy và reservation tuần khác. Chặn draft stale. Kiểm quyền sửa theo W7-01 trước khi thay đổi.
2. Sao chép snapshot. Move cùng task trước khi bắt đầu và pin giữ logical ID. Move phiên đã kết thúc chưa check-in sang tương lai bỏ allocation cũ khỏi bản mới và cấp ID mới theo amendment W7-01. Add cấp ID mới, retask biểu diễn xóa và thêm với ID mới để tách lịch sử task. Remove chỉ bỏ khỏi bản mới. Tạo allocation mới, giữ nguồn của phần không đổi và gắn MANUAL cùng lý do thực cho phần sửa.
3. Kiểm toàn lịch theo giờ profile, trong tuần, khoảng nửa mở, 30–180 phút, kết thúc ≤ deadline, giới hạn ngày, không chồng phiên, task hợp lệ và tổng outstanding gồm tuần khác ≤ remaining. Không tính đôi revision bị thay. Tách kiểm tra khả thi khỏi xếp hạng của AI. Xử lý nghỉ dưới 15 phút theo W7-03.
4. Với trùng bận, trả 409 BUSY_CONFLICT kèm từng khoảng và fingerprint do server tính từ owner, thao tác, version, payload chuẩn hóa và các ID/khoảng bận. Khi xác nhận, gửi lại cùng nội dung với confirmBusyOverlap, fingerprint và key mới. Tính lại dưới khóa. Nếu khác, yêu cầu xem lại. Chỉ mang nguồn audit sang allocation và xung đột y hệt. Apply kiểm lại nguồn, AI không cấp ngoại lệ.
5. Ghi revision, warnings, summary, audit nếu có, pointer và receipt trong một transaction. MANUAL_DRAFT thay draft cũ (đề xuất DISCARDED), giữ base và input version, không đổi active. MANUAL_ACTIVE thay active cũ (SUPERSEDED), ghi appliedAt, tăng input version một lần và làm draft cũ stale. Giữ lịch sử phục vụ W8.

### 7.3 · Lịch và tích hợp

Dùng SessionEditDialog ở lịch Active và màn review Draft, ghi rõ “Lưu bản nháp” hoặc “Cập nhật lịch đang dùng”. Cho thêm từ ô trống, đổi task/giờ, ghim hoặc bỏ ghim và xác nhận xóa. Hiện các giờ bận cùng lựa chọn đổi giờ hoặc xác nhận. Hiển thị kết quả server ngay sau lưu, giữ dữ liệu nhập khi tải lại do 409, không tự xác nhận lại. Kiểm tra Apply W6 với draft đã chỉnh, giữ nguyên ghim và nguồn audit hợp lệ.

### Bàn giao

Chạy [kiểm tra tích hợp](test-plan-report.md) với [W8-progress](../W8-progress.md). Bàn giao cho W9 logical ID, trạng thái bảo vệ, inputVersion và phần việc còn lại sau khi đối chiếu dữ liệu thật.
