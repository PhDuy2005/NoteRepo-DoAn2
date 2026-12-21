# Test Plan / Report

[Chỉ mục W6.3](../W6.3-single-agent.md) · [AC](acceptance-criteria.md) · [Hiện trạng và vị trí code](evidence.md)

## Test Plan

Chạy sau triển khai. Bắt đầu bằng ca tái hiện khoảng trống [E1–E11](evidence.md), dùng clock điều khiển được và latch cho race. Dùng fixture giả lập, JVM UTC và MySQL `app_test` cô lập đã xác minh bằng [IsolatedTestDatasource](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/IsolatedTestDatasource.java). Đảm bảo tài khoản test đọc được thông tin chờ khóa cần cho race theo [môi trường W6.2](../../dev-note/W6-generation/test-plan-report.md#w62-final-closure-test-report). Chụp kết quả DB đã commit cùng phản hồi caller. Giữ riêng XML từng đợt trước khi chạy clean.

| ID | Kịch bản và kết quả kỳ vọng | Nhóm lệnh |
|---|---|---|
| T1 | Dùng tuần hợp lệ và clock cố định. Test accept SINGLE_AGENT, cùng key/khác tuần, khác owner, replay sau đổi mặc định sang MULTI_AGENT, key mới bị `STRATEGY_UNAVAILABLE`. Đổi provider, model, route, schema, prompt, budget hoặc rules sau enqueue thì `POLICY_UNAVAILABLE`, không gọi model. | A, C |
| T2 | HTTP giả chạy qua SDK cho hai chuỗi ở [thiết kế §3](detail-design.md). So từng message, ID, schema và số request thực tế. Ví dụ 5 model / 5 tool / 1 repair. Đổi thứ tự đọc, bỏ một tool đọc, chọn mã đầu khi đã có hai mã tốt. Chỉ submit mới hoàn tất bình thường. | A |
| T3 | Text giả tool, ID thiếu/trùng, nhiều lệnh gồm cả submit, tên lạ, JSON hỏng, khóa lặp, trường owner, alias ngoài snapshot, mã run khác, phản hồi cắt và quá giới hạn. Kiểm tra sát ngưỡng byte với UTF-8 nhiều byte. Không dispatch batch, không phát sinh candidate sai. Lỗi đối số có thể phục hồi chỉ trả mã an toàn. | A |
| T4 | Một task, nhiều task, thiếu giờ, tie deadline/importance, hết chỗ, cutoff có giây, busy, buffer, cap, pinned/checked-in, dự trữ tuần khác, lịch kém W5. So tool đọc và verifier với cùng snapshot W5. Thử lỗi trước và sau validate, hai candidate có vector khác nhau hoặc hòa, chỉ đọc baseline rồi lỗi, W5 invalid. Đối chiếu từng dòng bảng outcome. | A, B |
| T5 | `repairCap` bằng 0 và 3, validate sai với các lịch khác nhau, chạy tới bước 12 mà không lặp, submit sau lượt đề xuất cuối. Queue tiêu 54/55/60 giây. Dùng latch ép đăng ký trước và sau khi đóng pool. Giả HTTP treo, callback về muộn, executor bận, expiry và khởi động lại. Kiểm tra không reset, không sửa receipt muộn, không tạo hai revision. | A, B, C |
| T6 | Xen thay task, base active, latest draft hoặc cutoff trước publish cho SUCCESS/PARTIAL/FALLBACK. Thử mất claim, khóa tới quá hạn, hai Apply cạnh tranh, stale sau khi xem, replay và archive rollback. Kiểm tra không đổi ACTIVE trước Apply, giữ draft cũ khi publish thất bại. | C |
| T7 | Cài chuỗi đánh dấu giả vào title, note, mã định danh, credential giả và lỗi provider. Kiểm tra payload model, tool result, logs, JSONL và receipt theo đúng biên dữ liệu. So callback thực thi với counter, trace và correlation. Thử token thiếu, trace tắt, lỗi ghi và expiry. Đối chiếu prompt/hash SUCCESS và PARTIAL với policy, RULE_BASED không mang prompt AI. | A, B, C |
| T8 | Đọc fixture policy và terminal JSON kiểu cũ từ V9/V10, history thiếu metadata và run mới. Kiểm tra DETERMINISTIC không gọi model/tool, WORKFLOW giữ số lượt và đường fallback, SSE status không đổi. Test migration opt-in dùng catalog rỗng riêng theo [test gốc](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningRunMigrationIntegrationTest.java). | B, C, D |
| T9 | FE parser, banner, tải lại, reconnect SSE sau refresh, bỏ theo dõi khi đổi tài khoản/tuần. Smoke API với provider giả từ Generate → SSE → đọc draft → Apply có `If-Match` và idempotency → replay. Thử owner khác, lịch rỗng thường và ngoại lệ archive. Ghi run/revision và kết quả riêng cho FE, API. | E và [protocol](../W6-generation/implementation-contract.md#protocol) |
| T10 | Từng cặp provider/model thật chạy các phép thử bên dưới. Dữ liệu tổng hợp. Ghi rõ phần chưa chạy được, giữ riêng bằng chứng SDK giả. | F |
| T11 | Rà diff truy vấn runtime, transaction trong lúc model chạy, đường rò bí mật và đường đi tắt verifier. Chạy quality gate cuối, kiểm tra XML, skip, Checkstyle, PMD, JaCoCo, bootJar, FE test/type-check/build. | G, E |
| T12 | HTTP giả cho phép submit đúng bước 12, hoặc hết 12 bước khi chưa submit, không có request thứ 13. Thử AAA và ABAB với ID khác, thứ tự khóa khác, trước và sau khi có lịch đạt. Kỳ vọng dừng sớm theo [ngưỡng đề xuất](detail-design.md), phân biệt `POSSIBLE_LOOP`, `STEP_LIMIT` và timeout. Kiểm tra PARTIAL nếu có lịch, FALLBACK hoặc FAILED nếu chưa có. Đọc lại một lần, đổi lịch nhưng cùng mã lỗi và hai run khác nhau không gây báo lặp nhầm. Đối chiếu số bước, callback, repair và trace đã lọc. | A, C |
| T13 | Test tham số hóa Budget Planner cho bốn strategy, kiểm tra W5 không gọi model, WORKFLOW giữ số lượt, SINGLE_AGENT giữ 12 bước, deadline sau queue 52 giây chỉ còn 3 giây compute. Hai Planner giả lập tranh lượt sửa cuối chỉ một bên được cấp. Chặn nhánh thứ ba, kiểm tra giải phóng chỗ một lần, hủy, đóng pool, callback muộn, replay và cách ly hai run. Xác nhận MULTI_AGENT vẫn bị chặn tại API. | A, B, C |

### Lệnh dự kiến

A–D và G chạy từ `BE/EduMate/EduMate`. `*SingleAgent*Test` và `*BudgetPlanner*Test` là các nhóm test mới cần viết. Với D, chỉ đặt `W6_UPGRADE_DB_URL` cho catalog rỗng chuyên dụng. Phép thử đọc JSON cũ ở C độc lập với D.

```powershell
# A
.\gradlew.bat test --tests '*SingleAgent*Test' --tests '*BudgetPlanner*Test' --tests '*PlanningRunAcceptPolicyTest' --tests '*PlanningWorkerDeadlineTest' --no-daemon --console=plain
# B
.\gradlew.bat test --tests '*PlanningEngine*Test' --tests '*PlanningFallbackRegressionTest' --tests '*PlanningProvider*Test' --tests '*PlanningSummaryTest' --tests '*TraceRecorderTests' --no-daemon --console=plain
# C
.\gradlew.bat test --tests '*PlanningWorker*IntegrationTest' --tests '*PlanningQueueConsistencyIntegrationTest' --tests '*PlanningTraceCorrelationIntegrationTest' --tests '*PlanningCommandIntegrationTest' --tests '*PlanningApplyConcurrencyIntegrationTest' --tests '*ArchivePreparationIntegrationTest' --tests '*ArchiveReceiptFaultIntegrationTest' --no-daemon --console=plain
# D
.\gradlew.bat test --tests '*PlanningRunMigrationIntegrationTest' --no-daemon --console=plain
# G
.\gradlew.bat clean check bootJar --continue --no-daemon --console=plain
```

E chạy từ [FE](../../../../FE/package.json). Chạy targeted trước rồi chạy toàn bộ trên source cuối.

```powershell
npm.cmd test -- src/services/planningApi.spec.ts src/views/__tests__/PlannerFallback.spec.ts src/views/__tests__/PlannerView.spec.ts
npm.cmd test
npm.cmd run type-check
npm.cmd run build
```

### F · Năng lực provider thật

Đề xuất viết test opt-in `PlanningNativeToolCanaryTest`. Từ backend, chạy `.\gradlew.bat test --tests '*PlanningNativeToolCanaryTest' --rerun-tasks --no-daemon --console=plain` riêng cho OpenAI-compatible và Ollama theo [quyết định model hiện hành](../../dev-note/W6-generation/minor-adr.md). Cấu hình bằng môi trường, không lưu khóa hay payload. Ghi provider, model, phiên bản, mã ca, số lượt, thời gian, trạng thái và loại bằng chứng cho từng mục theo [evaluation strategy](../../../approved-application-docs/system-design/07-evaluation-strategy.md#w6-initial-comparison-and-w11-full-benchmark).

1. Round trip có ít nhất một tool đọc, kết quả nối đúng ID và model tiếp tục tới validate rồi submit.
2. Dùng dữ liệu giả lập để thử tình huống model gửi sai đối số và quan sát xử lý thực. Nếu provider luôn ép đúng schema, ghi hành vi quan sát được. Không tự suy ra đã kiểm tra được phản hồi lỗi thật từ ca mô phỏng.
3. Hai yêu cầu độc lập đồng thời tại adapter, không lẫn history, alias, callback, token hay mã candidate. Giữ nguyên giới hạn executor của worker.
4. Timeout và cancellation khi request đang chạy. Đo thời gian caller thoát, khả năng xử lý request tiếp theo và việc bỏ kết quả muộn riêng biệt. Không suy ra tài nguyên đã được giải phóng chỉ từ `Future.cancel`.

## Test Report

**NOT RUN** cho T1–T13 trong lượt lập kế hoạch. Tại mốc này, năng lực thực tế của từng provider, performance và Gate B v2 **NOT VERIFIED**. [Báo cáo W6.2](../../dev-note/W6-generation/test-plan-report.md#w62-final-closure-test-report) chỉ đối chiếu phase trước. Kết quả W6.3 được ghi tại dev-note W6 theo từng ca PASS/FAIL/NOT RUN, kèm lệnh thực tế, môi trường, log/XML đã lọc, lý do skip, sai lệch và blocker. Không tính fallback hay partial thành thành công trọn vẹn của agent.

[Báo cáo triển khai và kiểm thử W6.3 hiện hành trong dev-note W6](../../dev-note/W6-generation/test-plan-report.md#w63).
