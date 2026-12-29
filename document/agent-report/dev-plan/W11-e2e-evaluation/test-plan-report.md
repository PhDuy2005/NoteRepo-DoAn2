# Test Plan / Report

## Phase 5.3.1 · Test Plan live

**Thiết kế APPROVED.** Áp dụng [W11-L01/L03/L04](minor-adr.md#phase-531--live-evaluation-design) cùng [amendment W11-L02 C](minor-adr.md#amendment-w11-l02-c) khi được cấp quyền chạy. Phạm vi T07 Product có 15 click C12 trong 120 ô. Dòng T07 chung bên dưới mô tả thiết kế đầy đủ cả Product và matched.

1. **T00.** Khóa route, model, manifest và expected outcome. Xác nhận bảng giá áp dụng hoặc quyết định riêng của owner khi cost **UNAVAILABLE**. Sau khi được phép triển khai, chứng minh hard dispatch limit, stop theo dữ liệu usage/chi phí và fail-closed bằng [targeted dry-run offline](#targeted-test-plan-w11-l02-c). Đối chiếu lại parity E3/E4 và oracle với revision sẽ chạy.
2. **T06.** Theo [amendment W11-03/L03](minor-adr.md#amendment-w11-03l03--approved-skip), đối soát 15 attempt Sol từ evidence hiện có, không chạy lại attempt đã hoàn thành. Bỏ canary Ollama và giữ riêng quota. Áp dụng [ngoại lệ L03 và quyền chạy T07](minor-adr.md#w11-t07-01--quyết-định-mở-t07-sol) cho đợt Sol này.
3. **T07.** Chạy Product theo manifest 120 ô trong phạm vi đã duyệt. Duy trì 12 click C12 product NFR và 3 E3 experimental. Đối soát oracle, deadline, physical dispatch, budget quan sát, pairing và M1–M6 v1. Lưu raw đã lọc theo run trong `.tmp/evidence/w11/<run>/`. Báo cáo calls, token, chi phí và trạng thái từng ô, kể cả shortfall và overshoot. Matched **DEFERRED**.

### Targeted Test Plan W11-L02 C

Dùng app/worker bình thường trong môi trường đánh giá có egress cô lập, proxy campaign và upstream loopback có fault script. Đếm request độc lập tại hai hop và lưu snapshot counter, stop reason, usage gốc theo dispatch ID, peak overlap, timestamps và oracle. Dùng ngưỡng nhỏ trong các ca boundary để chủ động tạo cạnh tranh và overshoot. Kiểm riêng cấu hình giới hạn thật của L02 và thứ tự manifest. Tất cả là phép kiểm dự kiến.

| Test | Kích thích và điều kiện pass | AC |
|---|---|---|
| C-T01 | Cấu hình còn một lượt ở từng cấp attempt, phase và campaign trong ba ca riêng. Dùng barrier trước admission để hai child E4 tới cùng lúc. Một request thực tới upstream, request còn lại bị từ chối. Kiểm biên 0, cap − 1, cap và cap + 1, E0, cancel trước debit và lỗi/cancel sau debit. | C1 |
| C-T02 | Tiêm 503 kèm `Retry-After: 0` trên WORKFLOW, SINGLE_AGENT và MULTI_AGENT. Thêm 429, redirect, auth challenge, disconnect và duplicate ID ở cả hai hop. Đếm từng HTTP nhận được, gồm đích redirect canh gác, và thử gọi upstream trực tiếp. Kỳ vọng tối đa một physical dispatch của lượt đã cấp, redirect/replay/bypass tạo 0 dispatch bổ sung. Kiểm riêng một repair/delegation hợp lệ có ID mới và đi qua cap. | C2 |
| C-T03 | Trong các ca riêng, trả đúng ngưỡng token hoặc cost rồi trả vượt ngưỡng, ở cấp phase và campaign. Có hai child in-flight, usage ngược thứ tự, usage lặp và bill đến muộn. Sau stop, upstream không nhận lượt mới. Tổng sau drain ghi overshoot, coverage và phí billed/ước tính theo dispatch. Thử route Ollama local 0 USD và cấu hình route lệch. | C3/C5 |
| C-T04 | Trả usage thiếu, lỗi định dạng hoặc timeout/cancel có và không có usage gốc. Sau missing usage, kiểm upstream không tăng, late usage chỉ bổ sung evidence. Với rate card thiếu, sai account hoặc thiếu phí bắt buộc, cost **UNAVAILABLE** và live admission giữ đóng khi chưa có quyết định owner riêng. | C4 |
| C-T05 | Chuyển stage trên cùng guard rồi tiêm lỗi counter/trace, route mismatch và kill tiến trình giữa hai dispatch. Sau restart, thử gửi tiếp dưới campaign cũ. Phải giữ cổng đóng và không gửi upstream. Kiểm các ID còn lại **NOT RUN** và evidence đã thu vẫn đọc được. | C5 |
| C-T06 | Chạy C01 E3/E4 khi quota đủ, so snapshot/policy/route, artifact HTTP, lifecycle và oracle. Kiểm compute 55 s, terminal 60 s, fallback an toàn khi block/cancel và không dùng kết quả muộn. Đối chiếu 15 ID Sol, 120 ô Product theo L04, WORKFLOW mặc định và matched DEFERRED. | C6 |

### Phase 5.3.1 · Test Report

[Kết quả T00 offline và blocker](../../dev-note/W11-e2e-evaluation/test-plan-report.md#phase-531--t00-offline-preflight)

[Trạng thái test amendment L02 C](../../dev-note/W11-e2e-evaluation/test-plan-report.md#amendment-w11-l02-c)

T06/T07 live **NOT RUN**. Phase 5.3.1 ghi thiết kế và kiểm kê local, Gate D **NOT VERIFIED**. [T06/T07 offline](../../dev-note/W11-e2e-evaluation/test-plan-report.md#phase-41--t06t07-offline) · [Product offline](../../dev-note/W11-e2e-evaluation/test-plan-report.md#phase-43--product-budget-benchmark)

## Phase 4.3 · Test Plan

Chạy product T07 offline theo [amendment W11-02 A](minor-adr.md#w11-02-a--amendment-phase-43--approved-c). Giữ thứ tự theo seed 19377 và theo dõi mỗi ô đúng một lần. Chạy 15 ô C12 qua Chromium và dùng đúng run/revision phát sinh từ từng click. Mỗi workload giữ ba lượt E0 để so với E1–E4 trong cùng block. Matched, canary và live nằm ngoài lượt chạy này. [Test Report](../../dev-note/W11-e2e-evaluation/test-plan-report.md#phase-43--product-budget-benchmark)

[Chỉ mục W11](../W11-e2e-evaluation.md)

## Test Plan

Theo [chiến lược đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md), [NFR](../../../approved-application-docs/requirements_analysis.md), [baseline](evidence.md) và [thiết kế W11](detail-design.md). Mỗi lượt dùng thư mục mới `.tmp/evidence/w11/<run>/` cho manifest, fixture, trace đã lọc, XML, capture trình duyệt, kết quả oracle và bảng tổng hợp. DB/cache riêng dưới `.tmp/`. Chỉ dùng tài khoản giả lập, cấu hình bí mật qua môi trường.

### Các bước và kết quả mong đợi

| ID | Thực hiện | Quan sát |
|---|---|---|
| T00 | Kiểm kê Gate A–C, test bị skip và các quyết định [ADR](minor-adr.md). Khóa manifest, kiểm parity E3 theo [thiết kế](detail-design.md), dry-run offline, dựng lại hai lần. | Hash trùng, oracle chạy độc lập, đối soát đủ số ô. Chưa đạt parity thì chưa chạy T07. Trước live chốt model, cap tài nguyên và trần chi phí. |
| T01 | E01–E10 kiểm chia phiên, hợp lịch bận, chạm biên, deadline, cap, gap, priority và residual. E11 không có task, E12 không còn capacity. | Phân biệt 422 không tạo run với draft rỗng có cảnh báo. Đối chiếu BR-PLAN-001–008 bằng timeline từng phút và liệt kê lịch nhỏ. Thử hai phía mốc 30/180 phút, gap 15 phút và deadline. |
| T02 | E13–E16 timeout, 429, JSON/ID sai, review sai, cạn repair. E17–E20 Generate khi đã Active, sửa input giữa run, Apply cũ và Apply đồng thời. | Kiểm từng nhánh PARTIAL có candidate đã kiểm, fallback đã validate, safe failure và stale. Chỉ một Active. Chạy thêm queue chậm, retry, lỗi Critic, cancel, kết quả ở hai phía mốc 55/60s, terminal bất biến. |
| T03 | E21–E22 manual override, xác nhận sai/cũ và CRUD. E23–E25 duplicate, partial 25 phút, missed, unreported, ongoing. E26–E27 pin bình thường và xung đột. E28–E29 hai owner và prompt giả trong tên task. | Đối chiếu BR-USER-001–005, BR-PROGRESS-001–004. Audit gắn fingerprint và revision, manual không trừ effort. Cấm ghi đè AI. Kiểm 404 và không đổi DB, kiểm payload, tools, context, candidate, log, trace và export. Tool lạ bị từ chối. |
| T04 | Trình duyệt với backend và MySQL thật. Tạo hồ sơ, lịch lớp và việc làm, môn, task → Generate → xem draft, cảnh báo, lý do → Apply → chỉnh và pin → check-in → Replan → xem diff → Apply → reload. | Chụp UI, API và trạng thái persisted trước/sau. E30 đọc lý do cũ và mới sau sửa tay hoặc đổi sở thích, so từng claim với facts đúng revision. Thêm nhánh pin xung đột và bỏ draft, Active giữ nguyên. |
| T05 | Đo theo bảng NFR bên dưới, tách tải lạnh, warm-up và mẫu chính. | Ghi thiết bị, browser, mạng, cấu hình, cỡ mẫu thực và từng lần lỗi. Không dùng thời gian automation làm thời gian sinh viên. |
| T06 | Canary Sol cho tool round trip, malformed arguments, concurrency, timeout/cancel. Ollama SKIP theo W11-03/L03. | Kiểm từng capability qua request/response đã lọc. Skip hoặc chưa quan sát được là NOT VERIFIED. Lỗi quan sát được ghi FAIL. Báo riêng từng họ, chỉ xét Sol cho T07 Product. |
| T07 | Chạy [ma trận E0–E4](detail-design.md) offline rồi live khi được phép. Khóa 3 lượt mỗi ô, gồm 30 click C12 normal trên browser thật mỗi nhóm. Theo [R01](minor-adr.md), tách 12 product NFR (3 × E0/E1/E2/E4 product) và 18 experimental (3 E3 product + 15 matched). | Đối soát timeline, publication, trần chung model calls, tổng token và deadline của matched, tách riêng product. Tính lại metric từ artifact đã lọc. Báo cặp thiếu, lỗi, overlap, quota, chi phí và giới hạn. |
| T08 | Demo local giữ FE/BE/DB chạy, ngắt provider bằng cấu hình test trước khi có candidate, Generate với fixture đủ slot. | UI thông báo nguồn dự phòng, oracle xác nhận draft W5, Active chỉ đổi sau Apply, reload giữ kết quả. Thử thêm fallback không hợp lệ phải dừng an toàn. Khôi phục cấu hình sau demo. |
| T09 | Chạy tích hợp bổ sung và hồi quy trên SHA cuối. Đối chiếu [AC01–08](acceptance-criteria.md), lập ma trận bằng chứng và khuyến nghị về WORKFLOW. | Ghi gate riêng, lý do từng thiếu sót, ảnh hưởng sửa lỗi đến kết quả cũ. Không tự đổi cấu hình mặc định. |

**Tích hợp bắt buộc ở T09.** Nâng MySQL V2 → latest có user và kiểm dữ liệu. Chạy đồng thời check-in với Replan/Apply, archive có allocation tương lai và giữ lịch sử, cùng key khác payload, kill worker rồi restart, đổi deadline/effort sau proposal, sửa provenance override được bảo vệ, reservation hai tuần theo D-06, kiểm quyền gọi thẳng service và thử guard từ chối datasource sai bằng cấu hình giả an toàn. Kiểm tra cả giao dịch rollback, không ghi trùng và không trừ reservation thành actual. Đối chiếu [decision register](../../../approved-application-docs/system-design/08-decision-register.md).

### T05 · Ma trận NFR

| NFR | Phép đo và tiêu chí | Nguồn |
|---|---|---|
| USAB-01 | Giữ mục tiêu dưới 5 phút từ khi sinh viên có sẵn đầu vào yêu cầu lập lịch đến khi Apply được xác nhận. Theo [quyết định của owner](minor-adr.md), W11 không tổ chức đo với sinh viên. Nếu thiếu bằng chứng trực tiếp, ghi NOT VERIFIED. | T04–05 |
| USAB-02 | Quan sát weekly time-grid phân biệt màu lớp, việc làm, session, trạng thái xử lý và kết quả. | T04–05 |
| PERF-01 | [C12 normal](detail-design.md) Generate 10 môn/25 task. Đo click→render đúng run/revision và acceptedAt→terminal riêng, kiểm queue, SSE/polling và giới hạn 55/60s. Áp dụng [AC07](acceptance-criteria.md) cho 12 lượt product NFR. Báo 18 lượt experimental riêng, không thay thế hoặc làm thay đổi kết luận PERF-01. | T02/05/07 |
| PERF-02 | Từng click check-in hoàn thành hoặc cập nhật tiến độ đến xác nhận hiển thị dưới 500ms, không dừng ở optimistic update. | T04–05 |
| REL-01 | Đóng/mở lại, reload, race và restart giữ đúng plan, progress, không nhân đôi. | T02–04/09 |
| AI-01 | 100% draft đúng hard rules, 0 publish sai, ngoại lệ manual có audit. | T01–03/07 |
| AI-02 | Lỗi provider, rescue, fallback hoặc fail an toàn, deadline và late result đúng chính sách. | T02/06/08 |
| EXPL-01 | Áp dụng rubric bên dưới cho lời giải thích phân bổ E30 theo revision, tách khỏi tóm tắt tuần và thông báo thiếu dữ kiện. | T04/09 |
| PRIV-01 | Đối chiếu dữ liệu tối thiểu và redaction trên từng kênh T03 cả khi có lỗi. | T03/06/07 |
| MAINT-01 | Kiểm dependency và review thay strategy/provider, tách orchestration, query chỉ ở repository interface theo [AGENTS](../../../../AGENTS.md). | T09 |

### T05/T07 · Kiểm tra phép đo trước khi tổng hợp

- Theo [M4 v1](../W6.5-initial-evaluation/metrics-specification.md), mẫu 10, 20, 30, 40 ms phải cho p50 = 25 ms, p95 = 38,5 ms và max = 40 ms. Kiểm thêm mẫu rỗng, một phần tử và giá trị lặp. Chỉ làm tròn khi hiển thị.
- Kiểm [kế toán C12](detail-design.md) bằng dữ liệu tổng hợp riêng. Với 6 click gồm 2 đúng hạn (một FALLBACK đúng 60s), 1 trễ, 1 sai revision, 1 reject và 1 mất capture, kỳ vọng 3/6 draft hợp lệ, 2/6 đúng hạn và FAIL. Thêm lượt chưa bấm phải tăng shortfall, giữ mẫu số 6. Kiểm riêng terminal không draft, timeout rồi render trễ và lỗi trước admission. Nếu chỉ thiếu timestamp và các lượt khác đều đạt thì NOT VERIFIED.

### T04/T09 · Rubric NFR-EXPL-01

Khóa danh sách mẫu trước khi đánh giá. Với từng lời giải thích, lưu ID, revision, văn bản đã lọc, phiên bản template, facts, kết quả từng tiêu chí và đường dẫn bằng chứng. Kiểm tiếng Việt 20–60 từ, 1–2 câu và đối chiếu [oracle W10](../W10-explanation/test-plan-report.md).

| Tiêu chí | Bằng chứng cần đối chiếu cho từng mẫu |
|---|---|
| Tiếng Việt tự nhiên | Câu hoàn chỉnh, dùng từ và trật tự câu tự nhiên, không lộ mã hoặc ghép cụm gượng ép. Đối chiếu nguyên văn và nhận xét về cách diễn đạt. |
| Dễ hiểu | Người đọc diễn giải đúng lý do xếp phiên, không nhầm mốc thời gian hoặc đối tượng. Đối chiếu lời diễn giải với lý do thực, ghi nhận cả hiểu sai. |
| Có ý nghĩa | Nêu được căn cứ cụ thể giải thích lựa chọn, tránh lặp lại tên phiên hoặc giờ học mà không giải thích. Đối chiếu nội dung và phản hồi hữu ích nếu có. |
| Đúng trọng tâm | Lý do gắn với thời gian, deadline hoặc ưu tiên thực sự liên quan đến phiên, không thêm lý do ngoài phạm vi hay buộc nêu yếu tố không có bằng chứng. |
| Factual grounding | Tách mọi mệnh đề, kể cả số liệu, so sánh và quan hệ nhân quả. Đối chiếu snapshot, allocation và facts đúng revision với oracle độc lập M01/M06. Chỉ ghi có căn cứ khi truy được nguồn cho từng mệnh đề. |

Chỉ tái dùng [E30 W10](../../dev-note/W10-explanation.md) và [T11](../../dev-note/W10-explanation/t11/ket-qua.md) khi ánh xạ được mẫu, nguyên văn, template, facts và revision tương đương. Ghi rõ phạm vi tương đương theo từng tiêu chí. Không tuyển thêm người, không chấm lại M11, không điền điểm thiếu hay suy từ điểm hữu ích sang độ tự nhiên. Giữ M10 report-only NOT VERIFIED và T11 COMPLETED_WITH_LIMITATIONS (một nội bộ, một độc lập, bộ B chưa chạy). Báo riêng số mẫu có bằng chứng, thiếu và mâu thuẫn theo tiêu chí và nhóm người đọc. Áp dụng [AC07](acceptance-criteria.md) kể cả khi không có mẫu tương đương.

### Lệnh hồi quy dự kiến

Theo [W10](../../dev-note/W10-explanation/test-plan-report.md), chuẩn bị MySQL test cô lập, UTC và JWT test. Chạy từ root bằng PowerShell, kiểm exit code từng lệnh và đếm skipped từ XML trước khi kết luận.

```powershell
Push-Location BE/EduMate/EduMate
.\gradlew.bat --no-daemon clean check bootJar --console=plain
Pop-Location
python -m unittest discover -v -s BE/EduMate/EduMate/src/test/e30
npm.cmd --prefix FE test -- --maxWorkers=2
npm.cmd --prefix FE run build
```

Các lệnh trên chỉ là hồi quy nền. T00 phải ghi riêng lệnh runner W11, migration opt-in, browser và canary theo công cụ thực có trước khi chạy. CI mặc định offline.

## Test Report

[Báo cáo W11 và lệnh thực tế](../../dev-note/W11-e2e-evaluation/test-plan-report.md). Kết luận gate theo [AC](acceptance-criteria.md).

[Test Report Phase 5.1 · T09 Final Integration offline](../../dev-note/W11-e2e-evaluation/test-plan-report.md#phase-51--t09-final-integration-offline)

[Test Report Phase 4.1 · T06/T07 offline](../../dev-note/W11-e2e-evaluation/test-plan-report.md#phase-41--t06t07-offline)
