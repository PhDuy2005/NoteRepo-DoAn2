# Root Requirements · W10

[Index](../W10-explanation.md) · [Ma trận review](evidence.md) · [AC](acceptance-criteria.md)

| ID | Nguồn | Yêu cầu và phạm vi |
| --- | --- | --- |
| R1 | [UC-10](../../../approved-application-docs/use-case/use-cases.md#uc-10-explain-planning-decision), [FR-EXPLAIN-001](../../../approved-application-docs/functional-requirement/explanation-transparency.md#fr-explain-001) | MUST. Mở và đóng giải thích từng phiên. Ít nhất một căn cứ về khoảng cách tới hạn, ưu tiên có chứng cứ hoặc giờ học ưa thích. Chỉ nêu thao tác hay thời lượng là chưa đủ. |
| R2 | [NFR-EXPL-01](../../../approved-application-docs/requirements_analysis.md#nfr-expl-01-explainability--tính-dễ-hiểu-của-giải-thích), [E30](../../../approved-application-docs/system-design/07-evaluation-strategy.md) | Tiếng Việt tự nhiên, 20–60 từ, 1–2 câu. Mọi nhận định phải đúng theo lịch sử. Phân biệt kiểm tra sự thật tự động và đánh giá của người đọc. |
| R3 | [D-07 và amendment](../../../approved-application-docs/system-design/08-decision-register.md), [kiến trúc agent](../../../approved-application-docs/system-design/05-agent-architecture.md), [W6](../../dev-note/W6-generation/detail-design.md) | Hạn tăng dần, cùng hạn mới xét độ quan trọng giảm dần, cuối cùng ID tăng dần. D-07 loại trọng số môn trong FR cũ. Giữ bốn chiến lược, verifier tất định quyết định tính hợp lệ. Khớp sở thích là quan sát về tiêu chí mềm. |
| R4 | [API UC-10](../../../approved-application-docs/system-design/04-api-contract.md), [kiến trúc](../../../approved-application-docs/system-design/01-system-architecture.md), [W10-02](minor-adr.md) | GET chỉ đọc theo chủ, plan, revision và logical session. Java dựng câu, FE API dùng duy nhất kết quả đã kiểm tra của endpoint cho popup nháp và lịch tuần. |
| R5 | [FR-EXPLAIN-002](../../../approved-application-docs/functional-requirement/explanation-transparency.md#fr-explain-002), [roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md), [W10-03](minor-adr.md) | SHOULD trong yêu cầu gốc, thuộc phạm vi bàn giao W10 theo F06. Tóm tắt đầu tuần tối đa 100 từ, mô tả phân bổ dự kiến của đúng bản. |
| R6 | [W7-01–03 và amendment](../W7-manual-edit/minor-adr.md), [W8-01–03](../W8-progress/minor-adr.md), [W9-01–04](../W9-replan/minor-adr.md), [W6-06](../W6-generation/minor-adr.md) | Tách quyết định xếp giờ khỏi chỉnh ghim, kiểm tra bảo vệ và xác nhận xung đột. Giữ định danh, lịch sử D-09, điều kiện xuất bản, Apply và Archive. |

| R7 | [W10-01](minor-adr.md), [bằng chứng B1–B3](evidence.md) và review ngày 24/12/2026 §3 F01–F05 | Phân loại theo lần phân bổ gốc. Đo riêng lịch cũ. Mọi quyết định mới phải có căn cứ đạt R1 kể cả chỉnh tay. Thiếu căn cứ trượt nghiệm thu W10. |

Review độc lập *W10 — Final Design Revision* ngày 25/12/2026 trên `497d182` cụ thể hóa R6 bằng F07 ([W10-04 · APPROVED A](minor-adr.md) tại `df8d886`, bảo toàn audit theo [W9 §4](../W9-replan/detail-design.md)) và F09 (điều kiện W9). F08 yêu cầu hạn lưu gốc cho R1–R2. F10 quy định factors của R4 biểu diễn căn cứ R1 và mọi mô tả vẫn phải đạt R2. Xem [truy vết](evidence.md).

Các hợp đồng dưới đây cụ thể hóa review trong dev-plan. Giữ nguyên tài liệu gốc, thuật toán, chính sách fallback, kiểm tra đầu vào và quy tắc xuất bản. Không thêm Explanation Agent, LLM, RAG, vector DB hoặc migration. Đánh giá so sánh toàn hệ thống thuộc W11.
