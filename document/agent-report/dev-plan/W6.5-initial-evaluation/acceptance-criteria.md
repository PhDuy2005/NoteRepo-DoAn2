# Acceptance Criteria

[Chỉ mục W6.5](../W6.5-initial-evaluation.md) · [Yêu cầu gốc](requirements.md) · [Test Plan](test-plan-report.md)

| AC | Điều kiện nghiệm thu | Phép kiểm |
|---|---|---|
| AC01 · R1/R6 | Corpus có manifest tái lập và mapping đủ C01–C12. Với các ca chung, có lượt chạy bốn strategy trên snapshot tương đương và bằng chứng strategy thực thi thực tế. Ca riêng theo strategy có lý do N/A. | T1/T4/T5 |
| AC02 · R2 | 100% draft đã xuất hợp lệ theo oracle độc lập, zero invalid publication và có ít nhất một draft quan sát. W5 baseline, protected rows, no auto Apply, owner isolation và stale/Apply cạnh tranh đúng kỳ vọng. | T1/T2/T7/T8 |
| AC03 · R1/R3 | Có đường Supervisor tuần tự và song song, bằng chứng vai trò Planner/Critic và khoảng request chồng lấn trong cùng run. Cap hai subagent/run, budget chung, reservation và không dispatch thừa ở nhánh contention. | T2/T4 |
| AC04 · R3 | Queue tính từ acceptedAt, không mở công việc compute mới sau +55s, không xuất draft muộn sau +60s theo hợp đồng hiện hành. Chứng minh one initial + tối đa three repairs, PARTIAL rescue sau lỗi, validated fallback khi phù hợp và fail an toàn khi fallback bị loại. | T2/T4 |
| AC05 · R4 | Có ma trận live theo OpenAI-compatible và Ollama/model cho native tool round trip, malformed arguments, concurrency và timeout/cancellation. Thiếu request-observation/provider telemetry hoặc provider không hỗ trợ thì ghi rõ năng lực thiếu và để **NOT VERIFIED**; adapter timeout đơn lẻ chỉ đóng phần adapter. | T3 |
| AC06 · R5 | Trace/receipt/revision/provider join được cho các đường đại diện; outcome và producer rõ, usage ghi theo khả năng cung cấp. Synthetic marker cho title, định danh và secrets không xuất hiện trong payload/trace/report ngoài trường được phép. | T4/T6 |
| AC07 · R6 | Có báo cáo paired corpus, mẫu/warm-up, phân bố latency và tỷ lệ từng outcome. C12 kiểm mục tiêu Generate tới draft 60s riêng với ngân sách backend. Báo FAIL khi mục tiêu không đạt hoặc NOT VERIFIED khi thiếu dữ liệu, thiếu phương pháp so sánh; không tự đặt strategy winner hay ngưỡng mềm. | T5 |
| AC08 · R2/R6 | Full clean BE build/quality, migration trên catalog phù hợp, FE test/type/build và browser Generate/Apply đạt trên bộ source/artifact cuối. Mọi skip có danh sách và trạng thái riêng; migration/opt-in bắt buộc có bằng chứng lượt riêng. | T7/T8 |
| AC09 · R1–R6 | Mỗi AC có trạng thái, lệnh, kết quả, source/artifact, liên kết evidence và blocker. Bất nhất dữ liệu trên target, nếu có, có trạng thái và quyết định owner tương ứng. | T9 |

**Gate B v2.** Chỉ đề xuất **PASS** khi mọi điều kiện bắt buộc có evidence khớp source và phạm vi môi trường, không còn blocker; ghi **FAIL** khi có bằng chứng vi phạm và **NOT VERIFIED** khi thiếu bằng chứng bắt buộc. Một published draft sai, truy cập chéo owner, tự Apply hoặc publish stale/muộn là blocker. Owner review Gate B sau khi có báo cáo. [Định nghĩa Gate B](../../../approved-application-docs/system-design/06-implementation-roadmap.md) · [Ma trận năng lực và giới hạn](minor-adr.md)
