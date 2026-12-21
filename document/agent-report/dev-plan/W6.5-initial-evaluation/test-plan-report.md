# Test Plan / Report

[Chỉ mục W6.5](../W6.5-initial-evaluation.md) · [AC](acceptance-criteria.md) · [Nguồn harness](evidence.md)

## Test Plan

Dùng MySQL cô lập và JVM UTC, catalog trống riêng cho migration, tài khoản và dữ liệu tổng hợp cho HTTP/browser. Cài cấu hình live opt-in riêng với các lượt offline. Ghi phiên bản công cụ, app/DB target, commit, artifact hash, lệnh thực tế, exit code, XML, run/revision ID và artifact đã lọc. Các lệnh dưới đây giả định PowerShell; lệnh Gradle từ `BE/EduMate/EduMate`, npm từ `FE`, đường dẫn script đầy đủ từ root. [Môi trường và lệnh W6.4](../../dev-note/W6-generation/test-plan-report.md#w64-review-remediation)

| ID | Kiểm tra dự kiến |
|---|---|
| T1 · Offline corpus/oracle | Chạy seed cố định, corpus W5/W6 và C01–C06. Bắt đầu với `.\gradlew.bat test --tests "*PlanningFallbackRegressionTest" --tests "*PlanningProviderCorpusTest" --tests "*PlanningEngineTest"`. Runner corpus mới (đề xuất) bổ sung manifest, checks độc lập và JSON/JUnit. |
| T2 · Fault/race | `.\gradlew.bat test --tests "*PlanningWorkerDeadlineTest" --tests "*PlanningWorkerRaceIntegrationTest" --tests "*PlanningApplyConcurrencyIntegrationTest" --tests "*MultiAgent*Test"`. Điều khiển timing bằng barrier/Clock phù hợp; ghi biến thể T3 canary chạy riêng. Kiểm C07–C11, kể cả fallback invalid và budget đồng thời. |
| T3 · Native canary | `.\gradlew.bat test --rerun-tasks --tests "*PlanningNativeToolCanaryTest" --tests "*MultiAgentNativeCanaryTest"`. Chạy riêng `openai` và `ollama` qua `W63_NATIVE_CANARY_PROVIDER` và `W64_NATIVE_CANARY_PROVIDER`; model/endpoint qua env tương ứng, khóa qua env khi cần. Bổ sung phép đo request nhận, local deadline, server-side cancellation/release, late result bằng telemetry chính thức có thể quan sát. Nếu sampler không phát malformed args, báo chưa quan sát được. |
| T4 · HTTP/SSE và topology | Dùng `node BE/EduMate/EduMate/scripts/w64-native-fixture.cjs` và `node BE/EduMate/EduMate/scripts/w64-sse-http.cjs http://127.0.0.1:18184` với app/schema fixture. Mở rộng phép kiểm cho strategy thực thi, oracle, rescue/fallback, transport overlap và cùng run ID, SSE terminal. |
| T5 · So sánh và latency | Khóa manifest trước; chạy cặp snapshot theo C01–C06 và C12, tách offline và live; ít nhất ba lượt mỗi live scenario theo chiến lược đã duyệt, hướng tới 30 lượt đo latency nếu ngân sách cho phép. Ghi warm-up riêng và mọi terminal outcome; báo cỡ mẫu, điều kiện, p50/p95/max, không dùng một mẫu nhỏ để suy ra SLA. |
| T6 · Privacy/provenance | `.\gradlew.bat test --tests "*PlanningTraceCorrelationIntegrationTest" --tests "*TraceRecorderTests" --tests "*PlanningProviderTraceTest"`; bổ sung đối chiếu T4 với marker tổng hợp và payload inspection tại boundary được phép. Kiểm cả receipt PARTIAL/FALLBACK, log artifact và quyền truy cập chéo. |
| T7 · Full regression và migration | `.\gradlew.bat clean check bootJar --continue --no-daemon --console=plain` trên MySQL cô lập, `W6_UPGRADE_DB_URL` bỏ khỏi môi trường lượt full. Chạy các migration opt-in trên catalog trống riêng theo setup repo. FE chạy `npm.cmd test`, `npm.cmd run type-check`, `npm.cmd run build`. Đối chiếu danh sách skip và rà rule repository/backend ở phần diff triển khai. |
| T8 · Browser E2E | `node FE/scripts/w64-sse-resume-browser.cjs` với app/jar và FE cuối. Kiểm `/planner`, active trước Generate, reload lúc đang RUNNING và SSE reconnect, review draft, Apply bằng nút, reload xác nhận persisted, đổi tuần/tài khoản, stale hoặc lỗi/fallback theo fixture. Đo C12 trên trình duyệt thật. |
| T9 · Đối chiếu Gate B | Audit aggregate chỉ đọc của active pointers/revisions trên DB mục tiêu; đối chiếu provenance và trạng thái AC theo source cuối. Ghi blocker, danh sách skip và điều kiện bàn giao. [Audit trước đây](evidence.md) |

## Test Report

N/A tại mốc lập kế hoạch. T1–T9 **NOT RUN** cho W6.5. Gate B v2 **NOT VERIFIED**. Kết quả thực thi và sai lệch so với kế hoạch sẽ được ghi trong dev-note sau khi có bằng chứng.
