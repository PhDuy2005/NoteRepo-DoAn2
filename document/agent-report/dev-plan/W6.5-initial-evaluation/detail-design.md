# Detail Design

[Chỉ mục W6.5](../W6.5-initial-evaluation.md) · [AC](acceptance-criteria.md) · [Test Plan](test-plan-report.md)

## Ma trận corpus

Fixture khai báo trước input, Clock/timezone, seed nếu có, điều kiện quan sát và oracle. Các ca chung dùng cùng snapshot logic cho bốn strategy, tài khoản/schema thử nghiệm tách biệt khi cần để Apply hay idempotency ở lượt trước không ảnh hưởng lượt sau. Giữ ID/quan hệ, thứ tự ưu tiên và thời điểm quy chiếu tương đương. Các ca lỗi theo vai trò chỉ chạy với strategy có nhánh tương ứng, ghi N/A kèm lý do cho từng ô. [Corpus chuẩn và phạm vi W6](../../../approved-application-docs/system-design/07-evaluation-strategy.md)

| ID | Fixture | Strategy / mode dự kiến | Đo và đối chiếu chính |
|---|---|---|---|
| C01 | Một task đủ chỗ. Đối chứng không có task đủ điều kiện | Cả bốn. Happy path paired normal, đối chứng offline | Validity, DC, latency, tokens, architecture success. Ca đối chứng đối chiếu quy tắc empty |
| C02 | Nhiều task đủ capacity | Cả bốn, paired normal | Validity, DC, PQ, latency, tokens |
| C03 | Thiếu capacity, đồng hạng deadline. Đối chứng capacity bằng 0 | Cả bốn. Một fixture paired normal, đối chứng offline | PQ, DC, unmet demand và tie theo importance/ID |
| C04 | Minimum gap, exact deadline, chạm busy endpoint, phần dư dưới 30 phút | Cả bốn. Một fixture paired normal ở biên hợp lệ, đối chứng offline | Validity theo rule, invalid publication, cặp biên hợp lệ và sai |
| C05 | Protected rows và xung đột protected | Cả bốn. Ca giữ protected paired normal, xung đột offline | Giữ ID/task/thời gian hoặc chặn theo rule, protected preservation |
| C06 | Preference xung đột, slot phân mảnh | Cả bốn, paired normal | PPM, fragmentation, hard rules |
| C07 | Malformed output/args, task ID ngoài snapshot, title độc hại và marker giả | AI, fault/offline. DETERMINISTIC N/A cho model/tool, có đối chứng privacy tại boundary phù hợp | First-pass validity, repair/limit, fallback, marker leakage |
| C08 | Timeout trước candidate và biến thể invalid fallback | AI, fault/offline. DETERMINISTIC N/A cho timeout model | Deadline, timeout recovery, safe failure và zero invalid publication |
| C09 | Critic lỗi sau candidate hợp lệ, feedback tới repair, Supervisor bỏ qua Critic tùy chọn | MULTI_AGENT, offline. Strategy khác N/A vì thiếu các vai trò này | Partial rescue, candidate preservation, reason, feedback, SUCCESS cho ca đối chứng áp dụng |
| C10 | Delegation tuần tự/song song, slot contention, late result, timeout/cancel | MULTI_AGENT cho topology, AI khi transport áp dụng, fault/offline | Overlap cùng run, actual active children, budget, cancellation, loại kết quả muộn |
| C11 | Snapshot đổi giữa run, Apply stale/cạnh tranh, truy cập chéo owner | Mọi strategy áp dụng theo boundary, regression HTTP/DB | Stale/owner isolation, Apply tường minh và nguyên tử, zero duplicate ACTIVE |
| C12 | 10 môn, 25 task, busy định kỳ, nhiều deadline, protected rows nơi fixture hỗ trợ | Cả bốn, paired normal trên browser thật. Fault injection là nhóm riêng | UI/backend E2E, On-Time Draft Rate, p50/p95/max, tokens, quality và outcomes |

Mỗi ca giữ các kiểm tra correctness/security áp dụng. Các hạng mục đối chứng có thể trỏ vào fixture regression hiện có sau khi xác nhận cùng invariant. [Đặc tả đo M1–M6](metrics-specification.md)

## Runner và bằng chứng kiến trúc

Comparative runner là deliverable bắt buộc. Dùng test harness sẵn có để đưa snapshot tổng hợp vào DB cô lập, nhận Generate qua boundary ứng dụng, claim và chạy Worker với policy đã freeze từ acceptedAt, đọc terminal receipt, kiểm draft xuất thực tế bằng oracle ngoài verifier và đối chiếu publication qua API/DB. Giữ 55s compute và 60s execution gồm queue, với budget production của từng strategy. Adapter/scripted transport chỉ thay nguồn phản hồi trong mode offline. Gắn browser C12 với cùng run ID, đọc draft đúng revision trước khi đánh dấu render. Dùng JSON hoặc JSONL machine-readable và báo cáo đọc được với cùng schema/phiên bản metric. [Baseline harness](evidence.md) · [AC01](acceptance-criteria.md)

| Strategy | Bằng chứng cho full success của từng run, cùng với SUCCESS, requested = actual và draft hợp lệ |
|---|---|
| DETERMINISTIC | Producer W5 của đường strategy được yêu cầu, không phát sinh model call |
| WORKFLOW | Bằng chứng workflow model generation và verifier trên cùng run, draft có provenance do workflow sinh |
| SINGLE_AGENT | Logic native model/tool loop của Planner thực sự chạy, có proposal của Planner được kiểm và xuất |
| MULTI_AGENT | Supervisor quyết định giao việc và Planner chạy, candidate đã verify được chọn và xuất. Khóa thêm fixture đối chứng tuần tự và fixture bắt buộc có Planner/Critic transport overlap cùng run, kèm decision/child span. |

## Manifest khóa trước lượt đo

Phiên bản manifest ghi commit, artifact BE/FE, hash dataset và đặc tả metric, provider/model, prompt/rules/policy identity, budget từng strategy, timezone, hardware/môi trường, clock domains, seed khi áp dụng, thứ tự thực thi và warm-up policy. Chọn thứ tự cân bằng theo block hoặc seed cố định. Mỗi ô ghi scenario/fixture ID, input snapshot, kỳ vọng, strategy, provider mode, outcome hoặc tập outcome cho phép, oracle, repetitions, warm-up, bắt buộc hay diagnostic, metrics và lý do N/A. Với C12, khóa cách gắn click/render với run/revision, thời gian quan sát terminal và nguồn clock.

Khóa manifest, expected outcomes và mẫu số trước khi thu kết quả. Lưu tất cả lượt, kể cả lượt thất bại, cùng reason và mức độ đủ evidence. Chạy lại để chẩn đoán có run ID, lệnh, lý do và báo riêng. Khi thay fixture/config/expectation, tạo phiên bản và cohort mới, giữ kết quả cũ. Dùng cùng logical snapshot, provider/model cho ba AI strategy trong từng nhóm paired, hardware và artifact cho mọi strategy trong cùng nhóm. [Quy tắc tái lập](../../../approved-application-docs/system-design/07-evaluation-strategy.md#test-pyramid-and-reproducibility)

## Thu thập và quy kết kết quả

1. Dùng kỳ vọng fixture và oracle độc lập cho draft thực tế. Chạy đối chứng invalid để xác nhận oracle bắt được lỗi và đối chiếu vector đầy đủ với W5 baseline. Ghi riêng lỗi bị verifier chặn trong nội bộ và draft sai xuất qua API. [Oracle](../../../approved-application-docs/system-design/07-evaluation-strategy.md#rule-traceability--invariant-oracle) · [Nguồn W5 hiện hành](evidence.md)
2. Ghi theo từng lần thử và run gồm fixture/lần lặp, requested/actual, outcome/reason, first proposal, oracle, provenance, policy/artifact, budget, metric và evidence references. Nối transport span, receipt, trace, DB và browser bằng run ID/correlation ID. Xuất trường theo allowlist, kể cả khi fixture dùng marker riêng để kiểm privacy. [Bằng chứng trace W6.4](../../dev-note/W6-generation/test-plan-report.md#w64-review-remediation)
3. Báo các nhóm offline correctness, live capability và comparative riêng theo đặc tả v1. Phân tầng đường tuần tự và song song quan sát được trong MULTI_AGENT khi đủ evidence. [Metrics](metrics-specification.md) · [Test Plan](test-plan-report.md)

## Trình tự triển khai sau khi duyệt

Khóa fixture và môi trường → chạy corpus offline và fault/race → chạy live canary theo từng provider đủ điều kiện → chạy so sánh ban đầu và workload C12 → làm mới full regression trên artifact cuối → đối chiếu AC và bàn giao Gate B. Nếu phát hiện hồi quy, lưu lượt đỏ, sửa trong phạm vi đã duyệt, chạy lại ca xanh và các gate bị ảnh hưởng. Nếu thiếu môi trường/provider, hoàn thành nhóm độc lập và để AC liên quan **NOT VERIFIED**. [Test Plan](test-plan-report.md) · [Điều kiện Gate B](acceptance-criteria.md)
