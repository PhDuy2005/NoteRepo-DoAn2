# Root Requirements

## Amendment W11-L02 C

Owner duyệt mô hình **Hard Dispatch Limit + Monitored Resource Budget** cho T06 và T07 Product trên baseline T00 `31069b0`. Physical HTTP dispatch có hard cap. Token và USD giữ các giá trị L02 làm ngưỡng theo dõi và dừng. Campaign mất trạng thái phải đóng. Thiếu usage chặn dispatch mới. Thiếu rate card làm cost **UNAVAILABLE** và cần quyết định riêng trước live. Scope và quyền áp dụng theo [amendment](minor-adr.md#amendment-w11-l02-c). Baseline và trạng thái dry-run nằm trong [evidence](evidence.md#amendment-w11-l02-c).

[Chỉ mục W11](../W11-e2e-evaluation.md)

[Phân hạng FR và 10 NFR](../../../approved-application-docs/requirements_analysis.md) quyết định phạm vi. [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) xác định Gate A–D. [Chiến lược đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md) cung cấp oracle, bảng UC và bộ E01–E30 đề xuất. W11 đề xuất dùng đủ 30 ca, cộng kiểm thử tích hợp bắt buộc. Mã E01–E30 chỉ tình huống, E0–E4 chỉ cấu hình so sánh.

## Ma trận chức năng

Các số trong cột FR dùng tiền tố FR- và ba chữ số. Mỗi FR cần một dòng kết quả riêng kể cả khi dùng chung hành trình. Đối chiếu [quyết định theo phạm vi](../../../approved-application-docs/system-design/08-decision-register.md) và [test T01–T09](test-plan-report.md).

| UC | MUST | SHOULD | Điểm quan sát |
|---|---|---|---|
| 01 | PROFILE-001–002 | — | T03/T04 lưu hồ sơ, biên giá trị, sở thích, version và owner |
| 02 | SCHEDULE-001–002 | SCHEDULE-003 | E02/03/21, lịch lặp, ngoại lệ, hợp khoảng bận và slot trống |
| 03 | TASK-001 | — | T03/T04 CRUD môn, màu, archive khi có liên kết, lịch sử |
| 04 | TASK-002–003 | TASK-004 | E08–11/24, deadline, effort nhập tay, importance và trạng thái |
| 05 | PLAN-001–004, PLAN-006 | — | E01–16/18, quá tải, validator, T07 so sánh bốn strategy |
| 06 | PLAN-003, BR-USER-005 | — | E17/19/20, thống kê, draft tách Active, Apply rõ ràng |
| 07 | MODIFY-001–002, PLAN-005 | — | E21/22/26/27, thêm, sửa, đổi task, xóa, pin, audit |
| 08 | PROGRESS-001–002 | PROGRESS-003 | E23–25, actual duy nhất, remaining và tổng hợp tuần |
| 09 | REPLAN-001, PLAN-005 | REPLAN-002 | E18/19/25–27, diff tương lai, pin, Apply và gợi ý |
| 10 | EXPLAIN-001 | EXPLAIN-002 | E30, lý do đúng revision và tóm tắt tuần |

E28/29 áp dụng xuyên UC. Mỗi SHOULD thiếu cần ghi tác động và nguồn phê duyệt hoãn, nếu chưa có thì để mở. Giữ pin ở MUST. D-11 về gợi ý effort cần đối chiếu quyết định hiện hành trước khi mở rộng phạm vi.

## Giới hạn

Đánh giá local từ W0–W10, gồm frontend, backend, MySQL, provider và bằng chứng người dùng. Không tự đổi default WORKFLOW, thêm selector, sửa yêu cầu, nới NFR hay triển khai production. Lỗi tìm thấy phải có ca tái hiện và kiểm tra lại sau sửa. Mọi thay đổi hành vi vượt phạm vi đo cần quyết định riêng. [D-14–17](../../../approved-application-docs/system-design/08-decision-register.md)
