# W7 · Minor ADR

[Chỉ mục](../W7-manual-edit.md) · [Quyết định đang mở](../../dev-plan/W7-manual-edit/minor-adr.md)

## Quyết định tại baseline trước Final Remediation

- **W7-01 · APPROVED 2026-12-23.** Owner phản hồi “approved” sau khi điều phối viên trình bày W7-01 và W8-01/02/03. Có thể sửa phiên đã kết thúc chưa ghi nhận trong Active tuần hiện tại. Giữ logical ID khi dời, giữ revision cũ làm bằng chứng D-09, và yêu cầu lưu bỏ ghim trước khi dời, đổi công việc hoặc xóa. Có thể sửa phiên vừa đủ điều kiện thành khoảng đã kết thúc hoặc tương lai trong cùng tuần. Phiên mới, hoặc phiên tương lai đổi giờ, phải có giờ bắt đầu tương lai. W8 so với allocation có hiệu lực lúc bắt đầu để chặn check-in sai snapshot.
- **W7-02 · OPEN.** Dùng If-Match là revision ID trên ba endpoint mới theo API contract. POST và lần gửi xác nhận cần key. PATCH và DELETE thường nhận key nếu client gửi. Giao diện luôn truyền key. Lựa chọn yêu cầu key cho PATCH và DELETE vẫn mở.
- **W7-03 · OPEN.** BR-PLAN-007 cho ngoại lệ nghỉ ngắn thủ công. W7 báo cảnh báo theo quy tắc này, giới hạn xác nhận ở trùng giờ bận và giữ các vi phạm cứng.
- **Khám phá lịch sử · quyết định kỹ thuật.** Thêm GET paged trên collection revisions của plan để người dùng tìm revision có quyền xem. Màn lịch sử dùng GET revision hiện có để mở snapshot.

## F05 · Đối chiếu quyết định còn mở (2026-12-23)

**W7-02 · OPEN.** [Controller](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/controller/ManualSessionController.java), [service](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ManualSessionService.java), [receipt](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningCommandService.java), [FE](../../../../FE/src/services/manualSessionApi.ts), [API contract](../../../approved-application-docs/system-design/04-api-contract.md) và [AC](acceptance-criteria.md). POST và xác nhận busy yêu cầu key; PATCH/DELETE thông thường có thể thiếu key, nhưng FE gửi key cho cả ba. Receipt khớp owner, operation, key và hash toàn bộ command gồm payload, đường dẫn và If-Match. Retry y hệt sau mất response trả kết quả đã lưu trước khi kiểm pointer; cùng key với command khác trả IDEMPOTENCY_CONFLICT. Không key thì không có receipt để khôi phục. If-Match bắt buộc; thay If-Match cùng key làm hash khác. Đề xuất chờ owner: bắt buộc key cho cả ba phương thức; sau khi duyệt cần sửa backend và kiểm thử retry, payload khác và If-Match. Giữ key tùy chọn tương thích client cũ nhưng không bảo đảm khôi phục PATCH/DELETE mất phản hồi.

**W7-03 · OPEN.** [Validator](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ManualSessionValidation.java), [engine](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningEngine.java) và [publisher](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ManualRevisionPublisher.java): khoảng nghỉ dưới 15 phút tạo warning; trùng busy yêu cầu xác nhận fingerprint và ghi audit; validator tiếp tục chặn vi phạm cứng. Đề xuất giữ hành vi này, không cho xác nhận bỏ qua deadline hoặc cap; nới thêm cần quyết định quy tắc và thay validator. Chưa có phê duyệt mới.

## Final Remediation · owner duyệt 2026-12-23

Owner chọn F03 Option B và duyệt W7-02/W7-03. [Minor ADR của plan](../../dev-plan/W7-manual-edit/minor-adr.md) lưu quyết định và các phương án trước đó. Khi dời phiên đã kết thúc chưa check-in sang tương lai, allocation thay thế dùng ID mới và lịch sử phiên gốc còn nguyên. API áp dụng bắt buộc key cho cả ba phương thức. Cơ chế cảnh báo nghỉ ngắn, xác nhận busy và audit tiếp tục dùng policy hiện có.
