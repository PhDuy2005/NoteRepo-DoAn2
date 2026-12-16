# Detail Design

[Chỉ mục](../W6-generation.md). Đề xuất dựa trên [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md), [UC05/06](../../../approved-application-docs/use-case/use-cases.md), [BR](../../../approved-application-docs/business-rule/business-rules.md), [domain](../../../approved-application-docs/system-design/02-domain-model.md), [database](../../../approved-application-docs/system-design/03-database-design.md), [API](../../../approved-application-docs/system-design/04-api-contract.md), [agent](../../../approved-application-docs/system-design/05-agent-architecture.md), [decision register](../../../approved-application-docs/system-design/08-decision-register.md), [D-09](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md).

| Slice | Công việc | Dependency / gate |
|---|---|---|
| W6-A | Freeze run/status/apply DTO + envelope, state machine, provider-safe payload | W5 AC và ADR |
| W6-B | PlanningRun DB queue/lease/CAS, snapshot capture, polling, bounded concurrency | Durable recovery/race tests |
| W6-C | Spring AI Profile/Planning/Review adapters + typed schema, validator và fallback | Fake provider trước, model thật spike sau |
| W6-D | Publish draft, live Apply/discard, receipts, stale protection; archive+Apply transaction | Rollback/replay/concurrency proof |
| W6-E | FE API/store/state tích hợp, review và confirmation | Contract tests + browser thật |
| W6-F | Fault injection, provider spike, latency report và handover | Gate B không còn acceptance blocker |

Run đề xuất QUEUED→RUNNING→SUCCEEDED/FAILED/STALE, atomic claim, lease và deadline; chỉ worker giữ claim hợp lệ được publish, unique run→revision. Transaction chụp snapshot ngắn, gọi provider ngoài lock, transaction publish recheck inputVersion/baseActiveRevision/rules/digest. Failure không thay active hay phá draft cũ còn hợp lệ. Restart/late response không publish hai lần; expired run terminal, không retry vô hạn. Poll terminal thì dừng; component unmount/week change hủy polling và bỏ response cũ.

AI path phải có ba role thực, không chỉ đổi tên Java functions. Input tối thiểu aliases task/slot + số liệu, không title/notes/email/JWT/DB IDs. Output allowlist enum/schema, unknown refs/duplicates/oversize/invalid timestamps bị reject. Review không miễn hard rule. Final assembled candidate và fallback đều qua validator W5 trước persist. Chỉ đánh dấu AI khi đủ ba role và exact candidate hợp lệ; fallback/MIXED hiển thị trung thực. Budget đề xuất 12s compute/15s UI target, 1 initial+max3 repair còn chờ ADR và đo thật. Không coi NFR đạt từ mock latency.

API đề xuất giữ đường dẫn nguồn: POST /planning-runs (202, key), GET /planning-runs/{runId}, GET tuần/revision, POST revision/apply (200, If-Match+key), POST revision/discard (204, If-Match). DTO response theo envelope hiện hành, 204 không body. Freeze ý nghĩa If-Match, inputVersion, conflict details/error codes trước implement; không copy đề xuất direct DTO cũ trong D-10.

Apply là command riêng từ sinh viên: owner guard→receipt replay kiểm payload→owner lock→kiểm latest draft/active precondition và inputVersion→live snapshot/validator→audit và pointer active/draft→commit receipt cùng transaction. Hai Apply race chỉ một thay đổi có hiệu lực; replay cùng key cùng payload trả kết quả cũ, khác payload conflict. Draft stale không tự sửa rồi Apply, yêu cầu sinh lại. Discard không xóa active/history.

D-09 integrated archive: impact xác nhận gắn course/task/session fingerprint và revision; khóa cùng owner, recheck ongoing và bản xác nhận, archive unfinished tasks + đổi revision/pointer nguyên tử. Mọi lỗi rollback cả hai; replay không nhân đôi. Đây không phải tự archive khi Generate hay Apply thông thường. Giữ capability unavailable đến khi chứng minh workflow kết hợp an toàn; cách gửi confirmation/token cần W6-03 quyết định.

FE dùng PlannerView/WeeklyCalendarView, BaseButton/BaseSelect/ConfirmationDialog/FeedbackBanner/StateView/StudySessionCard hiện có. Hiển thị active riêng draft, tổng demand/capacity/allocated/shortfall nhất quán, task không xếp kèm lý do. Stale yêu cầu refresh/generate; busy/apply lỗi giữ active. Wireframe là dữ liệu mô phỏng và đề xuất UX, không implementation evidence.


Phạm vi provider: quyết định [W6-02](minor-adr.md) của owner ngày 2026-12-16 chọn OpenAI qua endpoint tương thích OpenAI và Ollama. Dự kiến cấu hình tích hợp cho cả hai; chi tiết cấu hình, model cụ thể, cách chọn hoặc chuyển provider vẫn để mở. Chưa kiểm chứng tích hợp runtime.
