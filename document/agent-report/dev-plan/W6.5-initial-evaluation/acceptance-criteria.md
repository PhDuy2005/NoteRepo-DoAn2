# Acceptance Criteria

[Chỉ mục W6.5](../W6.5-initial-evaluation.md) · [Yêu cầu gốc](requirements.md) · [Test Plan](test-plan-report.md)

| AC | Điều kiện nghiệm thu | Phép kiểm |
|---|---|---|
| AC01 · R1/R7 | Runner đi qua lifecycle production cho cả bốn strategy, xuất JSON/JSONL và báo cáo đọc được. Manifest khóa trước lượt đo. Mỗi strategy có tối thiểu một happy path SUCCESS với requested = actual, bằng chứng thực thi đúng kiến trúc và draft hợp lệ. PARTIAL/FALLBACK không vào tử số full success. Tách bằng chứng scripted và live. | T1/T4/T5 |
| AC02 · R2 | Oracle độc lập kiểm mọi draft đã xuất và bắt được fixture cố ý sai. Draft validity **NOT VERIFIED** khi không quan sát được draft nào. Một draft sai là **FAIL**. Happy path của cả bốn strategy phải có draft hợp lệ. Giữ W5 priority floor, protected rows, Apply tường minh, owner isolation, stale và Apply nguyên tử. | T1/T2/T7/T8 |
| AC03 · R1/R3 | Chứng minh Supervisor giao việc động, luồng tuần tự và luồng song song với transport Planner/Critic chồng lấn cùng run. Kiểm cap hai child đang chạy, reservation, contention và Critic feedback tới repair. | T2/T3/T4 |
| AC04 · R3 | Queue tính từ acceptedAt, không mở compute sau +55s hoặc chấp nhận candidate muộn, kiểm rào publish +60s trước commit theo hợp đồng hiện hành. Báo commit acknowledgment và UI timing riêng. Chứng minh một initial, tối đa ba repair, PARTIAL rescue, validated fallback và safe failure khi fallback invalid. | T2/T4 |
| AC05 · R4 | Từng ô live bắt buộc có bằng chứng trực tiếp theo [ma trận T3](test-plan-report.md#t3--ma-trận-live), nhóm OpenAI-compatible và Ollama có kết quả riêng. Ô bắt buộc thiếu bằng chứng làm Gate B **NOT VERIFIED**. Quan sát timeout hoặc cancel phía client chỉ xác nhận phần client. | T3 |
| AC06 · R5 | 100% run thuộc phạm vi đối chiếu có receipt/trace khớp định danh, policy, strategy, provenance, outcome, reason và counters áp dụng. Báo riêng expiry trace theo W6.2-CLOSE-01. Synthetic markers và dữ liệu nhạy cảm được kiểm ở boundary tương ứng, leakage và unauthorized access bằng 0. | T4/T6 |
| AC07 · R6/R7 | Có báo cáo M1–M6, 12 chỉ số chính và cỡ mẫu theo manifest. C12 dùng toàn bộ lượt normal đã thực hiện, đo UI riêng. Với lượt bắt buộc, draft trễ, không có draft hoặc bị từ chối có bằng chứng đều **FAIL**. Thiếu số đo hoặc bằng chứng bắt buộc là **NOT VERIFIED**. Tách fault-injection. | T5/T8 |
| AC08 · R2/R6 | Full clean BE build/quality, migration trên catalog phù hợp, FE test/type/build và browser Generate/Apply đạt trên bộ source/artifact cuối. Mọi skip có danh sách và trạng thái riêng; migration/opt-in bắt buộc có bằng chứng lượt riêng. | T7/T8 |
| AC09 · R1–R7 | Mỗi AC có trạng thái, lệnh, kết quả, source/artifact, liên kết evidence và blocker. Bất nhất dữ liệu trên target, nếu có, có trạng thái và quyết định owner tương ứng. | T9 |

**Gate B v2.** Chỉ đề xuất **PASS** khi mọi điều kiện bắt buộc có evidence khớp source và phạm vi môi trường, không còn blocker; ghi **FAIL** khi có bằng chứng vi phạm và **NOT VERIFIED** khi thiếu bằng chứng bắt buộc. Một published draft sai, truy cập chéo owner, tự Apply hoặc publish stale/muộn là blocker. Owner review Gate B sau khi có báo cáo. [Định nghĩa Gate B](../../../approved-application-docs/system-design/06-implementation-roadmap.md) · [Ma trận năng lực và giới hạn](minor-adr.md)
