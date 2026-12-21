# Minor ADR

[Chỉ mục W6.2](../W6.2-shared-harness.md).

Owner duyệt W6.2-D02 đến W6.2-D06 cùng plan qua phản hồi "approved" trong thread W6.2 ngày 2026-12-20.

| ID và trạng thái | Câu hỏi và phương án | Hệ quả và nguồn |
|---|---|---|
| W6.2-D01 — Owner directed | Hai baseline thuộc phase nào? W6.2 triển khai DETERMINISTIC + WORKFLOW. | Phân kỳ của roadmap W6.1 được ghi lại trong [chỉ mục W6](../W6-generation.md). Nguồn quyết định là yêu cầu trực tiếp của owner ngày 2026-12-20. |
| W6.2-D02 — Owner approved | Chiến lược đã khai báo nhưng chưa chạy xử lý thế nào? Từ chối Generate mới trước enqueue với mã lỗi rõ ràng, giữ replay và đọc lịch sử. Phương án validate lúc startup sẽ chặn cả các tính năng khác. | Không sinh fallback do chọn tính năng chưa hỗ trợ. Config enum sai bị lỗi binding. Worker phòng trường hợp dữ liệu hoặc policy cũ không thực thi được. [D-17](../../../approved-application-docs/system-design/08-decision-register.md#d-17---configuration-based-strategy---accepted) |
| W6.2-D03 — Owner approved | Run cũ thiếu policy và run đang compute khi worker dừng xử lý thế nào? Sau upgrade, fail rõ ràng run chưa terminal thiếu policy. Với run mới, lease đến execution deadline và expire khi hết hạn; queued còn hạn chạy tiếp. Phương án phục hồi compute sau crash cần ledger bền vững cho lượt repair. | Giữ receipt/draft lịch sử, không gán policy hiện tại cho run cũ, không phát sinh lượt compute vượt cap. Một số run dở dang cần Generate mới sau upgrade. [Kiến trúc §6](../../../approved-application-docs/system-design/05-agent-architecture.md#6-bounded-orchestration-and-failure) |
| W6.2-D04 — Owner approved | Dùng tiêu chí nào để cứu candidate khi soft ordering còn mở? Dùng vector BR-PLAN-006 rồi thứ tự đăng ký. WORKFLOW bình thường hoàn tất ngay khi verifier chấp nhận. | Dùng đúng quyết định đã có về hard priority, tránh thêm model call hoặc ngưỡng chất lượng tùy ý. [D-07 amendment](../../../approved-application-docs/system-design/08-decision-register.md#w61-accepted-amendments-and-decisions) |
| W6.2-D05 — Owner approved | FE phân biệt fallback và partial ở đâu? Thêm trường tùy chọn vào Generate summary. SSE tiếp tục dùng lifecycle đang có. | FE đọc summary khi tải lại draft. Với draft lịch sử, giữ cách hiểu provenance hiện hành. [D-17](../../../approved-application-docs/system-design/08-decision-register.md#d-17---configuration-based-strategy---accepted) · [FE parser](../../../../FE/src/services/planningApi.ts) |
| W6.2-D06 — Owner approved | Khi deployment không còn khớp policy provider/model/prompt/rules đã accept thì làm gì? Fail rõ ràng khi không thực thi được đúng policy. Phương án lưu nhiều cấu hình client qua các deployment làm tăng scope. | Run vẫn dùng requested strategy cũ khi chỉ thay mặc định; run mới nhận policy mới. Test bảo đảm không chạy bằng provider/model khác khi identity đã đổi. [D-17](../../../approved-application-docs/system-design/08-decision-register.md#d-17---configuration-based-strategy---accepted) |

Soft metrics, các ngưỡng benchmark và retention chi tiết vẫn OPEN theo nguồn W6.1. Đổi verifier vì wording mâu thuẫn cần quyết định riêng. W6.2 tái dùng verifier hiện hành như yêu cầu trực tiếp.
