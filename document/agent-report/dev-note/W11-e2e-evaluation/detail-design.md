# Detail Design

## Phase 5.3.5

[Bộ tổng hợp](phase-5-3-5/build.cjs) ghép ID và hash nghiệp vụ để xác nhận cùng ma trận. Mỗi nhóm tính riêng theo cấu hình yêu cầu, giữ cả outcome thực. Mẫu số từng phép đo phụ thuộc bằng chứng sẵn có. Không điền giá trị thiếu từ lượt khác. Ghép theo danh sách [cặp đã đăng ký](p43-product/paired-deltas.jsonl), loại chênh lệch khi khác tài khoản và giữ lý do trong [bảng chi tiết](phase-5-3-5/deltas.csv). [Định nghĩa cột và giới hạn](phase-5-3-5/README.md).

## Amendment W11-L02 C

[Harness Node](../../../../scripts/w11-campaign/guard.cjs) giữ một campaign đã khóa trong một tiến trình. Manifest xác định model, phase, attempt, deadline và cap. Guard tuần tự hóa bước kiểm ID, hủy, deadline và quota với việc tăng cả ba counter và chuyển request sang HTTP trong cùng lượt event loop. Phase mở theo thứ tự manifest, giữ nguyên tổng campaign. Fixture có barrier riêng trước admission để tạo tranh chấp có kiểm soát.

Caller cấp UUID khi tạo lượt model. Proxy ghi nhớ ID đã debit và khóa campaign nếu nhận lại ID đó. Mỗi hop dùng một kết nối HTTP/1.1 riêng, với hostname cố định và response proxy chỉ chuyển status/body. Caller hủy kết nối có thể hủy request upstream, còn debit đã ghi được giữ.

Trong [probe Docker](../../../../scripts/w11-campaign/isolation.ps1), caller và proxy dùng bridge nội bộ cô lập. Upstream chỉ bind loopback trong namespace của proxy. Caller kết nối được tới cổng proxy trên bridge. Harness chỉ hỗ trợ route loopback offline. Việc nối app/worker, xác minh route/account của provider và thực thi T06/T07 cần được kiểm chứng riêng. [Kết quả](test-plan-report.md#amendment-w11-l02-c)

[Resource monitor](../../../../scripts/w11-campaign/resources.cjs) đọc usage gốc trước khi trả response hoặc stall caller. Nó ghép usage và billing theo dispatch ID, giữ input/output và các tổng USD theo phase/campaign bằng số nguyên. Billed thay estimate của cùng ID. Snapshot tại stop giữ bộ đếm và danh sách các ID đang xử lý, thiếu usage hoặc chưa đối soát. Snapshot sau drain phản ánh số liệu bổ sung và phần vượt ngưỡng. Rate card ràng theo route/account/model, có khai báo phí bắt buộc. Ollama áp 0 USD cho binding còn hiệu lực tới upstream loopback đã xác minh.

[Controller](../../../../scripts/w11-campaign/campaign-process.cjs) cấp quyền offline một lần qua IPC. Khi worker mất, audit JSONL giữ dữ liệu đã ghi và worker khởi động mới ở trạng thái đóng. Controller từ chối cấp lại cùng campaign ID trong cùng tiến trình. [Runtime manifest](l02-c/runtime-manifest.json) khóa ID/thứ tự, cap, ngưỡng, deadline, options và fingerprint nguồn. Binding offline dùng `acceptedAt` từng attempt và route loopback đã khai báo. Template hiện có `executionReady: false` và `liveAuthorized: false`.

Suite `Campaign` cấp binding HTTP riêng cho từng lượt Java ở WORKFLOW và native transport. Binding kiểm method và URL proxy, cấp UUID mới ở mỗi lượt model, gắn UUID xuyên qua hai hop và dùng request body one-shot. Ba bộ quan sát đối chiếu độc lập ID Java, ingress và upstream. Call Java vẫn đăng ký với execution context để giữ cancellation hiện hành. Binding dùng trong suite offline và phép thử SDK trong Docker.

Controller khởi động với session mới. Grant của controller cũ không khớp session và bị từ chối, kể cả sau khi mất bộ nhớ. Khi nhận lỗi ngoài probe, proxy ghi usage gốc trước khi khóa campaign. Ngoại lệ status fault phải được khai báo theo attempt trong manifest. Audit JSONL ghi bằng chứng và không tham gia cấp lại grant.

## Phase 5.3.1 · T00 offline preflight

Phần durable ledger/reservation bên dưới ghi phương án A đề xuất tại T00. Owner đã chọn C. [Thiết kế áp dụng theo amendment](../../dev-plan/W11-e2e-evaluation/detail-design.md#amendment-w11-l02-c)

- **Manifest đã khóa.** Chạy theo thứ tự bảng L03, repetition 1–3 trong mỗi probe. C01 Generate dùng oracle độc lập và vector `[60]`. E3/E4 topology dùng cùng candidate đã verify và cùng lệnh Supervisor có kiểm soát. Probe timeout stall Planner đầu tiên sau khi proxy gửi upstream, trước khi có candidate đã verify, với expected terminal `FALLBACK`. E2 giữ 12 dispatch/attempt, E3/E4 giữ 20. Tổng cap của 15 attempt là 252, đồng thời chịu trần cấp T06 và campaign. [Manifest](t00/canary-manifest.json)
- **Đề xuất A tại T00.** Dùng proxy/runner riêng cho campaign làm cổng outbound duy nhất. Cô lập egress của app để mọi đường E1–E4 đi qua proxy. Pin route/model/account. Kiểm tra từng physical dispatch và tắt SDK retry, transport retry, redirect và HTTP follow-up. Khi proxy sửa response cho canary, ledger ghi usage gốc trước khi sửa.
- **Giao dịch đề xuất.** Tạo một reservation bền vững theo ID dispatch trước khi gửi. Kiểm calls, cận input+output và chi phí tối đa trong cùng giao dịch, đồng thời ở cấp attempt, phase và campaign. Tính tiền theo đơn vị nguyên, làm tròn lên theo rate card. Giữ nguyên reserve nếu trạng thái gửi chưa rõ, cancel, timeout hoặc thiếu usage/billing. Đối soát idempotent, chỉ trả phần token/USD dư sau khi có căn cứ, giữ call đã gửi. Nếu ledger lỗi, bound thiếu, request vượt cap hoặc route lệch, từ chối trước upstream và ghi các lượt còn lại theo L02. Nếu usage/charge vượt reserve, đóng campaign và đối soát in-flight. Sau restart, khôi phục stop state và mọi reserve chưa đối soát.

## Phase 5.1 · T09 Final Integration offline

`FinalIntegration` dùng harness MySQL cô lập của W11. Hai ca D-06 đi qua enqueue, worker, oracle độc lập, Apply và đối soát DB. Ca owner gọi trực tiếp `PlanningCommandService` và so receipt của cả hai owner với snapshot trước lệnh. Các ca hiện có giữ cấu hình strategy và fixture của lượt gốc khi đối soát được tính tương đương. [Ma trận](test-plan-report.md#phase-51--t09-final-integration-offline)

## Phase 4.3 · Product Budget Benchmark

Dùng fixture và transport loopback Phase 4.1. Mỗi ô có owner riêng. C12 đi qua Vite và Spring HTTP từ click Generate, còn 105 ô đi qua MockMvc. Harness gọi worker sau admission, dùng đồng hồ server neo vào phút fixture và trôi theo thời gian đơn điệu trong lúc đo. Chromium đo click → khung Draft đầu tiên sau khi mở “Xem bản nháp”. ID khớp giữa UI, API, DB và oracle độc lập. E3 dùng một executor child, E4 dùng executor sản phẩm. Script trả allocation theo W5 và usage cố định. Số đo mô tả đường thực thi offline. [Evidence](evidence.md#phase-43--product-budget-benchmark)

## Phase 4.2 · Thiết kế đề xuất cho matched budget

Thiết kế lịch sử cho [W11-P4-01 và W11-P4-02](minor-adr.md#phase-42--matched-budget). Phạm vi triển khai của lượt này là validation C12. Negative `renderMs` được xử lý như timestamp không hợp lệ, vẫn giữ click trong mẫu và giữ các tín hiệu timeout, lỗi draft và deadline độc lập.

1. Chỉ runner experimental chọn matched tường minh. Khóa cùng bộ cap và định danh adapter/model cho mỗi ô E1–E4, tạo ledger mới cho từng claim. Product tiếp tục dùng `PlanningBudgetLimits` và default `WORKFLOW`. Giữ giới hạn tool, proposal và delegation của từng kiến trúc. Tách số model grants của strategy khỏi số dispatch thực tế khi đối soát.
2. Trước mỗi dispatch có thể đến provider, adapter xác nhận cận trên input của payload hoàn chỉnh và output cap có hiệu lực. Dưới cùng một khóa, kiểm claim còn mở, còn hạn, còn model call và đủ token cho cả cận trên. Cấp đồng thời một call và một reservation theo invocation ID, hoặc từ chối cả hai. Supervisor và các child dùng chung ledger. Cấu hình transport để mọi dispatch matched đều được hạch toán.
3. Đối soát đúng một lần theo ID dispatch. Khi nhận input/output đầy đủ, hợp lệ và trong cận, ghi actual và chỉ giải phóng phần token chênh lệch. Giữ cả call và đủ reservation nếu request có thể đã gửi mà lỗi, hủy hoặc thiếu usage. Chỉ hoàn call và reservation khi transport chứng minh chưa dispatch. Provider báo vượt cận là vi phạm hợp đồng, đóng dispatch matched và đánh dấu lượt vi phạm. Terminal lưu actual đã biết, reservation chưa giải quyết, trạng thái usage và lý do từ chối. Usage muộn chỉ bổ sung audit theo ID dispatch.
4. Giữ hạn gốc 55/60 giây từ lúc accept. Khi hết ngân sách, chặn dispatch tiếp theo. Hủy transport khi claim bị hủy hoặc đến cutoff. Giữ candidate đã xác minh có trước ranh giới đóng, cứu candidate theo policy hiện hành. Pool rỗng thì fallback xác định trong hạn 60 giây và giữ final verifier.
5. Gate offline cần đếm request thực nhận cho E1–E4 và đối chiếu ledger từng invocation. Chạy hai child tranh suất cuối, chạm chính xác từng cap và cả hai cap, cận không xác định, usage thiếu/lặp/vượt cận, hủy trước và trong dispatch, usage muộn, hạn 55/60 giây, cùng hai nhánh rescue và fallback. Fixture dùng số thử biên riêng. Kiểm product và matched tách biệt trong cùng tiến trình.

## Phase 3.3 · T05 NFR measurement

- T05 tái dùng runner T04 để khởi tạo MySQL, Spring Boot và Vite cô lập trên loopback. Nhánh `-Nfr` tạo hồ sơ, 10 môn và 25 task mô phỏng qua API. Browser thực hiện các click đo. [Runner](../../../../scripts/w11-browser.ps1) · [Probe T05](../../../../FE/scripts/w11-nfr-browser.cjs)
- Probe ghi `event.timeStamp` trên click thực, rồi đọc DOM tại `requestAnimationFrame`. PERF-02 đối chiếu nội dung thông báo với receipt HTTP 201 của đúng phiên và truy vấn ledger riêng. Lượt đo dùng hồ sơ và các phiên độc lập trong cùng tuần, một check-in mỗi phiên. Hai outcome luân phiên qua cả ba nhóm.
- PERF-01 gắn `data-revision-id` lên cụm Draft. Capture ghi frame khi draft còn sau modal và frame khi đã mở bằng “Xem bản nháp”. Frame sau khi mở là mốc click → render của probe. Đối chiếu POST 202, SSE, GET run, con trỏ Draft, nội dung danh sách phiên và oracle fixture. Lượt GET run xác nhận terminal đã lưu qua API polling. Thời gian acceptedAt → terminal lấy từ timestamp backend và được ghi cùng queue, compute và deadline. [Planner](../../../../FE/src/views/PlannerView.vue) · [Kho run](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/repository/PlanningRunRepository.java)
- M4 v1 và C12 tách khỏi Playwright để chạy unit độc lập. Các ô C12 product có manifest riêng và trạng thái chưa click. [Metrics](../../../../FE/scripts/w11-nfr-metrics.cjs) · [Unit](../../../../FE/scripts/w11-nfr-metrics.test.cjs)

[Chỉ mục](../W11-e2e-evaluation.md) · [Runner](../../../../scripts/w11.ps1) · [Test Java](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/)

- Runner tạo datadir riêng và hai schema MySQL mới, kiểm `@@datadir` trước Gradle. Flyway chạy từ đầu. Dùng JDK 21 UTC, giờ nghiệp vụ 07:00 ngày 14/12/2026 tại Asia/Ho_Chi_Minh. Thời lượng transport parity dùng clock thật. Mỗi case rollback riêng. Khôi phục bằng replay toàn bộ theo thứ tự cố định, gồm ID vật lý và thứ tự task, không đặt lại bộ đếm trong một schema đã dùng.
- `W11Fixtures` khai báo E01–12. `W11IntegrationTest` ghi manifest trước ca đầu, kiểm SHA-256 cố định. Hai user tổng hợp được bootstrap trực tiếp trong test, profile, lịch bận, môn và task qua API service, gồm xác nhận fingerprint của E02. Schema thứ hai phải khớp cả byte và SHA với schema đầu trước khi dùng seed, policy và snapshot. E11 chỉ có seed và admission. Dữ liệu T01 không cần Active, edit hay check-in. Chưa dựng workload benchmark và lịch sử Replan của các pha sau.
- MockMvc POST `/api/v1/planning-runs` → gọi trực tiếp claim/capture của worker → DeterministicPlanningStrategy → publish qua verifier production → flush/clear → đọc lại bằng PlanningQueryService. Không đo scheduler nền, UI hay thời gian NFR. E07 truyền candidate sai vào validator sản phẩm để quan sát rejection. Oracle nhận dữ liệu khai báo gốc và các phiên, không đọc verdict production.
- `W11Oracle` dùng bitmap 10.080 phút, khoảng nửa mở, tổng ngày, effort trừ actual và reservation, thứ tự deadline/importance/ID và protected từ active. Vector tham chiếu khóa theo fixture. E08/E09 xét 496 khoảng cho mỗi task trong cửa sổ 60 phút, kể cả phương án rỗng làm mốc. Hai phiên cần ít nhất 75 phút. Phạm vi oracle là T01, chưa chứng minh ngoại lệ manual, lịch sử thay đổi đầu vào hoặc tối ưu toàn tuần.
- `W11Executor` thay duy nhất executor child của instance test qua reflection. E3 có một worker và queue hai chỗ. E4 giữ executor mặc định. Kịch bản cùng candidateRef cho repair và Critic, chỉ E4 dùng barrier tại transport để chứng minh overlap. Đây là phép thử điều khiển, không phải tần suất delegation tự nhiên.

## Phase 2

- [W11Harness](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W11Harness.java) tách từ T01. Dùng hai tham số thời gian để giữ corpus cũ. [W11Phase2Test](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W11Phase2Test.java) dùng thứ Hai kế tiếp tại Asia/Ho_Chi_Minh do WORKFLOW còn gọi `Instant.now()`. Mốc nghiệp vụ và các offset được ghi ở `W11Phase2*Test-phase2.json`. Clock thử biên được điều khiển, không suy ra latency thực.
- Mỗi kịch bản có owner riêng. Transaction seed commit trước MockMvc. Gọi worker poll có kiểm soát hoặc tách claim → capture → publish để xen thay đổi. Khi cần đổi strategy, test tạm thay dependency của instance enqueue và khôi phục trong finally. HTTP 429 và tool calls chạy loopback. Timeout, sai JSON, alias và overlap qua transport giả. Không gửi dữ liệu tới model ngoài.
- [W11Phase2Harness](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W11Phase2Harness.java) lấy tham số publish từ spy trên worker transaction thật theo run ID. Đối chiếu trường task, thời gian, logical ID, pinned và check-in qua GET revision và truy vấn MySQL trong test. Oracle lấy effort, giờ ngủ, deadline và busy từ fixture, protected từ Active đã đọc trước Replan. ID tạm của phiên mới có thể đổi khi persist. Oracle yêu cầu giữ ID của protected. Với sửa tay, kiểm audit và remaining riêng vì ngoại lệ có xác nhận không dùng oracle lịch tự động.
- [W11ClaimProcess](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W11ClaimProcess.java) mở context test riêng có datasource guard. Test dừng đúng JVM con sau claim đã commit, tạo worker mới trong JVM cha, chạy expiry và poll. Không restart máy chủ MySQL. Không bật scheduler tự động.

## Phase 3.1 · T04 offline

- [Runner PowerShell](../../../../scripts/w11-browser.ps1) khởi động JAR của base đã duyệt, Vite ở chế độ API và MySQL mới trên loopback. Vite proxy qua backend thật. Tắt provider và trace, chọn `DETERMINISTIC`. Flyway tạo schema từ đầu. Playwright chặn request của trang đến origin bên ngoài.
- [BrowserClock](../../../../scripts/w11-browser/BrowserClock.java) gắn clock điều khiển vào runtime thử nghiệm. Các dependency xác thực dùng UTC hệ thống. Clock nghiệp vụ tiến theo thời gian thực và được đẩy qua cuối phiên cần check-in. Cấu hình này chỉ được nạp qua classpath kiểm thử.
- [Kịch bản Playwright](../../../../FE/scripts/w11-browser.cjs) thao tác bằng UI và dùng GET để đối chiếu biên nhận, ledger và revision. Oracle dùng giờ, deadline, lịch bận và effort khai báo trong fixture. MySQL CLI thực hiện truy vấn SELECT để đối chiếu độc lập. Kết quả được ghi theo từng bước và các bước phụ thuộc chưa đến lượt giữ **NOT RUN**.

## Phase 4.1 · Comparative harness offline

- C01 chạy cả năm cấu hình qua API admission, Worker và publication. Tám fixture có probe W5. `-Probe <fixture>-E<n>` cho phép dựng riêng một cấu hình product trong schema mới. Script HTTP loopback phát lại allocation từ baseline W5 trên snapshot đã capture. Oracle độc lập đối chiếu với workload đã khóa và draft đọc qua API lẫn DB.
- E3 thay child executor ở instance test. E4 dùng executor sản phẩm. Cả hai chạy cùng script, gồm Planner ban đầu, batch Planner repair và Critic trên cùng candidate reference, rồi Supervisor submit. Điểm chờ có timeout dùng chung cho hai chế độ. Cặp transport span phải cùng Supervisor và nằm giữa lượt Supervisor mở batch và lượt kế tiếp.
