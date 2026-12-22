# Test Plan / Report

[Chỉ mục W6.5](../W6.5-initial-evaluation.md) · [AC](acceptance-criteria.md) · [Nguồn harness](evidence.md)

## Test Plan

F01 chạy regression planning và chạy lại Multi Agent native canary bằng policy do Spring nạp, với các mặc định runtime. Ca hồi quy phải hoàn tất ba lần đọc rồi validate và submit. Đối chiếu phiên bản policy, cap Planner và rào 55/60 giây trong log canary. [Quyết định F01](minor-adr.md) · [Báo cáo F01](../../dev-note/W6.5-initial-evaluation/test-plan-report.md#f01)

Dùng MySQL cô lập và JVM UTC, catalog trống riêng cho migration, tài khoản và dữ liệu tổng hợp cho HTTP/browser. Cài cấu hình live opt-in riêng với các lượt offline. Ghi phiên bản công cụ, app/DB target, commit, artifact hash, lệnh thực tế, exit code, XML, run/revision ID và artifact đã lọc. Các lệnh dưới đây giả định PowerShell; lệnh Gradle từ `BE/EduMate/EduMate`, npm từ `FE`, đường dẫn script đầy đủ từ root. [Môi trường và lệnh W6.4](../../dev-note/W6-generation/test-plan-report.md#w64-review-remediation)

| ID | Kiểm tra dự kiến |
|---|---|
| T1 · Offline corpus/oracle | Chạy seed cố định, C01–C06 và oracle invalid controls. Tái dùng `.\gradlew.bat test --tests "*PlanningFallbackRegressionTest" --tests "*PlanningEngineTest"` cho hồi quy. Bàn giao runner production-lifecycle, frozen manifest, JSON/JSONL và báo cáo người đọc. Legacy `PlanningProviderCorpusTest` thuộc evidence lịch sử. |
| T2 · Fault/race | `.\gradlew.bat test --tests "*PlanningWorkerDeadlineTest" --tests "*PlanningWorkerRaceIntegrationTest" --tests "*PlanningApplyConcurrencyIntegrationTest" --tests "*MultiAgent*Test"`. Điều khiển timing bằng barrier/Clock phù hợp; ghi biến thể T3 canary chạy riêng. Kiểm C07–C11, kể cả fallback invalid và budget đồng thời. |
| T3 · Native canary | `.\gradlew.bat test --rerun-tasks --tests "*PlanningNativeToolCanaryTest" --tests "*MultiAgentNativeCanaryTest"`. Mở rộng harness theo [ma trận live](#t3--ma-trận-live). Chạy riêng `openai` và `ollama` qua `W63_NATIVE_CANARY_PROVIDER` và `W64_NATIVE_CANARY_PROVIDER`. Model/endpoint và credentials lấy từ env. |
| T4 · HTTP/SSE và topology | Dùng `node BE/EduMate/EduMate/scripts/w64-native-fixture.cjs` và `node BE/EduMate/EduMate/scripts/w64-sse-http.cjs http://127.0.0.1:18184` với app/schema fixture. Mở rộng phép kiểm cho strategy thực thi, oracle, rescue/fallback, transport overlap và cùng run ID, SSE terminal. |
| T5 · So sánh và latency | Khóa manifest, chạy paired C01–C06 và C12 theo [volume dự kiến](#khối-lượng-dự-kiến). Mỗi fixture comparative live áp dụng có ít nhất ba lượt đo cho mỗi strategy và provider/model group. Báo shortfall, warm-up, mọi attempt và terminal outcome. Đo C12 qua browser T8, tính theo [đặc tả C12](metrics-specification.md#kế-toán-c12). |
| T6 · Privacy/provenance | `.\gradlew.bat test --tests "*PlanningTraceCorrelationIntegrationTest" --tests "*TraceRecorderTests" --tests "*PlanningProviderTraceTest"`; bổ sung đối chiếu T4 với marker tổng hợp và payload inspection tại boundary được phép. Kiểm cả receipt PARTIAL/FALLBACK, log artifact và quyền truy cập chéo. |
| T7 · Full regression và migration | `.\gradlew.bat clean check bootJar --continue --no-daemon --console=plain` trên MySQL cô lập, `W6_UPGRADE_DB_URL` bỏ khỏi môi trường lượt full. Chạy các migration opt-in trên catalog trống riêng theo setup repo. FE chạy `npm.cmd test`, `npm.cmd run type-check`, `npm.cmd run build`. Đối chiếu danh sách skip và rà rule repository/backend ở phần diff triển khai. |
| T8 · Browser E2E | `node FE/scripts/w64-sse-resume-browser.cjs` với app/jar và FE cuối. Kiểm `/planner`, active trước Generate, reload lúc đang RUNNING và SSE reconnect, review draft, Apply bằng nút, reload xác nhận persisted, đổi tuần/tài khoản, stale hoặc lỗi/fallback theo fixture. Đo C12 trên trình duyệt thật. |
| T9 · Đối chiếu Gate B | Audit aggregate chỉ đọc của active pointers/revisions trên DB mục tiêu; đối chiếu provenance và trạng thái AC theo source cuối. Ghi blocker, danh sách skip và điều kiện bàn giao. [Audit trước đây](evidence.md) |

### T3 · Ma trận live

Chạy từng nhóm OpenAI-compatible và Ollama khi có môi trường. Mỗi cột bên dưới áp dụng riêng cho từng provider/model trong phạm vi Gate B đã chốt. Quy tắc phạm vi đề xuất là tối thiểu một nhóm live bắt buộc được owner xác nhận trước khi chạy, và mọi nhóm được khai báo bắt buộc trong manifest phải có evidence. Chạy và báo riêng nhóm còn lại khi môi trường có sẵn. Chưa chốt nhóm bắt buộc hoặc thiếu nhóm đã chốt thì Gate B giữ NOT VERIFIED. [W6.5-04](minor-adr.md) · [Gate B đã duyệt](../../../approved-application-docs/system-design/06-implementation-roadmap.md)

| Capability | WORKFLOW | SINGLE_AGENT | MULTI_AGENT | Bằng chứng |
|---|---|---|---|---|
| Native tool round trip | N/A | Bắt buộc | Bắt buộc | Trao đổi tool call và tool result trên transport thật, nối cùng run |
| Structured arguments hợp lệ | N/A | Bắt buộc | Bắt buộc | Args đúng schema được chấp nhận, tool result có tương quan |
| Reject malformed arguments | N/A | Bắt buộc | Bắt buộc | Có input malformed quan sát được và bị từ chối đúng contract. Đối chứng scripted cũng bắt buộc ở T2 |
| Supervisor dynamic delegation | N/A | N/A | Bắt buộc | Decision và child thực thi theo tình huống |
| Critic feedback propagation | N/A | N/A | Bắt buộc | Validated feedback hiện diện ở Planner repair cùng run |
| Parallel transport overlap | N/A | N/A | Bắt buộc | Hai child span transport chồng lấn, cùng clock domain, tách khỏi cap active child |
| Timeout handling | Bắt buộc | Bắt buộc | Bắt buộc | Transport thật vượt thời gian kiểm soát, terminal an toàn, không nhận candidate muộn |
| Client-side cancellation | Bắt buộc nếu transport áp dụng | Bắt buộc nếu transport áp dụng | Bắt buộc nếu transport áp dụng | Có cancel/abort được quan sát ở client boundary. Lý do N/A phải gắn contract của transport |
| Provider-side cancellation | Chẩn đoán nếu quan sát được | Chẩn đoán nếu quan sát được | Chẩn đoán nếu quan sát được | Provider telemetry xác nhận server-side cancel/release, nối được request |
| Recovery sau timeout | Bắt buộc | Bắt buộc | Bắt buộc | Lượt tiếp theo trên cùng provider/model hoạt động đúng và không tái sử dụng trạng thái quá hạn |

DETERMINISTIC là N/A cho T3. PASS yêu cầu chứng cứ trực tiếp. FAIL áp dụng khi đã quan sát vi phạm contract của capability. Nếu model không phát hành vi cần chẩn đoán, lưu outcome không thành công của lượt đã chạy và giữ capability NOT VERIFIED. NOT RUN dùng khi chưa thực thi. N/A dùng khi capability không áp dụng. Không chuyển lỗi provider đã quan sát thành skip hoặc dùng `assumeTrue()` để bỏ lỗi. Client timeout/cancel không xác nhận provider cancel. Với provider thiếu telemetry, ghi provider-side capability NOT VERIFIED hoặc NOT RUN theo quan sát của phép kiểm. [Evidence capability trước W6.5](evidence.md)

### Khối lượng dự kiến

| Lớp | Khối lượng pilot trước khi khóa manifest |
|---|---|
| Offline correctness | 7 fixture paired normal × 4 strategy × 1 lượt = 28 lượt, cộng các biến thể oracle/negative/race C01–C11 và các gate regression. Chốt danh sách biến thể và số lượt trước khi chạy. |
| Live provider capability | Dự kiến 11 lượt cho mỗi provider/model group. Ba lượt positive cho SINGLE_AGENT và MULTI_AGENT tuần tự/song song, hai lượt malformed, ba cặp timeout và recovery. Một lượt có thể đáp ứng nhiều ô T3 khi có evidence riêng. Khóa số lượt và kỳ vọng trước khi thực thi. |
| Comparative live | 7 fixture normal × 4 strategy × 3 lượt = 84 lượt đo mỗi provider/model group, gồm 12 lượt C12. Hai nhóm là 168 lượt đo, gồm 24 lượt C12. DETERMINISTIC chạy lại cùng điều kiện trong mỗi nhóm. |

Ba lượt tối thiểu áp dụng cho từng ô comparative live. Canary dùng lượt chẩn đoán đã khai báo theo capability. Hướng đến 30 lượt latency nếu nguồn lực cho phép và được khai báo từ trước. Manifest ghi số warm-up, cách tách nhóm, số measured attempts và mọi shortfall. Chưa chốt manifest hay chạy benchmark ở mốc chỉnh plan.

## Test Report

N/A tại mốc lập kế hoạch. [Kết quả thực thi và sai lệch so với kế hoạch](../../dev-note/W6.5-initial-evaluation/test-plan-report.md#test-report)
