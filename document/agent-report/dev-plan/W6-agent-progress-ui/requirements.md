# Theo dõi agent tạo lịch · Root Requirements

[Chỉ mục](../W6-agent-progress-ui.md)

## Mục tiêu

Yêu cầu owner ngày 2026-12-22 là cho người dùng biết agent đang làm tới bước nào. Tại [route /planner](../../../../FE/src/router/index.ts), sinh viên cần đọc được ngay việc đang diễn ra, các bước đã xong, việc tiếp theo và lúc cần họ quyết định.

| ID | Căn cứ | Phạm vi |
|---|---|---|
| R1 | Yêu cầu trên và [UC-06](../../../approved-application-docs/use-case/use-cases.md) | Theo [UI-01–03](minor-adr.md), theo dõi lượt tạo lịch theo tuần trong hộp thoại có thể đóng, mở lại. Hiển thị hành động có bằng chứng, kể cả khi hệ thống chuyển sang phương án dự phòng. |
| R2 | [W6-07](../W6-generation/implementation-contract.md), [API](../../../approved-application-docs/system-design/04-api-contract.md) | Giữ SSE, khôi phục đúng lượt khi tải lại và tương thích client cũ. |
| R3 | [Kiến trúc](../../../approved-application-docs/system-design/01-system-architecture.md), [thiết kế agent](../../../approved-application-docs/system-design/05-agent-architecture.md) | Cách ly tài khoản, giữ lịch đang dùng, chỉ áp dụng sau xác nhận. Chỉ công bố sự kiện nghiệp vụ an toàn. |
| R4 | [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) | Giới hạn ở Generate W6. W7 sửa lịch, W8 thống kê học tập và W9 replan có vòng đời riêng. |

Đây là đề xuất mở rộng UI và hợp đồng W6. Không thay đổi thuật toán xếp lịch, giới hạn lượt gọi, lựa chọn provider, màn hình cấu hình, chính sách lưu trace hoặc thêm quyền hủy run.
