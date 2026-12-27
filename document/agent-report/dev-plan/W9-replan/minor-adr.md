# W9 · Minor ADR

[Chỉ mục](../W9-replan.md) · [Decision register](../../../approved-application-docs/system-design/08-decision-register.md#w9-owner-decisions--2026-12-24)

Nguồn và ngày duyệt cho cả bốn mục: tài liệu owner cung cấp *W9 — Resolve Review Findings & Finalize Design*, mục 2, ngày **2026-12-24**, review commit `b35df02`.

| ID và trạng thái | Câu hỏi, phương án | Quyết định và hệ quả |
|---|---|---|
| W9-01 · APPROVED · C | A. Cần có tín hiệu. B. Mọi Active còn cửa sổ, gồm tuần tới. C. Active tuần địa phương hiện tại, độc lập với tín hiệu. | Chọn C. Tuần trước chỉ đọc. Tuần tới ngoài scope REPLAN. Ban đầu có thể không có demand hoặc gợi ý, API vẫn cho run trả outcome phù hợp. |
| W9-02 · APPROVED · A | A. MISSED thực tế chưa xử lý và ONE_OFF mới. B. Gộp cả unreported past vào ngưỡng. | Chọn A. Ghi watermark bền vững chỉ khi Replan Apply thành công, theo tập tín hiệu được dùng khi tính. Unreported vẫn là effort còn lại. UC-08 bắt buộc có CTA ngữ cảnh cho MISSED và PARTIALLY_COMPLETED đủ điều kiện UC-09, độc lập với banner (F07). |
| W9-03 · APPROVED · A | A. Match task và giờ chính xác. B. Suy đoán move theo task và duration. | Chọn A. Server match một-một, deterministic. Phiên không khớp hiển thị thêm/bỏ. Phiên bù lịch sử dùng ID mới. Giữ provenance protected và W7-01/D-09. |
| W9-04 · APPROVED · B | A. Cho Apply sau khi cảnh báo khi nháp mất hết phiên editable. B. Chặn thay thế phá lịch khi không xếp được effort. | Chọn B. Giữ Active khi phương án không xếp gì và làm mất phiên tương lai editable. Cho review/Apply partial-capacity hợp lệ. No-op không tạo Active mới. Giữ W6-06 và ngoại lệ archive đã xác nhận. Bỏ model call khi hết demand. |

## Sửa đổi §4 theo W10-04 · APPROVED A · 2026-12-25

Chủ dự án chọn A tại `df8d886` trong *W10 — Mandatory Design Review Gate*. Khi sao null sang allocation khác, validator có thể tìm nhầm audit tại bản sao. A ghi ID của allocation có audit trực tiếp đã xác minh. B giữ so sánh vật lý tuyệt đối và phải hoãn xử lý các dòng cũ. Xem [W10-04](../W10-explanation/minor-adr.md) và [§4](detail-design.md). W9-03 vẫn quyết định ghép ID. W7 vẫn quyết định quyền miễn trừ. Phê duyệt Phase B của W9 chỉ áp dụng cho phạm vi W9 trước sửa đổi.

Các lựa chọn thiết kế Phase A gồm watermark theo tập định danh, lấy lịch bận tồn tại trước migration làm baseline, và review nháp REPLAN chỉ đọc về allocation. Hai lựa chọn sau giữ đúng nghĩa tín hiệu tạo mới và ngăn đường chuyển một nháp REPLAN sang nguồn sửa tay để Apply. [Thiết kế](detail-design.md)

Kế thừa [W5-01–05](../W5-planning-foundation/minor-adr.md), [W6-06](../W6-generation/minor-adr.md), [W7-01 Amendment](../W7-manual-edit/minor-adr.md), [W8-01–03](../W8-progress/minor-adr.md) và [D-09](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md).
