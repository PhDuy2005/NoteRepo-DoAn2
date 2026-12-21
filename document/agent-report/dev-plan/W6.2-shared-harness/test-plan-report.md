# Test Plan / Report

[Chỉ mục W6.2](../W6.2-shared-harness.md) · [Báo cáo closure hiện hành](../../dev-note/W6-generation/test-plan-report.md#w62-final-closure-test-report)

## Test Plan

Chạy backend từ `BE/EduMate/EduMate` với JVM UTC và MySQL test cô lập. Xác minh schema test trước khi chạy. Dùng clock điều khiển được và latch cho boundary/race. Chỉ test transport thực cần chờ theo thời gian thực. Kiểm tra cả trạng thái caller thấy và receipt/revision đã commit.

| Kiểm tra | Kịch bản và kết quả kỳ vọng | Lệnh dự kiến |
|---|---|---|
| Baseline, cutoff và repair | W5 có 0 model call. WORKFLOW chỉ có PLANNING. Test invalid→valid, alias sai, cutoff, repair cap, provider unavailable và fallback invalid. Chuyển các assertion của pipeline cũ sang cùng invariant ở runtime mới, giữ evidence W6 trước đó. | `.\gradlew.bat test --tests '*PlanningEngineTest' --tests '*PlanningFallbackRegressionTest' --tests '*PlanningProviderTest' --tests '*PlanningProviderTraceTest' --tests '*PlanningProviderTransportDeadlineTest' --no-daemon --console=plain` |
| Budget, policy và recovery | Queue 54s/55s/60s, cạnh tranh lúc đăng ký/đóng pool, PARTIAL với candidate được xác minh trước deadline, late result bị loại, expiry, replay, thay config, lỗi unsupported và receipt không bị ghi đè. Kiểm tra cả trace mở và tắt, metadata an toàn. | `.\gradlew.bat test --tests '*PlanningWorkerDeadlineTest' --tests '*PlanningWorkerIntegrationTest' --tests '*PlanningWorkerRaceIntegrationTest' --tests '*PlanningQueueConsistencyIntegrationTest' --tests '*TraceRecorderTests' --no-daemon --console=plain` |
| Persistence/transaction | Fresh schema và upgrade V8 theo test MySQL có nguồn riêng. Xác nhận run/revision cũ và lịch sử còn đọc được. Buộc stale trước publish sau cả normal/PARTIAL/fallback, khóa kéo dài qua deadline, CAS một winner, Apply replay và archive rollback. | `.\gradlew.bat test --tests '*PlanningRunMigrationIntegrationTest' --tests '*PlanningWorkerRaceIntegrationTest' --tests '*PlanningCommandIntegrationTest' --tests '*PlanningApplyConcurrencyIntegrationTest' --tests '*ArchivePreparationIntegrationTest' --tests '*ArchiveReceiptFaultIntegrationTest' --no-daemon --console=plain` |
| Full backend gate | Chạy trên source cuối. Kiểm tra reports theo task, số test và lý do mọi opt-in skip. | `.\gradlew.bat clean check bootJar --continue --no-daemon --console=plain` |
| FE contract | SSE lifecycle giữ nguyên, draft DETERMINISTIC không bật banner fallback. FALLBACK và PARTIAL có nhãn phù hợp. Bản nháp lịch sử vẫn hiển thị và Apply hoạt động. | Từ `FE`, `npm.cmd test -- src/services/planningApi.spec.ts src/views/__tests__/PlannerFallback.spec.ts`, `npm.cmd run type-check` và `npm.cmd run build` |

Chạy targeted trước gate cuối. Sau triển khai, bổ sung vào W6 dev-note kết quả từng check, lệnh thực tế, log/XML, changed files và blocker. Real-provider comparative corpus, browser benchmark và Gate B v2 thuộc đợt kiểm chứng sau.

## Test Report

Tại thời điểm lập plan, các kiểm thử W6.2 ở trạng thái **NOT RUN**. [Báo cáo W6.2](../../dev-note/W6-generation/test-plan-report.md#w62) ghi lệnh và kết quả triển khai. [Báo cáo W6 lịch sử](../../dev-note/W6-generation/test-plan-report.md) mô tả các lần xác minh trước amendment.
