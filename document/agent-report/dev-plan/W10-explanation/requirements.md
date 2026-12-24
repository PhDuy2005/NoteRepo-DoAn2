# Root Requirements · W10

[Index](../W10-explanation.md) · [AC](acceptance-criteria.md)

| ID | Nguồn | Phạm vi kiểm chứng |
| --- | --- | --- |
| R1 | [UC-10](../../../approved-application-docs/use-case/use-cases.md#uc-10-explain-planning-decision) và [FR-EXPLAIN-001](../../../approved-application-docs/functional-requirement/explanation-transparency.md#fr-explain-001) | MUST. Sinh viên chọn phiên trên lịch đã sinh, mở “Tại sao?”, đọc rồi đóng popup. Nêu ít nhất một căn cứ hợp lệ về khoảng cách đến hạn, ưu tiên công việc hoặc buổi học ưa thích. |
| R2 | [NFR-EXPL-01 §11](../../../approved-application-docs/requirements_analysis.md#nfr-expl-01-explainability--tính-dễ-hiểu-của-giải-thích) và [E30](../../../approved-application-docs/system-design/07-evaluation-strategy.md) | Tiếng Việt tự nhiên, dễ hiểu, 1–2 câu, 20–60 từ. Mọi nhận định phải truy được về dữ kiện của phiên bản đang xem, kể cả sau chỉnh tay hay đổi sở thích. |
| R3 | [D-07 và amendment](../../../approved-application-docs/system-design/08-decision-register.md), [kiến trúc agent](../../../approved-application-docs/system-design/05-agent-architecture.md) | Loại trọng số môn dù FR cũ còn liệt kê. Hạn sớm trước, độ quan trọng của task chỉ phân hạng khi cùng hạn, sau đó ID. Sở thích là tiêu chí mềm. Ghi đúng thao tác thủ công. |
| R4 | [API UC-10 và quy ước chung](../../../approved-application-docs/system-design/04-api-contract.md), [kiến trúc](../../../approved-application-docs/system-design/01-system-architecture.md) | GET theo chủ sở hữu, kế hoạch, phiên bản và phiên học. Java kiểm chứng và dựng lời giải thích, không cần gọi mô hình khi đọc. |
| R5 | [FR-EXPLAIN-002](../../../approved-application-docs/functional-requirement/explanation-transparency.md#fr-explain-002) và [roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) | SHOULD. Đặt tóm tắt chiến lược ở đầu kế hoạch tuần, tối đa 100 từ. Đưa vào W10, chỉ hoãn khi chủ dự án đồng ý rõ ràng. |

**Ranh giới đề xuất.** Dùng chung cách giải thích cho lịch đang áp dụng và bản nháp đang xem trên [hai màn hình có sẵn](evidence.md). Chỉ mô tả việc chia nhỏ khi đối chiếu được các phiên cùng task. Các ví dụ UC-10 không bắt buộc mỗi câu chứa mọi yếu tố. Giữ nguyên thuật toán, quy tắc Apply, định danh W9 và cách tính tiến độ D-09. Đánh giá so sánh toàn bộ thuộc W11 theo roadmap.
