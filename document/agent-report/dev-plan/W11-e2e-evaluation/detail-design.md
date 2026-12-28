# Detail Design · Thiết kế đề xuất

## Amendment W11-L02 C

**Đề xuất tối thiểu, chờ review.** Một campaign runner có một proxy outbound trong môi trường đánh giá riêng. Chỉ proxy có egress và credential tới route đã khóa theo L01. App và worker chỉ truy cập proxy. Runner khóa campaign ID, stage, manifest/attempt ID, route/account/model và policy/cap thực tế trước khi mở cổng. Một tiến trình giữ bộ đếm qua các phase và giữa các lần cấp quyền. Nếu tiến trình mất trạng thái, campaign kết thúc. [Quyết định C](minor-adr.md#amendment-w11-l02-c) · [Baseline HTTP](evidence.md#amendment-w11-l02-c)

1. **Admission và gửi.** Tại điểm chuyển giao cuối ngay trước transport outbound one-shot, dùng một critical section để kiểm trạng thái campaign, khóa route/attempt, deadline, ngưỡng đã quan sát, quota từng cấp và ID lượt model duy nhất. Tăng đồng thời ba bộ đếm dispatch rồi chuyển ngay cho transport, với cùng thứ tự tuyến tính như thao tác dừng. Tránh cấp trước một lô hoặc xếp hàng request đã debit. Request đã hủy trước admission không được gửi. Sau debit, cancel hoặc send không rõ kết quả vẫn tính quota. Dùng cùng phép kiểm cho hai child E4 mà vẫn cho phép outbound overlap sau admission. Hết quota attempt chặn request của attempt đó. Chạm cap phase/campaign khóa dispatch mới và giữ shortfall.
2. **Một lượt model, tối đa một lần gửi.** Tạo ID ổn định cho từng lượt model từ app và giữ nguyên nếu HTTP client lặp request. Chặn ID đã debit trong bộ nhớ, đồng thời khóa SDK retry, transport replay, redirect và status/auth follow-up ở cả hai hop. Outbound client chỉ gửi một lần và trả lỗi/thành công về caller, kể cả `503 + Retry-After: 0`. Nếu phát hiện replay, mất khả năng kiểm đếm hoặc đường egress ngoài cổng, khóa campaign. Repair/delegation của strategy dùng lượt model mới và vẫn qua guard. T00 phải chứng minh số HTTP thực nhận bằng observer độc lập tại cả ingress và upstream.
3. **Usage và phí.** Trích usage gốc tại proxy trước khi chuyển response hoặc áp fault canary. Ghép theo dispatch ID, ghi một lần và cộng tổng phase/campaign trong cùng critical section với admission. Ở completion, nếu thiếu input/output hợp lệ hoặc upstream cancel/timeout chưa rõ usage thì ghi unknown, khóa dispatch mới và giữ evidence nếu usage đến muộn. Đối với route trả phí, áp rate card đúng account gồm phí bắt buộc. Trong tổng quan sát, phí đã đối soát thay thế ước tính của cùng dispatch, phần còn lại giữ ước tính tạm. Báo riêng phí billed và độ đầy đủ khi quyết toán. Nếu mất căn cứ tính chi phí, ghi **UNAVAILABLE** và đóng cổng theo L02 C. Nếu owner đã cấp ngoại lệ cho giai đoạn cụ thể thiếu rate card, ghi bằng chứng quyết định và phạm vi được phép trong manifest, báo ngưỡng USD chưa đánh giá được, vẫn thực thi hard dispatch limit và giám sát usage. Nếu dữ liệu quan sát kích hoạt stop, giữ dấu dừng dù đối soát sau drain làm tổng thay đổi. Với timeout do proxy tiêm, lưu usage gốc nếu đã nhận trước khi stall phía client.
4. **Stop và mất trạng thái.** Ghi stop reason, thời điểm, số đã debit, in-flight, tổng quan sát và ID chưa xác minh. Giữ bằng chứng đã ghi trong thư mục run. Evidence chỉ phục vụ audit. Khi mất tiến trình, trace kiểm cap hoặc trạng thái bộ đếm, chặn egress, kết thúc campaign và giữ các lượt còn lại **NOT RUN**. Restart khởi động với cổng đóng và cần owner quyết định riêng cho một campaign khác. Run đã nhận vẫn qua fallback, oracle và rào 55/60 s theo cấu hình đã khóa.

[Tiêu chí nghiệm thu](acceptance-criteria.md#amendment-w11-l02-c) · [Targeted Test Plan](test-plan-report.md#targeted-test-plan-w11-l02-c)

[Chỉ mục W11](../W11-e2e-evaluation.md)

Căn cứ [chiến lược đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md), [D-14–17](../../../approved-application-docs/system-design/08-decision-register.md), [corpus W6.5](../W6.5-initial-evaluation/detail-design.md) và [baseline](evidence.md). Áp dụng [W11-01–03, phương án A](minor-adr.md).

## 1. Khóa đầu vào

- Manifest có SHA, trạng thái tree, schema/migration, hash fixture và expected properties, múi giờ, Clock, seed, phiên bản rule/prompt/tool/schema, provider/model và tham số, policy hash, cap, máy, DB, mạng, trình duyệt. Dùng dữ liệu tổng hợp, hai owner độc lập. Seed bằng API, dựng lịch sử qua Apply, edit và check-in. Tách DB test với dữ liệu thật.
- Tách ba tập. **Correctness** dùng E01–E30 và tích hợp, gồm fault có kiểm soát. **So sánh** lấy biến thể hợp lệ C01–C06 và hai workload 10 môn/25 task, một Generate chính là **C12 normal** của W6.5 với nhiều lịch bận lặp, deadline khác nhau và protected rows khi fixture hỗ trợ, một Replan có thêm pin, actual, lịch sử và reservation tuần khác. **Capability** tách theo provider. Kiểm tra hash nghiệp vụ trước từng lượt sau khôi phục dữ liệu, gồm thứ tự ID phá hòa. Sai hash thì ghi lỗi ghép cặp.
- Chạy đường enqueue → worker → strategy → verifier → persistence → đọc lại bằng API và đối chiếu UI khi đo NFR. Dùng đồng hồ đơn điệu đo thời lượng, cố định thời gian nghiệp vụ cho fixture mà vẫn cho deadline trôi thực. Oracle khác mã production tính lại khoảng, cap, remaining, vector và tập protected từ đầu vào gốc. So sánh cả candidate được chấp nhận lẫn draft đã hiển thị. Đưa lỗi có chủ ý vào từng rule để chứng minh oracle bắt được.

## 2. Bốn strategy, năm cấu hình

| Nhánh | Bằng chứng tối thiểu |
|---|---|
| E0 DETERMINISTIC | W5 trực tiếp, 0 model call, giữ cả vector tham chiếu |
| E1 WORKFLOW | Các bước điều phối do code chọn, đề xuất và repair nếu có |
| E2 SINGLE_AGENT | Chuỗi chọn tool, kết quả, submit của agent thật |
| E3 MULTI_AGENT tuần tự | Supervisor chọn việc động. Thực thi từng job theo ordinal trong batch, không giao thời gian transport |
| E4 MULTI_AGENT cho phép song song | Dùng scheduler sản phẩm, tối đa hai child đồng thời. Ghi quyết định, job, candidateRef giả danh và thời điểm gửi/kết thúc |

E3 chỉ thay executor trong harness, một worker có hàng đợi đủ chứa batch và submit bất đồng bộ. Giữ admission cả batch, quota, snapshot, context riêng, timeout và thứ tự gom kết quả. [Mã submit và latch](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/MultiAgentPlanningStrategy.java#L249) mở latch sau submit, nên tránh chạy inline. Kiểm tra parity bằng cùng script hai job trên cùng candidate, gồm cancel, reject, hoàn permit và late result. Phải đạt parity trước benchmark T07.

Với hai transport Planner/Critic cùng batch, overlap = max(0, min(end) − max(start)). Lưu cả số batch đủ điều kiện, được chọn và overlap dương. E4 không chọn song song vẫn nằm trong mẫu E4. Critic tùy chọn. Chỉ kết luận có chạy song song khi có trace chứng minh. Không ép nhánh live, không phân nhóm lại sau khi thấy kết quả.

## 3. Ghép cặp và ngân sách

- Khóa block theo fixture hash, repetition, provider/model, budget và phiên bản đo. Xoay thứ tự E0–E4 theo seed, chạy từng lượt riêng, giữ cùng môi trường, tách warm-up. Báo chênh lệch từng cặp so với E0 và E4 so với E3, số cặp đủ/thiếu và lý do. Kết quả chỉ mô tả mẫu đã đo.
- **Product** dùng cap thực tại enqueue của từng strategy. **Matched** dùng cùng deadline và cùng trần model calls và tổng token cho E1–E4, giữ giới hạn an toàn từng vai trò, ghi riêng tool và delegation. Chọn cap chung khả thi qua dry-run offline trước khi xem điểm live. Kiểm tra reserve nguyên tử trước dispatch và đối soát usage. Không thể cưỡng chế hoặc đối soát thì đánh dấu thiếu bằng chứng matched. E0 luôn 0 call. Không dùng budget nghiên cứu online.
- Cả hai dùng mốc acceptedAt, queue và retry chung 55s compute, 5s cuối dành cho kết thúc, cấm publish sau 60s. Mỗi nhóm được chọn phải chạy 8 fixture × 2 budget × 3 lượt × 5 cấu hình = **240 lượt mỗi nhóm provider/model**, gồm 192 lượt yêu cầu kiến trúc AI và 48 đối chứng E0. Đây là số run dự kiến, chưa gồm warm-up, canary và lượt đo UI bổ sung. Số request tính phí phụ thuộc từng run. Dừng theo trần đã duyệt và giữ ô thiếu.

## 4. Sổ đo và cách đọc

Áp dụng [M1–M6 v1](../W6.5-initial-evaluation/metrics-specification.md) với [quyết định W6.5](../W6.5-initial-evaluation/minor-adr.md). Khóa công thức, thứ tự báo cáo và cách làm tròn trước T07. Không tính điểm tổng.

1. Mỗi attempt có ID, block, requested/actual, admission, run ID nếu có, timeline, first candidate, verdict theo rule, repair theo vòng, provenance, terminal, publication, revision, Oracle và đường dẫn capture đã lọc. Đối soát planned → attempted → accepted → terminal → published → rendered. Ghi riêng reject trước enqueue, mất trace và timeout.
2. **Raw AI** báo valid lần đầu trên số lượt có first candidate cùng tỷ lệ thiếu candidate trên run AI accepted. **Sản phẩm** báo draft hợp lệ kể cả rescue/fallback. **Kiến trúc** chỉ đếm SUCCESS đúng strategy, đủ trace và draft hợp lệ trên mọi accepted tương ứng. Báo SUCCESS/PARTIAL/FALLBACK/FAILED/STALE riêng, để lộ run chưa terminal. E0 không có raw AI.
3. Xuất phút phân bổ và demand đủ điều kiện, capacity, phút thiếu, vector đầy đủ theo deadline tăng, importance giảm, ID tăng, vị trí khác đầu tiên so với W5, tỷ lệ phút trong sở thích và fragmentation. Giữ ngưỡng W5 đã chốt. Không suy tối ưu từ heuristic. Chỉ đo chất lượng draft khi có draft và công bố số thiếu.
4. Báo calls, tool, delegation, token vào/ra và chi phí khi có dữ liệu tính phí. Thiếu usage/cost ghi UNKNOWN. Theo [M4 v1](../W6.5-initial-evaluation/metrics-specification.md), sắp mẫu tăng dần từ vị trí 1, tính hạng `h = 1 + (n−1)p` với p = 0,50 hoặc 0,95. Nội suy tuyến tính `x[floor(h)] + (h−floor(h)) × (x[ceil(h)] − x[floor(h)])`. Max là x[n]. Báo n, đơn vị, nhóm, số thiếu và số vi phạm. n = 1 dùng chính giá trị đó, n = 0 không tính phân vị. Mẫu nhỏ chỉ mô tả. Tách backend/UI, offline/live, normal/fault, draft hợp lệ và time-to-terminal không draft. Từ chối trước admission đo click→error riêng. Mẫu số 0 cho gate là NOT VERIFIED.

## 5. C12 normal · Generate trên trình duyệt thật

Theo [T5/T8 và khối lượng W6.5](../W6.5-initial-evaluation/test-plan-report.md) và [kế toán C12 v1](../W6.5-initial-evaluation/metrics-specification.md#kế-toán-c12), trong 240 lượt mỗi nhóm provider/model, **30 lượt C12 bắt buộc** gồm 3 lượt × E0–E4 × 2 budget. Báo riêng 12 lượt product tương ứng bốn strategy W6.5 (E0, E1, E2, E4), 3 lượt product E3 và 15 lượt matched. E0 chạy lại trong mỗi block. Replan, warm-up, canary, offline và fault-injection tách riêng, không bù ô thiếu.

- Trước chạy khóa manifest từng lượt, build, hash, browser, clock và cửa sổ theo dõi terminal/render kể cả sau 60s. Đo từ GenerateClickedAt đến DraftRenderedAt bằng đồng hồ đơn điệu trong browser, gắn click với run ID và revision qua receipt/API, đối chiếu nội dung render bằng oracle. Tách TerminalAt − AcceptedAt theo clock server tương thích. Không thay timestamp render bằng SSE hay thời điểm API trả về.
- Mỗi click normal trong manifest tính đúng một lần, kể cả reject, lỗi, timeout hoặc mất artifact. Phân vào đúng một nhóm gồm draft đúng run và hợp lệ ≤60s, hợp lệ trễ, hiển thị sai, không draft đã xác nhận (reject, terminal không draft hoặc quan sát quá 60s chưa render), thiếu chứng cứ. Nếu sau đó thấy draft hợp lệ trễ thì chuyển nhóm, giữ một click. Lượt chưa bấm là NOT RUN ngoài mẫu số, ghi shortfall. Không xóa lượt lỗi khi chạy lại.
- Báo từng ô và tổng số click, số từng nhóm, vi phạm 60s quan sát được, thời gian chờ, time-to-terminal lỗi, p50/p95/max. Draft Success Rate = số draft hợp lệ kể cả trễ / mọi click. On-Time Draft Rate = số draft hợp lệ đúng hạn / mọi click. Deadline Compliance Rate = run thỏa mọi invariant thời hạn áp dụng / run đủ chứng cứ để kiểm, báo riêng số thiếu và vi phạm đã thấy. FALLBACK hợp lệ đúng hạn được tính cho C12, ghi riêng outcome và không tính là AI thành công. Theo [R01](minor-adr.md), tính riêng các chỉ số cho 12 lượt product NFR và 18 lượt experimental. Chỉ 12 lượt product E0/E1/E2/E4 quyết định [AC07 PERF-01](acceptance-criteria.md). Giữ nguyên điều kiện deadline của mọi lượt.

## 6. NFR-EXPL-01 · Đối chiếu bằng chứng

Áp dụng [rubric T04/T09](test-plan-report.md) cho từng lời giải thích đúng revision. Tách độ tự nhiên của tiếng Việt, mức dễ hiểu, ý nghĩa, trọng tâm và căn cứ từng mệnh đề. Giữ [giới hạn W10](evidence.md), chỉ dùng lại bằng chứng tương đương, không tuyển thêm người. Thiếu bằng chứng thì áp dụng [AC07](acceptance-criteria.md).
