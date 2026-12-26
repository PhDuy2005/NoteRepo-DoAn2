# W9 · Acceptance Criteria

[Chỉ mục](../W9-replan.md) · [Test Plan](test-plan-report.md#test-plan) · [Traceability F01–F05](evidence.md#traceability-review)

| AC | Điều kiện nghiệm thu | Kiểm tra |
|---|---|---|
| W9-AC01 · F01 | POST cũ mặc định GENERATE, key bind owner/tuần/mode. Replay hợp lệ chạy trước mutable guards. GENERATE bị chặn nếu Active tồn tại ở submit, capture hoặc publish. Mỗi owner/tuần có tối đa một run chờ/chạy còn hiệu lực. | T01, T02 |
| W9-AC02 · F01/F03/F07 | Owner được chạy REPLAN thủ công với Active của tuần hiện tại dù thiếu tín hiệu. Chặn tuần trước, tuần tới và thiếu Active. NEXT-week Active cũng không bypass qua GENERATE. UC-08 bắt buộc hiện CTA ngữ cảnh sau MISSED hoặc PARTIALLY_COMPLETED khi đủ điều kiện UC-09, kể cả dưới ngưỡng banner, dùng cùng API. | T01, T06 |
| W9-AC03 · F02 | Protected giữ chính xác logical ID, task, giờ, pin, source, provenance, reasonFacts và nguồn audit theo [§4](detail-design.md) sau đổi strategy. Giữ allocation lịch sử và link ledger. Ghim xung đột hard rule chặn có mã/chi tiết. | T03, T08 |
| W9-AC04 · F02 | Server ghép exact future match một-một theo thứ tự xác định, giữ logical ID và origin theo §4; không dựa ID model, không ghép phiên quá khứ. Diff phản ánh persisted IDs và slot thật, phiên tính lại sai tuple là remove/add. | T04 |
| W9-AC05 · F04 | Banner từ hai MISSED thật chưa xử lý hoặc ONE_OFF mới đúng scope. Watermark tồn tại qua reload/restart và chỉ advance cùng Apply thành công, theo đúng tập tín hiệu capture. Không tác động stats. | T05, T06, T08 |
| W9-AC06 · F05 | Mọi nhánh outcome có run status, draft và side effects đúng ma trận. Chỉ đổi biểu diễn origin là no-op. No-op không tạo revision Active, destructive zero allocation bị chặn, partial-capacity hợp lệ cho review và Apply. Empty/archive đúng W6-06. | T07 |
| W9-AC07 · F01/F04/F05 | Publish/Apply kiểm clock, base, version, latest draft, pin, metadata, raw origin kỳ vọng từ base, origin hiệu lực và input live. Race check-in/availability giữa submit, capture, publish, review và Apply không làm mất tín hiệu mới hoặc ghi dở. Replay chỉ trả receipt thành công trước đó. | T02, T05, T07 |
| W9-AC08 · F02/F03/F05/F06 | Remaining thuộc W8, reservation W5 và priority deadline được giữ. Bốn strategy, rescue và fallback dùng chung verifier, budget/lease cũ và Apply rõ ràng. V15 nâng từ V14 giữ dữ liệu cũ và checksum các migration đã áp dụng, queries mới thuộc repository interfaces. | T01, T03, T07, T08, T09 |

Đây là tiêu chí Phase B cần kiểm chứng. [Yêu cầu](requirements.md) · [Thiết kế](detail-design.md)
