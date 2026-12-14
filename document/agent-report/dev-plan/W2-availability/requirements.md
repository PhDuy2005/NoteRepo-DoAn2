# W2 — Root Requirements

[Chỉ mục W2](../W2-availability.md) · [Quyết định W2](minor-adr.md)

## Yêu cầu đã duyệt

Theo [UN-01 và UC-02](../../../approved-application-docs/requirements_analysis.md), sinh viên cần biết thời gian rảnh thực tế để lập kế hoạch. Đầu ra W2 là các khoảng rảnh và tổng thời gian rảnh trong tuần của chính sinh viên.

| Nguồn | Hành vi cần hỗ trợ |
|---|---|
| [UC-02 — Manage Availability](../../../approved-application-docs/use-case/use-cases.md#uc-02-manage-availability) | Sinh viên đã có hồ sơ mở lưới thời gian tuần, nhập tên hoạt động, ngày, giờ bắt đầu, giờ kết thúc và chọn có lặp hằng tuần hay không. Khi lưu thành công, cập nhật lưới và tính lại các khoảng rảnh. |
| [UC-02, luồng 5a](../../../approved-application-docs/use-case/use-cases.md#uc-02-manage-availability) | Khi trùng khung bận đã có, cảnh báo để sinh viên xác nhận ghi đè hoặc quay lại sửa. Nguồn chưa nêu cách xử lý bản ghi cũ sau xác nhận. |
| [FR-SCHEDULE-001](../../../approved-application-docs/functional-requirement/schedule-availability.md#fr-schedule-001) · MUST | Cho phép tạo, sửa, xóa khung bận cố định theo thứ trong tuần. Giờ kết thúc phải lớn hơn giờ bắt đầu. |
| [FR-SCHEDULE-002](../../../approved-application-docs/functional-requirement/schedule-availability.md#fr-schedule-002) · MUST | Tự động trừ các khung bận và giờ ngủ/nghỉ mặc định khỏi thời gian trong ngày. Khoảng rảnh không giao với khung bận. Giao diện hiển thị trực quan tổng số giờ rảnh tuần. |
| [FR-SCHEDULE-003](../../../approved-application-docs/functional-requirement/schedule-availability.md#fr-schedule-003) · SHOULD | Đánh dấu nhanh một ngày hoặc một buổi bận đột xuất, gồm trường hợp chọn ngày trong tuần hiện tại, giữ nguyên mẫu lặp hằng tuần. |

**Phân biệt phạm vi.** Chọn không lặp là một nhánh nhập liệu của UC-02. Tiện ích đánh dấu nhanh cả ngày hoặc buổi thuộc FR-SCHEDULE-003. Nếu hoãn tiện ích này, W2 vẫn phải hỗ trợ khung bận một lần.

## Định hướng triển khai và ranh giới

[System Design v0.1](../../../approved-application-docs/system-design/00-SYSTEM-DESIGN.md) có trạng thái **PROPOSED**. Các điểm dưới đây là cơ sở lập kế hoạch, áp dụng theo các quyết định W2 bên dưới.

- [Roadmap W2](../../../approved-application-docs/system-design/06-implementation-roadmap.md) dựa vào W1 và D-02/05/10. Phạm vi đề xuất gồm migration V4, lưu lịch bận, xử lý lặp, ghi audit khi xác nhận trùng, tính khoảng rảnh và giao diện lịch tuần.
- [Domain model](../../../approved-application-docs/system-design/02-domain-model.md) đề xuất giữ các khung bận sau xác nhận, lấy hợp để tránh trừ hai lần và tính khoảng rảnh khi đọc. Chủ dự án chọn cách này theo [W2-02](minor-adr.md).
- Theo [W2-01 ngày 2026-12-14](minor-adr.md), mặc định ngủ 23:00–07:00. Sinh viên được chỉnh giờ đi ngủ và thức dậy, đi ngủ muộn nhất 24:00 và ngủ ít nhất 6 tiếng. Dùng thiết lập riêng của sinh viên khi tính giờ rảnh.
- [BR-PLAN-001](../../../approved-application-docs/business-rule/scheduling-rules.md#br-plan-001) và [BR-USER-003](../../../approved-application-docs/business-rule/user-control-rules.md#br-user-003) chi phối **phiên học giao với lịch bận**. Xác nhận hai khung bận trùng nhau trong W2 không cấp quyền xếp phiên học vào đó. Validator, sinh lịch, chỉnh phiên thủ công và tái lập lịch lần lượt thuộc W5, W6, W7 và W9 theo roadmap.
- [NFR-USAB-02](../../../approved-application-docs/requirements_analysis.md#nfr-usab-02-usability--trực-quan-hóa-lịch) yêu cầu lịch kế hoạch tuần phân biệt giờ học trên lớp, đi làm và phiên tự học bằng màu. Trường `kind` trong [API đề xuất](../../../approved-application-docs/system-design/04-api-contract.md) chỉ mô tả kiểu lặp. Cần thống nhất nguồn phân loại hoạt động khi tích hợp lịch kế hoạch. Riêng lưới W2 chưa đủ để nghiệm thu NFR này.
