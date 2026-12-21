# Metrics Specification v1

[Chỉ mục W6.5](../W6.5-initial-evaluation.md) · [Phương pháp đã duyệt](minor-adr.md) · [Chiến lược đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md#metrics-and-gates)

Hợp đồng đo của pilot W6.5 và baseline cho W11. Ghi từng chỉ số với đơn vị, tử số, mẫu số, phiên bản đặc tả, nhóm đo và nguồn. Công bố riêng offline, live canary và comparative, rồi phân tầng theo fixture, strategy yêu cầu/thực tế, model/provider và outcome. Lượt warm-up có nhãn và báo riêng. Không tạo điểm tổng hợp, trọng số, xếp hạng hoặc ngưỡng p95 mới.

## M1 · Correctness

| Metric | Công thức hoặc điều kiện |
|---|---|
| **Hard Constraint Pass Rate** | Số draft hợp lệ theo oracle / mọi draft đã publish. Mục tiêu 100%. Không có draft quan sát được thì draft validity là NOT VERIFIED. |
| Invalid Publication Rate | Draft sai đã publish / mọi lần thử Generate đo được, gồm pre-admission rejection. Mục tiêu 0%. Nếu thiếu bằng chứng về draft đã publish, ghi mức độ bao phủ oracle và giữ verdict NOT VERIFIED trừ khi đã thấy vi phạm. |
| Protected Preservation Rate | Số protected allocation bắt buộc được giữ nguyên ID/task/thời gian / tổng protected allocation phải giữ trong các draft đã publish. Mục tiêu 100% khi áp dụng. Ca protected conflict có kỳ vọng không publish được kiểm bằng outcome/oracle riêng. |
| First-pass Validity Rate | Initial proposal hợp lệ / số run có initial proposal. |
| **Repair Success Rate** | Run có initial proposal sai và sau đó có AI proposal hợp lệ / số run có initial proposal sai. Fallback không tính là AI repair. |
| Unauthorized Access Count | Số lượt đọc hoặc ghi trái quyền thành công. Mục tiêu 0. Dùng chung với M6. |
| Late Publication Count | Số draft được cho qua rào publish từ `executionDeadline` trở đi. Mục tiêu 0. Dùng bằng chứng kiểm trong transaction, gồm kiểm trước commit. Báo riêng thời điểm nhận commit acknowledgment và thời điểm draft quan sát được qua API/UI. Thiếu chứng cứ ở rào publish giữ NOT VERIFIED. [Worker transaction](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorkerTransactions.java#L207) · [W6.2-CLOSE-01](../../dev-note/W6-generation.md#w62-final-closure--owner-decision) |

Oracle dùng snapshot đã khóa, đọc draft thực xuất và kiểm độc lập với generator/verifier. Đối chiếu BR-PLAN áp dụng, interval và endpoint, busy/capacity ngày, effort, minimum gap, deadline, priority và protected. Fixture cố ý sai kiểm oracle trước corpus. [Rule traceability](../../../approved-application-docs/system-design/07-evaluation-strategy.md#rule-traceability--invariant-oracle) · [Corpus](detail-design.md)

## M2 · Planning Quality

- **Demand Coverage (DC)** = tổng phút của task đủ điều kiện đã phân bổ trong tuần / tổng nhu cầu đủ điều kiện của tuần. Với task đủ điều kiện theo snapshot đã khóa, nhu cầu tuần là `max(0, remainingMinutes − reservedOtherWeeksMinutes)`. Tử số gồm protected trong tuần và mutable mới của chính các task đó, mỗi allocation tính một lần. Báo theo task và tổng fixture gồm eligible demand, protected, mutable mới, tổng phút đã phân bổ, unmet = tổng phần nhu cầu còn thiếu theo task, và available capacity từ slot/busy/daily cap/protected của fixture. Báo nguồn và cách tính capacity trong manifest. Capacity mô tả thời gian có thể dùng, không suy ra nghiệm tối ưu. Ví dụ task còn 120 phút, đã dành 30 phút ở tuần khác, có 30 phút protected trong tuần và draft thêm 45 phút mutable. Nhu cầu tuần là 90, nhu cầu mutable là 60, coverage là 75/90, còn thiếu 15 phút. Báo DC riêng cho draft cuối của sản phẩm và draft full AI-path. [Effort và priority trong PlanningEngine](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningEngine.java#L194)
- **Priority Quality (PQ)** dùng thứ tự deadline tăng, importance giảm khi cùng deadline, task ID tăng để phá hòa. Xuất vector đầy đủ số phút của mọi task trong tập priority hiện hành, gồm vị trí có 0 phút, của candidate và W5 baseline trên cùng snapshot. So sánh lexicographic và ghi `ABOVE_BASELINE`, `EQUAL_BASELINE` hoặc `BELOW_BASELINE` cùng vị trí khác đầu tiên và chênh lệch phút. W5 floor giữ nguyên theo W6.2. Dùng ID tổng hợp/ordinal trong artifact, không dùng summary 32 phần tử của Supervisor. [Comparator](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningEngine.java#L22) · [W5 floor](../../dev-note/W6-generation/minor-adr.md#w62-p2-01--ngưỡng-w5-fallback)
- **Preferred Period Match (PPM)** = phút giao giữa session mutable và khung giờ ưu tiên / mọi phút mutable. Dùng biên giờ và timezone hiện hành, prorate phần giao nếu session cắt biên, loại protected. Với ANY hoặc mẫu số 0, ghi N/A. Chỉ số mô tả. [Ranh giới period](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningFallback.java#L107)
- **Fragmentation** gồm tổng session mutable, số session theo task, mean sessions per task = số session mutable / số task nhận mutable, mean session duration = phút mutable / số session mutable. Mẫu số 0 ghi N/A. Đọc cùng minutes và DC.

## M3 · Agentic Effectiveness

| Metric | Công thức hoặc số đo |
|---|---|
| **Full Architecture Success Rate** | Run SUCCESS có requested = actual, đủ bằng chứng kiến trúc và draft hợp lệ / mọi run đã được nhận ở các ô áp dụng. [Bằng chứng theo strategy](detail-design.md#runner-và-bằng-chứng-kiến-trúc) |
| PARTIAL Outcome Rate, **Fallback Rate**, Failure Rate, Stale Rate | Số run mang terminal outcome tương ứng / mọi run đã được nhận ở các ô áp dụng. Báo cả SUCCESS terminal rate cùng mẫu số để phân bố terminal loại trừ lẫn nhau. |
| **Partial Rescue Rate** | Run PARTIAL cứu được candidate đã xác minh sau lỗi/hết budget / run gặp lỗi/hết budget khi đã có candidate đã xác minh. |
| Repair Count, **Model Call Count**, Tool Call Count, Delegation Count | Số repair đã thử và số model call, tool call, delegation được cấp budget, theo run. Ghi riêng admission denial, transport gửi đi và response hoàn tất. |
| Critic Utilization Rate | Run MULTI_AGENT có Critic thực thi / run MULTI_AGENT áp dụng. |
| Feedback Repair Rate | Planner repair nhận Critic feedback hợp lệ / mọi Planner repair trong MULTI_AGENT. |
| Parallel Execution Rate | Run MULTI_AGENT có transport Planner/Critic chồng lấn cùng run / run MULTI_AGENT áp dụng. |

Delegation, Critic và parallel là N/A với strategy thiếu khả năng tương ứng. Model/tool counts có thể bằng 0 với DETERMINISTIC. Call được cấp budget, request tới provider và request tính phí là các phép đếm riêng.

## M4 · Performance

| Metric | Công thức hoặc số đo |
|---|---|
| Queue Latency | ClaimedAt − AcceptedAt |
| Compute Latency | ComputeFinishedAt − ComputeStartedAt |
| Finalization Latency | TerminalAt − ComputeFinishedAt |
| **E2E Latency** | Backend = TerminalAt − AcceptedAt. UI = DraftRenderedAt − GenerateClickedAt. |
| Time-to-Terminal | Từ acceptedAt tới terminal cho run đã được nhận, báo riêng cho các outcome không có draft. Pre-admission rejection có click→error ở bảng UI riêng. |
| On-Time Draft Rate | Draft hợp lệ hiển thị ≤60s / mọi lần bấm Generate C12 normal đã thực hiện theo manifest. |
| Deadline Compliance Rate | Run thỏa mọi invariant thời hạn áp dụng / run có đủ bằng chứng để đối chiếu. Ghi riêng số run thiếu bằng chứng và phần vi phạm đã quan sát được. |
| p50, p95, Max | Median và p95 trên mẫu đã sắp xếp, nội suy tuyến tính theo hạng `1 + (n−1)p`, với p là 0,50 hoặc 0,95. Max là phần tử cuối. Báo n, đơn vị và nhóm mẫu. Mẫu nhỏ chỉ mô tả. |
| Parallel Overlap Duration | `max(0, min(A.end,B.end) − max(A.start,B.start))` trên các span transport cùng run dùng chung clock domain. |

Dùng đồng hồ đơn điệu cho span trong cùng tiến trình và browser. Với mốc contract nằm ở tiến trình khác hoặc persisted, dùng timestamp server có định nghĩa và clock domain tương thích, ghi rõ nguồn và phạm vi. Nếu không đo đáng tin, ghi unavailable. Tách latency draft hợp lệ, time-to-terminal không draft, backend/UI, offline/live và normal/fault-injection.

### Kế toán C12

Đếm mỗi lần bấm Generate C12 normal theo manifest một lần, kể cả bị từ chối, lỗi, thiếu artifact và timeout. Lượt đã lên lịch nhưng chưa bấm ghi NOT RUN ngoài mẫu số và báo shortfall. Ghi các nhóm loại trừ nhau gồm draft đúng run hợp lệ ≤60s, draft hợp lệ trễ, draft hiển thị sai, không draft có bằng chứng terminal/rejection hoặc đã qua 60s mà chưa render, và lượt thiếu bằng chứng để kết luận. Nếu draft đến muộn sau khi đã quan sát vượt ngưỡng, hoàn tất phân loại thành draft trễ. Báo tổng lượt thử, số có draft hợp lệ, số có draft hợp lệ đúng hạn, số vi phạm 60s đã quan sát, số không draft đã xác nhận, số thiếu chứng cứ, time-to-terminal lỗi, p50/p95/max, draft success rate và deadline compliance rate. Lượt không draft và lượt thiếu bằng chứng ở mẫu số đều không đóng góp tử số.

Với C12 normal bắt buộc, draft quá 60s, invalid draft, từ chối trước admission hoặc terminal không draft đã quan sát là FAIL. Lượt chưa thực hiện, thiếu timestamp hoặc thiếu quan sát là NOT VERIFIED ở AC nếu chưa thấy vi phạm. Fallback hợp lệ hiển thị đúng hạn có thể đạt chỉ số C12, với outcome FALLBACK ghi riêng. [NFR-PERF-01](../../../approved-application-docs/requirements_analysis.md#nfr-perf-01-performance--thời-gian-sinh-kế-hoạch) · [Fixture C12](detail-design.md)

## M5 · Resource Efficiency

| Metric | Công thức hoặc đơn vị |
|---|---|
| Input Tokens, Output Tokens, **Total Tokens** | Tokens/run, Total = Input + Output. Ghi nguồn usage, số call có usage trên số call cần usage và số run thiếu usage. |
| Model Call Count, Tool Call Count, Delegation Count | Calls/run hoặc delegations/run, dùng cùng phép đo M3. |
| Estimated Provider Cost | USD/run, dùng billing hoặc bảng giá áp dụng có nguồn, ngày, model và đơn giá. Thiếu dữ liệu thì unavailable. |
| Peak Concurrent Subagents | Số child invocation thực sự đang active cao nhất trong run, đo riêng với số transport request đồng thời. |
| Token Efficiency | `1000 × allocatedMutableMinutes / TotalTokens` với full AI-path có usage đầy đủ. Loại protected khỏi tử số. DETERMINISTIC và tokens đo được bằng 0 là N/A. Thiếu usage là unavailable. |

## M6 · Reliability and Security

| Metric | Công thức hoặc điều kiện |
|---|---|
| Timeout Recovery Rate | Run timeout có rescue hoặc fallback hợp lệ / mọi run timeout. Báo safe terminal failure riêng. |
| Stale Publication Count, Duplicate Active Revision Count, Unauthorized Access Count | Đếm publication sai snapshot, aggregate có nhiều ACTIVE và đọc/ghi trái quyền thành công trong phạm vi đo. Mục tiêu 0. Ghi audit DB lịch sử và race test thành hai nhóm. |
| Budget Violation Count, Late Candidate Acceptance Count | Đếm vi phạm limits model/tool/delegation/proposal/concurrent child, compute bị mở sau cutoff và candidate muộn được chấp nhận. Mục tiêu 0. |
| Sensitive Data Leakage Count | Số vi phạm quy tắc payload, log, trace và artifact trong các phép kiểm marker. Mục tiêu 0. |
| Receipt/Trace Consistency Rate | Run đối chiếu khớp / mọi run phải đối chiếu theo manifest. Mục tiêu 100%. Đối chiếu run/revision, strategy, outcome, provenance, termination, policy và counters áp dụng. Run thiếu evidence bắt buộc giữ NOT VERIFIED trừ khi đã thấy sai. Ghi riêng expiry trace thu được, thiếu và không đối chiếu được theo giới hạn W6.2-CLOSE-01. Receipt và terminal state của ca expiry vẫn thuộc phép kiểm bắt buộc. |
| Transport Cancellation Compliance | Bằng chứng theo capability và boundary trong T3. Hủy phía client và hủy phía provider có trạng thái riêng. |

Artifact dùng dữ liệu tổng hợp và allowlist trường. Giữ định danh tương quan đã lọc. Loại prompt, response, credentials, title, PII và lịch thô. [D-13](../../../approved-application-docs/system-design/decisions/D-13-data-privacy-lifecycle.md)

## Quy ước kết quả

Các metric in đậm là 12 chỉ số so sánh chính. Runner, JSON/JSONL và báo cáo dùng cùng tên và phiên bản đo. Run có đúng một terminal outcome SUCCESS, PARTIAL, FALLBACK, FAILED hoặc STALE. Ghi pre-admission rejection riêng ở cấp lần thử, nối với C12 và M1 theo mẫu số đã định nghĩa. Nếu run đã được nhận nhưng terminal chưa quan sát được, giữ run trong mẫu số áp dụng và báo thiếu evidence riêng. Giá trị 0 cần có quan sát đầy đủ. N/A dùng khi metric không áp dụng hoặc mẫu số hợp lệ bằng 0, trừ draft validity dùng NOT VERIFIED khi không có draft. Unavailable là dữ liệu đo thiếu. NOT RUN, NOT VERIFIED, FAIL và PASS mô tả trạng thái kiểm chứng. [Điều kiện Gate B](acceptance-criteria.md)
