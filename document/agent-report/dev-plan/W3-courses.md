# W3 — Kế hoạch quản lý môn học

**Ngày lập** 2026-12-15 · **Baseline** `feat/w2-availability@261cc33` · **Trạng thái** Chủ dự án đã duyệt W3-01 đến W3-05 ngày 2026-12-15; bổ sung kế hoạch xử lý finding archive impact ngày 2026-12-15, không sửa yêu cầu sản phẩm đã duyệt · **Kiểm thử** Các kết quả triển khai và kiểm thử thực tế chỉ ghi tại [dev-note W3](../dev-note/W3-courses/test-plan-report.md#test-report); kiểm tra finding hiện chờ owner test.

Theo [roadmap W3](../../approved-application-docs/system-design/06-implementation-roadmap.md), sinh viên quản lý danh mục riêng tại `/courses`, gồm xem, thêm, sửa, chọn màu và xóa có xem trước tác động. W3 dựa vào hồ sơ W1. W2 cung cấp tiền lệ xử lý lệnh và đã dùng V4 trên nhánh đang khảo sát. [W1](../dev-note/W1-student-profile.md) và [W2](../dev-note/W2-availability.md) còn chờ nghiệm thu theo ghi nhận gần nhất.

## Chỉ mục

1. [Root Requirements](W3-courses/requirements.md) đối chiếu UC-03 và FR-TASK-001.
2. [Detail Design](W3-courses/detail-design.md) mô tả V5, API, giao dịch và Vue.
3. [Evidence](W3-courses/evidence.md) ghi nhận hiện trạng và phần thiếu.
4. [Acceptance Criteria](W3-courses/acceptance-criteria.md) phân biệt nghiệm thu W3 và tích hợp sau W3.
5. [Test Plan và Test Report](W3-courses/test-plan-report.md) liệt kê T01–08 và bằng chứng cần thu.
6. [Minor ADR](W3-courses/minor-adr.md) ghi năm quyết định đã duyệt và D-13 còn mở.

## Thứ tự triển khai đề xuất

1. Áp dụng [W3-01 đến W3-05](W3-courses/minor-adr.md). Đối chiếu migration trên nhánh đích trước khi cấp số V5.
2. Viết migration và repository, kiểm tra cách ly dữ liệu bằng MySQL. Thống nhất DTO và lỗi để FE nối API.
3. Hoàn thiện lệnh ghi, xem trước và xác nhận. Tích hợp `/courses` và kiểm tra hồi quy các màn hình đang dùng dữ liệu giả.
4. Kiểm tra hai tài khoản, hai tab và tải lại. Bàn giao khóa ngoại và luồng xác nhận cho W4. Giữ nghiệm thu liên kết mở đến khi có dữ liệu thật.

Việc duyệt plan chỉ áp dụng cho phạm vi triển khai. Chỉ các quyết định được đánh dấu duyệt mới có hiệu lực; D-09 đã được owner phê duyệt ngày 2026-12-15. Implementation/acceptance vẫn pending theo cổng W4/W5/W6/W8/W9 trong [quyết định chi tiết](../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md). Finding bổ sung hợp đồng provider; W4 trở đi bắt buộc hoàn tất tích hợp thực theo [handoff](W3-courses/detail-design.md#hợp-đồng-tích-hợp-archive-impact-và-cổng-w4).

Tiến độ triển khai và bằng chứng nghiệm thu nằm trong [dev-note W3](../dev-note/W3-courses.md).
