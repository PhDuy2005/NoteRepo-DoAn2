# W2 — Kế hoạch quản lý lịch bận và tính thời gian rảnh

**Ngày lập** 2026-12-14 · **Baseline** `main@cc2360b` · **Trạng thái kế hoạch** Đã chốt W2-01 đến W2-04 · **Kết quả triển khai** Xem dev-note W2

Kết quả triển khai và QA hiện hành được ghi riêng trong [dev-note W2](../dev-note/W2-availability.md); kế hoạch dưới đây giữ vai trò scope và test plan.

Theo [roadmap W2](../../approved-application-docs/system-design/06-implementation-roadmap.md), sinh viên đã có hồ sơ sẽ quản lý khung bận lặp hằng tuần hoặc theo ngày tại `/availability`, xử lý cảnh báo trùng và xem các khoảng rảnh cùng tổng giờ rảnh tuần. W2 cung cấp dữ liệu cho W5. Sinh lịch, sửa phiên học và tái lập lịch nằm ngoài phạm vi.

## Chỉ mục

1. [Root Requirements](W2-availability/requirements.md) — UC-02, FR-SCHEDULE-001/002/003 và ranh giới với lịch học.
2. [Detail Design](W2-availability/detail-design.md) — V4, API, giao dịch, tính khoảng rảnh và tích hợp Vue.
3. [Evidence](W2-availability/evidence.md) — code W1 có thể dùng lại và các phần còn thiếu.
4. [Acceptance Criteria](W2-availability/acceptance-criteria.md) — AC01–09, phân biệt MUST, SHOULD và điều kiện tích hợp.
5. [Test Plan và Test Report](W2-availability/test-plan-report.md) — T01–08 và bằng chứng cần thu.
6. [Minor ADR](W2-availability/minor-adr.md) — quyết định ngày 2026-12-14 và chính sách lưu dữ liệu còn mở.

## Thứ tự triển khai đề xuất

| Bước | Đầu ra và điều kiện chuyển bước | Đối chiếu |
|---|---|---|
| 1. Chốt đầu vào | Mở rộng hồ sơ W1 với giờ ngủ mặc định 23:00–07:00, cho phép chỉnh giờ đi ngủ đến 24:00 và yêu cầu ngủ ít nhất 6 tiếng. Chốt số migration với W3. | [Evidence](W2-availability/evidence.md), [W2-01 đến W2-04](W2-availability/minor-adr.md) |
| 2. Tính lịch rảnh | Hàm tính độc lập với DB và UI, kiểm tra biên ngày, tuần, khoảng kề và trùng. | [T01–02](W2-availability/test-plan-report.md) |
| 3. Lưu và truy xuất | V4, repository, API đọc/ghi, xác nhận và audit nguyên tử. Kiểm tra phân quyền, replay và cạnh tranh với W1 trên MySQL. | [T03–06, T08](W2-availability/test-plan-report.md) |
| 4. Tích hợp lịch tuần | Nối giao diện với API, kiểm tra hai tài khoản, nhiều tab, tải lại và hồi quy mock. Đối chiếu tổng giờ với dữ liệu đầu vào trước khi bàn giao cho W5. | [T07–08](W2-availability/test-plan-report.md), [AC01–09](W2-availability/acceptance-criteria.md) |

## Phạm vi phê duyệt

[Dev-note W1](../dev-note/W1-student-profile.md) vẫn ghi nhận nghiệm thu W1 đang chờ. Chủ dự án đã xác nhận [bốn quyết định W2](W2-availability/minor-adr.md) ngày 2026-12-14. Tài liệu yêu cầu ứng dụng giữ nguyên. Giữ thao tác nhanh theo ngày/buổi trong phạm vi dự kiến trừ khi chủ dự án đồng ý hoãn. Trước khi triển khai công khai cần chốt chính sách lưu dữ liệu theo [D-13](../../approved-application-docs/system-design/08-decision-register.md).
