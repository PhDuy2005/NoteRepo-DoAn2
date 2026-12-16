# W6 · Đề xuất giao diện lập kế hoạch

[Mở mô phỏng cục bộ](wireframe.html) bằng trình duyệt. Chọn tuần, tạo lịch, mở từng buổi xem lý do rồi xác nhận áp dụng. Bộ chọn tình huống phía trên chỉ phục vụ xem mẫu. Thời gian chờ, tuần, số liệu và lỗi đều giả lập.

## Căn cứ đối chiếu ngày 16/12/2026

- [UC-05 và UC-06](../../../approved-application-docs/use-case/use-cases.md#uc-05-generate-weekly-study-plan) quy định tạo, xem phân bổ và xác nhận. [Thiết kế 05](../../../approved-application-docs/system-design/05-agent-architecture.md) mô tả kiểm tra tất định, nguồn lập lịch và phương án dự phòng.
- [Luồng thiết kế](../../../../.agents/skills/ui-design-source-recorder/references/studyflow/planning-flow.md) từ [StudyFlow, MVP Wireframes](https://www.figma.com/design/84aoXZTWzvPkJu7qZerZrq), bản ghi 14/10/2026. Chưa kiểm tra lại Figma trực tiếp.
- Đề xuất tái sử dụng BaseSelect, BaseButton, FeedbackBanner, StateView và StatusBadge như [PlannerView](../../../../FE/src/views/PlannerView.vue), [WeekCalendar](../../../../FE/src/components/domain/WeekCalendar.vue) và [bảng màu](../../../../FE/src/styles/tokens.css). HTML độc lập mô phỏng lịch bảy cột, chuyển thành danh sách ở chiều rộng ≤950 px. Ngưỡng này chỉ dành cho mẫu.

## Trạng thái và dữ liệu đề xuất

| Màn hình tham chiếu | Tình huống trong mẫu | Hành vi dự kiến khi tích hợp |
| --- | --- | --- |
| [15](../../../../.agents/skills/ui-design-source-recorder/references/studyflow/screens/15-generation-config.md) | start, run | Chọn tuần, gửi một yêu cầu, theo dõi theo mã lần tạo. Không gửi lặp khi đang chờ. |
| [03](../../../../.agents/skills/ui-design-source-recorder/references/studyflow/screens/03-planner-review.md) | draft, fallback | Đọc bản nháp W5 theo tuần và phiên bản. Hiển thị nguồn, buổi học, lý do, tổng nhu cầu, khả năng xếp, phần đã xếp và thiếu do máy chủ tính. Đã xếp không có nghĩa đã học. |
| [16](../../../../.agents/skills/ui-design-source-recorder/references/studyflow/screens/16-feedback-states.md) | empty, zero, stale, error | Phân biệt thiếu việc với nháp trống vì hết chỗ. Mẫu ẩn áp dụng nháp trống, cần xác nhận chính sách. Dữ liệu thay đổi hoặc lỗi giữ nguyên lịch hiện hành. |
| [02](../../../../.agents/skills/ui-design-source-recorder/references/studyflow/screens/02-weekly-calendar.md) | active | Chỉ sau xác nhận và kiểm tra lại thành công mới đọc lại lịch đang áp dụng từ W5. Không tự áp dụng khi tạo xong. |

Tên tình huống là khóa nội bộ của mẫu. Không xác lập API, không gọi dịch vụ, không mô phỏng chỉnh sửa hay ghi nhận tiến độ W7. Chưa kiểm chứng trình duyệt, khả năng truy cập hoặc tích hợp.
