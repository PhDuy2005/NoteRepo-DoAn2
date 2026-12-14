# W3 — Root Requirements

[Chỉ mục W3](../W3-courses.md) · [Quyết định W3](minor-adr.md)

| ID | Nguồn và mức thẩm quyền | Phạm vi |
|---|---|---|
| R1 | [FR-TASK-001](../../../approved-application-docs/functional-requirement/course-task-management.md#fr-task-001) đã duyệt, MUST | Hiển thị danh sách môn trong học kỳ, thêm, sửa, xóa. Có tên, mã tùy chọn và màu nhận diện. |
| R2 | [UC-03](../../../approved-application-docs/use-case/use-cases.md#uc-03-manage-courses) đã duyệt | Sinh viên vào danh mục, có thể nhập giảng viên, lưu xong thấy danh sách cập nhật. Khi có task liên kết phải xác nhận trước khi xóa. Môn mới dùng được để liên kết task. |
| R3 | [UC-03 và UN-11](../../../approved-application-docs/use-case/use-cases.md#uc-03-manage-courses), [FR-TASK-002](../../../approved-application-docs/functional-requirement/course-task-management.md#fr-task-002) | Không đặt trọng số cho môn. Mức quan trọng thuộc từng task ở W4. |
| R4 | [Kiến trúc § owner lock](../../../approved-application-docs/system-design/01-system-architecture.md), [API đề xuất](../../../approved-application-docs/system-design/04-api-contract.md), [đánh giá UC-03](../../../approved-application-docs/system-design/07-evaluation-strategy.md) | Tách dữ liệu theo sinh viên, kiểm tra phiên bản đầu vào và quyền ở backend. |
| R5 | [Roadmap W3–W4](../../../approved-application-docs/system-design/06-implementation-roadmap.md), [mô hình miền](../../../approved-application-docs/system-design/02-domain-model.md) | W3 làm phần môn học và xem trước tác động. W4 hoàn tất xử lý task liên kết. Dời thay đổi phiên học, bản nháp và lịch đang dùng đến mốc có các thực thể này. |

UC-03 chỉ yêu cầu sinh viên đã vào ứng dụng. Ràng buộc có hồ sơ xuất phát từ thiết kế khóa W1. FR nói đến học kỳ nhưng mô hình Course chưa có khóa học kỳ. Chủ dự án đã chốt cách xử lý trong [W3-01 đến W3-03](minor-adr.md).
