# Minor ADR · W10

[Index](../W10-explanation.md) · [Plan ADR](../../dev-plan/W10-explanation/minor-adr.md)

Các quyết định W10-01–04, nguồn và trạng thái được quản lý tại plan. Thay đổi focus khi retry và dùng BaseButton là sửa giao diện theo hành vi kiểm chứng, không thay đổi yêu cầu.

## W10-C01 · APPROVED A · 27/12/2026

**Câu hỏi cho owner** — Có chấp nhận giới hạn bằng chứng [F07 tại AC02–AC03](acceptance-criteria.md#f07) khi đóng W10 không?

- **A · Owner đã chọn** — Giữ trạng thái chờ nghiệm thu, bổ sung riêng các ca bắt buộc còn thiếu về nguồn audit và rollback. Không cần mở lại T11 hay chấm lại toàn bộ E30.
- **B** — Owner ghi nhận rõ ngoại lệ về phạm vi kiểm chứng. Các ca chưa chạy vẫn là NOT RUN và rủi ro cấp nhầm quyền miễn xung đột khi liên kết audit bị sửa vẫn chưa được loại trừ bằng kiểm thử tích hợp.

Owner phê duyệt trong yêu cầu “W10 Final Closure — Phase 1/3” ngày 27/12/2026, baseline `a7f705b`. Phase 1 chỉ kiểm đường đi hợp lệ của [F07 tại T03–T04](../../dev-plan/W10-explanation/test-plan-report.md). Giữ nguyên W10-04 APPROVED A và các điều kiện nghiệm thu còn lại.
