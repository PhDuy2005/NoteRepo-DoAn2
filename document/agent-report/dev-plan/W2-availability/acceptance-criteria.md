# W2 — Acceptance Criteria

[Chỉ mục](../W2-availability.md) · [Kịch bản kiểm thử](test-plan-report.md) · [Quyết định](minor-adr.md)

Các AC dưới đây dùng để nghiệm thu sau triển khai. Áp dụng [các quyết định W2 đã chốt](minor-adr.md) trong phạm vi UC-02.

## Hành vi người dùng

| ID | Điều kiện đạt | Nguồn |
|---|---|---|
| AC01 | Sinh viên có hồ sơ xem lưới tuần, thêm, sửa, xóa khung có tên, thứ/ngày, giờ bắt đầu, giờ kết thúc và lựa chọn lặp. Sau mỗi lần lưu thành công, lưới, khoảng rảnh và tổng giờ tuần khớp nhau cả khi tải lại. Khung lặp xuất hiện đúng thứ qua các tuần, khung không lặp chỉ hiện đúng ngày. | [UC-02](../../../approved-application-docs/use-case/use-cases.md), [FR-SCHEDULE-001/002 · MUST](../../../approved-application-docs/functional-requirement/schedule-availability.md) |
| AC02 | Từ chối giờ kết thúc bằng hoặc trước giờ bắt đầu. Theo thiết kế, từ chối tên trống, sai thứ/ngày, sai kiểu lặp hoặc phút ngoài miền. Không lưu một khung xuyên đêm. Đầu ngày 0 và cuối ngày 1440 biểu diễn được, kể cả cả ngày. | [FR-SCHEDULE-001](../../../approved-application-docs/functional-requirement/schedule-availability.md), [BusyBlock](../../../approved-application-docs/system-design/02-domain-model.md), [DB](../../../approved-application-docs/system-design/03-database-design.md) |
| AC03 | Lấy phần bù của hợp các khung bận còn hiệu lực và giờ ngủ trong từng ngày. Khoảng rảnh có độ dài dương, không giao nhau, tổng phút bằng tổng độ dài các khoảng. Hai đầu mút tiếp giáp hợp lệ. Hiển thị tổng giờ rảnh thực, tách riêng giới hạn học. Múi giờ và giờ ngủ theo W2-01. | [FR-SCHEDULE-002](../../../approved-application-docs/functional-requirement/schedule-availability.md), [Domain](../../../approved-application-docs/system-design/02-domain-model.md), [API slots](../../../approved-application-docs/system-design/04-api-contract.md) |
| AC04 | Khi thêm hoặc sửa gây trùng, hiển thị khoảng trùng và cho phép sửa lại, hủy hoặc xác nhận rõ ràng. Chưa xác nhận thì chưa thay đổi lịch. Theo W2-02, sau xác nhận giữ hai khung và chỉ trừ phần giao một lần. Không so khung đang sửa với chính nó. | [UC-02 bước 5a](../../../approved-application-docs/use-case/use-cases.md), [W2](../../../approved-application-docs/system-design/06-implementation-roadmap.md) |
| AC05 | Có thao tác nhanh đánh dấu bận cả ngày hoặc một buổi cụ thể trong tuần hiện tại, không sửa mẫu tuần. Nếu hoãn, cần ghi quyết định của owner. Vẫn kiểm tra lựa chọn không lặp ở AC01. | [FR-SCHEDULE-003 · SHOULD](../../../approved-application-docs/functional-requirement/schedule-availability.md), [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) |

## Điều kiện tích hợp đề xuất

| ID | Điều kiện đạt | Nguồn |
|---|---|---|
| AC06 | Chỉ đọc/ghi theo chủ sở hữu đã xác thực, kể cả khi đọc lại kết quả lệnh cũ. Chưa có hồ sơ thì hướng dẫn tạo hồ sơ. Đổi tài khoản hoặc tuần trong lúc đang tải không hiển thị dữ liệu cũ. | [UC-02](../../../approved-application-docs/use-case/use-cases.md), [API](../../../approved-application-docs/system-design/04-api-contract.md), [Baseline](evidence.md) |
| AC07 | Khóa hồ sơ trước khi kiểm tra xung đột và ghi. Mỗi thay đổi thành công tăng inputVersion đúng một lần. Yêu cầu lỗi, phiên bản cũ hoặc phát lại không gây ghi lặp. Xác nhận phải khớp nội dung và tập xung đột hiện tại. Ghi khung, audit xác nhận, version và receipt áp dụng trong cùng giao dịch. Audit giữ nguyên ảnh chụp ban đầu qua sửa/xóa. Hợp đồng cụ thể theo W2-02/03/04. | [Kiến trúc](../../../approved-application-docs/system-design/01-system-architecture.md), [API](../../../approved-application-docs/system-design/04-api-contract.md), [DB](../../../approved-application-docs/system-design/03-database-design.md) |
| AC08 | V4 chạy được từ DB mới và V3 có dữ liệu, không làm mất hồ sơ hoặc receipt cũ, không tham chiếu bảng tương lai. Slot được tính khi đọc. Mọi truy vấn runtime kể cả khóa và receipt nằm trên repository interface. Vi phạm giữ nghiệm thu ở trạng thái chờ sửa và review. | [DB](../../../approved-application-docs/system-design/03-database-design.md), [Domain](../../../approved-application-docs/system-design/02-domain-model.md), [AGENTS.md](../../../../AGENTS.md) |
| AC09 | Hồ sơ cũ và mới mặc định ngủ 23:00–07:00. Sinh viên chỉnh được hai mốc, kể cả đi ngủ lúc 24:00 và ngủ đúng 6 tiếng. Từ chối đi ngủ sau 24:00 hoặc ngủ dưới 6 tiếng. Lưu hợp lệ tăng version một lần, giữ thiết lập sau đăng nhập lại và cập nhật giờ rảnh. Lỗi không đổi hồ sơ, version hay lịch. | [W2-01](minor-adr.md), [Thiết kế hồ sơ](detail-design.md) |
