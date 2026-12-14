# W1 — Kế hoạch triển khai hồ sơ sinh viên

**Ngày lập/cập nhật:** 2026-12-14 · **Baseline đã đối chiếu:** `main@5ad1e37` · **Trạng thái:** Kế hoạch W1 được người dùng duyệt; implementation chưa được user chấp nhận. Đây không phải sửa đổi yêu cầu ứng dụng đã duyệt.

## Chỉ mục W1

- [Root Requirements](W1-student-profile/requirements.md) — phạm vi và nguồn yêu cầu đã duyệt.
- [DD — Detail Design](W1-student-profile/detail-design.md) — hợp đồng triển khai W1 và ranh giới các quyết định liên quan.
- [Evidence](W1-student-profile/evidence.md) — baseline code/config đã đối chiếu và giới hạn bằng chứng.
- [AC — Acceptance Criteria](W1-student-profile/acceptance-criteria.md) — điều kiện nghiệm thu triển khai.
- [Test Plan/Report](W1-student-profile/test-plan-report.md) — kế hoạch kiểm thử; kết quả thực tế được ghi duy nhất trong [W1 dev-note](../dev-note/W1-student-profile.md).
- [Minor ADR](W1-student-profile/minor-adr.md) — quyết định nhỏ, đề xuất và lý do để giữ truy vết.

## Mục tiêu và phạm vi triển khai

Sinh viên đăng nhập, mở `/profile`, tạo hoặc sửa hồ sơ học tập và tùy chọn lập lịch. Sau tải lại trang hoặc đăng nhập lại, dữ liệu được đọc từ MySQL. Mỗi tài khoản có tối đa một hồ sơ. Khi hai tab sửa cùng phiên bản, lần lưu sau nhận xung đột để người dùng xem lại dữ liệu.

W1 bao gồm migration V3, khóa/version theo chủ sở hữu, API tạo/đọc/cập nhật hồ sơ và tích hợp màn hình hiện tại theo roadmap. Availability thuộc W2, môn học thuộc W3, sinh lịch thuộc W6. Chi tiết yêu cầu, thiết kế, tiêu chí và kiểm thử nằm trong các tài liệu con ở trên.

## Trạng thái và ranh giới phê duyệt

- Người dùng đã duyệt kế hoạch triển khai W1 ngày 2026-12-14.
- Nguồn yêu cầu ứng dụng vẫn là UC-01 và FR-PROFILE-001/002; các đề xuất trong DD/Minor ADR không tự trở thành yêu cầu đã duyệt.
- Các quyết định hợp đồng hiện hành được ghi là lựa chọn triển khai riêng cho W1, không tự nâng thành quyết định sản phẩm toàn cục.
- User acceptance implementation: **PENDING**. Quy tắc repository interfaces cho mọi database query là yêu cầu bắt buộc. Xem [W1 dev-note](../dev-note/W1-student-profile.md) để biết findings implementation và trạng thái kiểm chứng; plan không lặp lại kết quả.
