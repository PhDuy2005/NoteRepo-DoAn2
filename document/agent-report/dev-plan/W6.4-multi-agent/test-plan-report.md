# Test Plan / Report

[Chỉ mục W6.4](../W6.4-multi-agent.md) · [Acceptance Criteria](acceptance-criteria.md) · [Baseline](evidence.md)

Kết quả thực tế và giới hạn kiểm thử W6.4 được cập nhật trong [báo cáo dev-note](../../dev-note/W6-generation/test-plan-report.md#w64); kế hoạch bên dưới giữ nội dung tại thời điểm phê duyệt.

## Test Plan

Dùng fixture tổng hợp, clock cố định và barrier/latch để điều khiển các cửa sổ quyết định. HTTP fixture phải đi qua Spring AI adapter và giữ cặp native call/result. DB dùng MySQL test riêng, đọc lại dữ liệu đã commit cho test lifecycle. [Test pyramid](../../../approved-application-docs/system-design/07-evaluation-strategy.md#test-pyramid-and-reproducibility) · [Báo cáo W6.3 tham chiếu](../../dev-note/W6-generation/test-plan-report.md#w63)

| ID | Ca kiểm thử và điểm quan sát |
|---|---|
| T1 | Accept Multi-Agent, replay cùng key sau đổi default, sai owner/tuần. Đổi route/model/prompt/tool schema/rules/caps sau accept, kiểm tra POLICY_UNAVAILABLE và zero model calls. Round trip JSON V9/V10 có dữ liệu cũ, config mặc định vẫn WORKFLOW. |
| T2 | Native Supervisor chọn Planner rồi submit ở một kịch bản, chọn Planner → Critic → Planner ở kịch bản khác. Fixture xác nhận quyền role, thứ tự thực, ghép ID/tool response, chọn candidate đúng và SUCCESS khi chủ động bỏ Critic. |
| T3 | Tạo C1 rồi barrier giữ Planner repair và Critic đọc C1 cùng lúc. Cả hai phải tới HTTP handler trước khi mở barrier. Đảo thứ tự hoàn tất, đối chiếu intervals, invocation IDs, history riêng và snapshot bất biến. Trường hợp tuần tự phải có overlap bằng 0. |
| T4 | Bốn lượt Planner dùng chung một initial và tối đa ba repair. Cho hai yêu cầu tranh grant cuối, chặn lần thứ năm, child thứ ba, delegation đệ quy, model/tool/delegation vượt trần. Các turn của hai nhánh hoàn tất đảo thứ tự vẫn dùng đúng grant. |
| T5 | Saturation qua nhiều execution context dùng chung executor. Kiểm tra batch thiếu slot, executor reject, shutdown, hủy trước start và hủy đang chạy. Xác nhận thu hồi permit đúng lúc, task reject trước khi chạy không phát sinh request, child task không có transaction DB. |
| T6 | Claim sau 52 giây còn 3 giây compute. Chặn start/validate/submit tại và sau giây 55. Kiểm tra submit ngay trước cutoff khi trace/Future về muộn, late child callback, cancel trong lúc compute và execution tại giây 60. |
| T7 | Critic lỗi sau C1, hết budget sau hai candidate trái thứ tự hoàn tất, candidate điểm ưu tiên khác hoặc bằng nhau, submit ID sai. Kiểm tra PARTIAL và thứ tự cứu. Pool rỗng kích hoạt W5 hợp lệ hoặc FAILED khi fallback invalid/hết hạn. Verifier từ chối lịch dưới ngưỡng W5, trùng/ngoài slot và ref lạ. |
| T8 | Integration DB cho concurrent replay, lỗi claim/lease, đổi task/availability hoặc archive giữa compute, callback tới sau terminal. Kiểm tra stale/CAS, tối đa một receipt/revision, giữ draft/active phù hợp và Apply tái kiểm tra input live. |
| T9 | Đối số ngoài schema, native batch không hợp lệ, tool sai role, ref chéo run, caps input/output, báo usage thiếu. Đối chiếu receipt/traces với các lời gọi thật quan sát trong fixture. Soi giá trị đánh dấu PII, secrets và raw payload trong artifact. |
| T10 | Chạy jar với fixture qua HTTP/SSE thật, mở /planner ở tuần hợp lệ. Kiểm tra draft SUCCESS, PARTIAL, FALLBACK, reload giữa run, đổi tuần/tài khoản và Apply tường minh. Xác nhận lịch active trước/sau Apply và kiểm tra owner isolation ở API. |
| T11 | Full BE/FE gate trên source cuối. Giữ W5 zero LLM, WORKFLOW code-directed và SINGLE_AGENT 12 bước. Chạy upgrade có dữ liệu V9/V10 và reload terminal cũ. Kiểm tra repository boundary theo AGENTS.md. |
| T12 | Canary opt-in trên từng provider/model khả dụng. Ghi round trip, malformed arguments, concurrency và quan sát cancellation. Nếu model không phát sinh parallel delegation, ghi nhận riêng năng lực transport concurrent và đường Supervisor thực sự chọn. Phân biệt timeout client, hủy socket quan sát được và hủy phía provider. |

Lệnh dự kiến từ BE/EduMate/EduMate. Pattern `*MultiAgent*Test` dành cho suite mới, còn suite canary chỉ chạy khi được cấu hình opt-in. Chuẩn bị schema test riêng và cấu hình `W6_UPGRADE_DB_URL` cho phép thử migration. Lệnh thực tế sẽ được ghi cùng artifact.

```powershell
.\gradlew.bat test --tests '*MultiAgent*Test' --tests '*PlanningBudgetPlannerTest' --tests '*PlanningWorkerDeadlineTest' --tests '*PlanningRunAcceptPolicyTest' --no-daemon --console=plain
.\gradlew.bat test --tests '*PlanningRunMigrationIntegrationTest' --rerun-tasks --no-daemon --console=plain
.\gradlew.bat clean check bootJar --continue --no-daemon --console=plain
```

Lệnh dự kiến từ FE.

```powershell
npm.cmd test
npm.cmd run type-check
npm.cmd run build
```

Handoff W6.5 gồm source commit, môi trường, fixture/corpus version, policy và model version, requested/actual strategy, outcome và termination theo ca, XML/HTTP/SSE/browser evidence đã lọc, trace intervals, usage khả dụng và các ca thiếu. Tính số liệu thành công của orchestration riêng với số draft sản phẩm có thể dùng. [Phương pháp đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md#w6-initial-comparison-and-w11-full-benchmark)

## Test Report

**NOT RUN** cho T1–T12 tại mốc lập kế hoạch. Phase này mới khảo sát source. Capability thật của Multi-Agent, performance và Gate B v2 **NOT VERIFIED**. [Báo cáo W6.3](../../dev-note/W6-generation/test-plan-report.md#w63) thuộc baseline trước W6.4.

Khi triển khai có kết quả, ghi PASS/FAIL/NOT RUN theo từng ca với lệnh thực tế, source revision, artifact, lý do skip và blocker trong dev-note W6.
