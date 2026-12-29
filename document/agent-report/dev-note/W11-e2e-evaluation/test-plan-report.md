# Test Plan / Report · W11

## Bàn giao

### Test Plan · Bàn giao

Đối chiếu [source và finding W11-H01](evidence.md#bàn-giao) từ Phase 5.2, chạy bộ backend mặc định không lọc trước và sau sửa fixture. Tách phép lặp tập trung, Node loopback và CI. Kiểm tra lại cây source của bản bàn giao. Phạm vi không có yêu cầu gọi model.

### Test Report · Bàn giao

Chạy tại root trên Windows, Microsoft OpenJDK 21.0.12, Gradle 9.9.3, MySQL 8.4.13 riêng từng lượt, UTC. Node 22.22.2. Các mã run dưới đây nằm tại `.tmp/evidence/w11/`. Runner riêng của [Phase 5.2](#phase-52--full-regression-và-static-analysis-offline) kiểm datadir, tạo schema và secret tạm thời, tắt provider rồi đối chiếu hash source khi kết thúc. SHA-256 của runner là `477B113E40F995C59448EB81D92BA1BE73C272E4F99D340D045A66751E63A9E3`. Không cần runner cục bộ để chạy [CI mặc định](../../../../.github/workflows/backend-ci.yml).

| Kiểm tra | Kết quả và artifact |
|---|---|
| CI trước sửa | **FAIL** tại [0d996eb](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52455534827), 836 PASS, 1 FAIL, 28 SKIP. HTML lưu tại `handoff-0d996eb-ci-01/tests/test/`. Xem [W11-H01](evidence.md#w11-h01--thứ-tự-kết-thúc-http). |
| Full backend trước sửa | **PASS** `handoff-0d996eb-01`, Gradle 4m40s, 121 XML, 837 PASS, 0 FAIL, 35 SKIP. Không dùng lượt local để xóa lỗi CI. |
| Guard, resource và adapter | **PASS** 72/72 test Node dùng fixture loopback, không skip, 2,398 s. `handoff-0d996eb-node-01/node-test.log`. Manifest offline khớp trước và sau sửa test. |
| W11-H01 sau sửa tại `8b4c10f` | **PASS** 20 cặp, mỗi cặp chạy một lần serial và một lần parallel. JUnit Platform dùng class đã biên dịch từ `handoff-8b4c10f-01`. `handoff-8b4c10f-repeat-01/repeat.log` và 40 JSON. Tính lại giao hai khoảng bằng min(end) − max(start), chặn dưới tại 0. E3 20/20 bằng 0, E4 20/20 dương từ 1.836.000 đến 6.244.100 ns và Critic kết thúc trong span Planner repair. |
| Full backend sau sửa | **PASS** `handoff-8b4c10f-01`, Gradle 5m38s, 121 XML, 837 PASS, 0 FAIL, 35 SKIP. |
| W11 Phase2 opt-in tại `8b4c10f` | **PASS** 31/31 trong 1m51s. W11Phase2FaultTest 16/16 gồm native rescue, cutoff và veto. W11Phase2Test 15/15. MySQL riêng, `handoff-8b4c10f-p2-01/app_test/results.csv` và `xml/`. Không cộng vào kết quả mặc định. |
| Tác vụ ngoài phạm vi | **NOT RUN** live, Ollama, matched, Product mới, browser, chấm lại E30, FE build/test mới, đo coverage FE và lượt Regression lọc riêng. [Cơ sở tái sử dụng](evidence.md#bàn-giao). |

Hai lượt full dùng cùng runner và 347 fingerprint, chỉ khác `MultiAgentPlanningStrategyTest.java`. Tree `src/test` sau sửa là `02e97852e572cb3a2e4c9657319d37304e56774d`. Trong lượt sau sửa, MultiAgentPlanningStrategyTest 14/14, SingleAgentEmptyRetryTest 14/14, SingleAgentNativeRoundTripTest 6/6, W11ComparativeTraceTest 12/12, TraceRecorderTests 11/11, PlanningProviderTransportDeadlineTest và MultiAgentTransportCancellationTest mỗi lớp 1/1. Checkstyle và PMD main/test, JaCoCo và bootJar thuộc cùng lệnh Gradle. Log có cảnh báo API deprecated và unchecked. Lỗi pipe 109 của thao tác chẩn đoán `jcmd` khi đọc một phần thread dump được tách khỏi kết quả JUnit.

35 SKIP theo XML gồm 6 provider/canary, 6 migration/upgrade, 1 W9 legacy replay, 1 W10 read audit và 21 W11 (Comparative 1, FinalIntegration 3, Integration 1, Phase2Fault 5, Phase2 11). Khi opt-in, test tham số có thể sinh nhiều invocation. Không thay 16 SKIP Phase2 của bộ mặc định bằng 31 PASS của lượt riêng.

#### Lệnh đã chạy

```powershell
gh run view 52455534827 --log-failed
gh run download 52455534827 -n backend-verification-reports -D .tmp/evidence/w11/handoff-0d996eb-ci-01
gh run view 52453610988 --log-failed
$env:GRADLE_USER_HOME=(Resolve-Path .tmp/p42-gradle).Path
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/p52-599c1a2-a/full-backend-retry.ps1 -Run handoff-0d996eb-01 -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13539
$env:W11_CAMPAIGN_EVIDENCE=(New-Item -ItemType Directory .tmp/evidence/w11/handoff-0d996eb-node-01).FullName
node scripts/w11-campaign/refresh-manifests.cjs --check
node --test scripts/w11-campaign/guard.test.cjs scripts/w11-campaign/resources.test.cjs scripts/w11-campaign/live-adapter.test.cjs > "$env:W11_CAMPAIGN_EVIDENCE/node-test.log"
$env:GRADLE_USER_HOME=(Resolve-Path .tmp/p42-gradle).Path
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/p52-599c1a2-a/full-backend-retry.ps1 -Run handoff-8b4c10f-01 -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13540
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run handoff-8b4c10f-p2-01 -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13541 -Suite Phase2
$d='.tmp/evidence/w11/handoff-8b4c10f-repeat-01'
Push-Location $d
try { java '-Duser.timezone=UTC' '@classpath.txt' RepeatOverlap.java > repeat.log 2>&1 } finally { Pop-Location }
```

Mỗi runner backend gọi `.\gradlew.bat --offline --no-daemon --max-workers=2 --project-cache-dir "$tmp/project-cache" --console=plain --init-script "$tmp/full.gradle" --continue clean check bootJar`. Kết quả từng run có `environment.json`, `gradle.log`, `build/test-results/test/TEST-*.xml` và `build/reports/`. Probe lặp dùng helper cục bộ `RepeatOverlap.java` cùng classpath Gradle, chọn đúng method bằng JUnit Launcher. Có cảnh báo biên dịch helper về enum Status.STABLE, exit 0. Có thể chạy riêng một cặp qua `.\gradlew.bat test --tests "*MultiAgentPlanningStrategyTest.plannerRepairAndCriticOverlapAtTransport*" --rerun-tasks` trong thư mục backend. Kết quả CI trên commit tài liệu cuối được ghi tại [PR #17](https://github.com/PhDuy2005/NoteRepo-DoAn2/pull/17/checks).

## Final Acceptance

### Test Plan · Final Acceptance

Tái sử dụng [T00–T09](../../dev-plan/W11-e2e-evaluation/test-plan-report.md) theo lệnh và artifact ở từng pha. Đối chiếu phạm vi source, kết quả âm và các ngoại lệ trước khi tổng hợp [ma trận](acceptance-criteria.md#final-acceptance).

### Test Report · Final Acceptance

- **PASS** kiểm tra phạm vi bằng `git diff --name-only 599c1a2 1c43f2f -- BE FE` và `git log --oneline 599c1a2..1c43f2f -- BE/EduMate/EduMate/src/main`. Có thay đổi ở PlanningNativeTransport, PlanningProvider, PlanningProviderConfiguration, SingleAgentPlanningStrategy và TraceRecorder, gồm guard `d90daf6` và retry `69c28e8`. Có thể ảnh hưởng dispatch, phục hồi và trace.
- **PASS** [Phase 5.2](#phase-52--full-regression-và-static-analysis-offline) tại `599c1a2` sau chạy lại. Regression lọc 429/429 trùng với một phần backend mặc định 808 PASS, 35 SKIP opt-in, 0 FAIL. FE 346/346. Coverage FE đầy đủ và chấm lại E30 NOT RUN. [Windows native](#sol-t06--windows-native-offline-rehearsal) có Regression lọc 429/429, không thay thế full gate.
- **NOT RUN** hồi quy mới, live, matched và Ollama trong Final Acceptance. AC08 NOT VERIFIED cho hồi quy bản cuối. Các lệnh, lần FAIL trước khi chạy lại và danh sách skip giữ nguyên tại nguồn. [T06](#sol-t06-online) và [T07](#t07-live-product) giữ FAIL theo từng phép kiểm.
- **PASS** đối chiếu ID bằng `python -X utf8 -c "import re,pathlib as p,collections as c; d=p.Path('document'); r=r'^\| ((?:FR|BR|NFR)-[A-Z]+-\d+|AC0[1-8]) \|'; ids=lambda f:c.Counter(re.findall(r,f.read_text(encoding='utf8').split('## Phase 5.3.5')[0],re.M)); assert ids(d/'agent-report/dev-note/W11-e2e-evaluation/acceptance-criteria.md')==ids(d/'approved-application-docs/requirements_analysis.md')+c.Counter('AC%02d'%i for i in range(1,9))"`. Đủ 24 FR, 17 BR, 10 NFR và 8 AC, mỗi ID một dòng.

## Phase 5.3.5

### Test Plan

Đối chiếu checksum, 120 ID mỗi nhóm, snapshot, trạng thái JUnit, mẫu số M1–M6, chênh lệch từng cặp và phân vị offline. Kiểm tra tổng phút theo task, click UI, ngân sách quan sát, tệp hình và liên kết. [Nguồn](evidence.md#phase-535).

### Test Report · 29/12/2026

Chạy từ gốc repo với Node.js 22. Lệnh đầu chỉ cần khi trích lại từ capture cục bộ. Các lệnh sau dùng dữ liệu đã lưu trong repo. Render dùng Playwright của FE và Chrome cục bộ ở chế độ offline.

```powershell
$d = 'document/agent-report/dev-note/W11-e2e-evaluation/phase-5-3-5'
node "$d/extract.cjs"
node "$d/build.cjs"
node "$d/figures.cjs"
node "$d/render.cjs"
node "$d/verify.cjs"
```

- **PASS** trích xuất, tính toán và đối soát 240 ô, 1.856 dòng task, 240 cặp dự kiến. Đã so với checksum offline, tổng live theo tài khoản và chênh lệch offline gốc.
- **PASS** xuất và xem ba hình SVG, kiểm tra biên chữ và PNG 2400 × 1320. [Bảng và hình](phase-5-3-5/README.md).
- **NOT RUN** thêm live, matched, Ollama và test ứng dụng. Phase này chỉ phân tích bằng chứng hiện hữu.

## T07 Live Product

### Test Plan

Theo [W11-T07-01](../../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-t07-01--quyết-định-mở-t07-sol), chạy Sol theo thứ tự Product seed 19377 với Supervisor tự quyết định. Kiểm snapshot nghiệp vụ và policy trước khi gọi model, kiểm oracle và đối chiếu từng dispatch với usage tại guard. Giữ mọi outcome, gồm cả fallback. Không chạy matched hay Ollama.

### Test Report · 29/12/2026

**Đã chạy 120/120 ô, 120 terminal, 120 lịch qua oracle, 15/15 click có render.** JUnit **PASS 117, FAIL 3**. [Dữ liệu từng ô](sol-t07-120.json) · [Lệnh và bằng chứng](evidence.md#t07-live-product)

Mỗi cấu hình có 24 lượt. Thời gian backend từ nhận đến terminal tính bằng ms, gồm mọi outcome, không thiếu mẫu. Phân vị nội suy theo M4.

| Cấu hình | SUCCESS | PARTIAL | FALLBACK | p50 | p95 | Max | Dispatch | Token quan sát | Tool / delegation / repair |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| E0 | 24 | 0 | 0 | 616 | 1.015,20 | 1.053 | 0 | 0 | 0 / 0 / 0 |
| E1 | 24 | 0 | 0 | 4.746 | 16.205,45 | 18.763 | 24 | 78.772 | 0 / 0 / 0 |
| E2 | 20 | 0 | 4 | 14.099 | 20.612,55 | 25.436 | 105 | 101.649 | 96 / 0 / 0 |
| E3 | 21 | 3 | 0 | 28.565,5 | 46.149,60 | 49.374 | 254 | 187.761 | 254 / 52 / 22 |
| E4 | 20 | 4 | 0 | 27.128 | 45.446,25 | 46.804 | 262 | 192.424 | 262 / 54 / 24 |

**Chất lượng.** 85/96 lượt yêu cầu AI có SUCCESS đúng strategy và candidate đã xác minh. 82/96 còn có trace đạt kiểm tra đầy đủ của witness. Verdict đầu hợp lệ ở 44/44 lượt có bằng chứng, thiếu 52/96, E0 N/A. 117/117 vector có baseline khớp baseline, thiếu 3 bộ metrics. Có 30/117 lịch còn thiếu phút so với nhu cầu. Oracle đạt không bảo đảm đáp ứng hết nhu cầu. Xem trường `quality` cho phân bổ, sức chứa, sở thích và số phiên. Không suy ra tối ưu.

**Đối chiếu ghép cặp.** Trung vị chênh lệch terminal so với E0 theo cùng workload, lần lặp và tài khoản lần lượt là E1 +3.945,5 ms (24 cặp), E2 +13.501 ms (24), E3 +28.419 ms (23), E4 +26.525 ms (23). Loại hai cặp khác tài khoản ở C01 lần 3. E3 có 0/24 lượt chồng lấn HTTP child, E4 có 5/24. Số batch đủ điều kiện và được chọn chưa xác minh độc lập. Cả 7 PARTIAL đều do STEP_LIMIT. Không suy ra hiệu quả nhân quả của chạy song song.

**PERF-01 PASS.** C12 có 12/12 click E0/E1/E2/E4 hiển thị đúng run và revision, không reject hoặc draft sai. p50/p95/max click đến render là 16.224,5 / 44.757,45 / 47.321 ms. E3 experimental 3/3, tương ứng 42.447 / 43.395,6 / 43.501 ms. Không thiếu mẫu hoặc vi phạm 55/60 s theo các phép đo này. Toàn bộ 120 ô có queue + compute tối đa 49.324 ms. Matched DEFERRED, Gate D NOT VERIFIED, mặc định WORKFLOW.

**Tài khoản và usage.** A và B ở mốc 13 ô bên dưới. Theo [W11-T07-03](../../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-t07-03--tiếp-tục-sau-lỗi-xác-thực), C chạy 107 ô, gồm 98 SUCCESS, 7 PARTIAL, 2 FALLBACK, 612 dispatch, 536.444 token, ước tính 2,857035 USD. Tổng 645/1.344 dispatch, có usage cho 643 lượt, 524.895 token vào và 35.711 token ra. Ước tính 2,981585 USD chỉ cho phần quan sát, chưa tính dự phòng. Số request upstream và hóa đơn NOT VERIFIED.

**Sai lệch đo.** Ba JUnit FAIL ở E2 gồm hai lượt C01 dưới đây và C02 lần 2. C02 có PROTOCOL_ERROR, ứng dụng lưu lịch dự phòng. Guard có usage của cả 4 HTTP 200 nhưng trace thiếu token. Sau khi đối soát, giữ nguyên FAIL, tiếp tục 96 ô từ C02 lần 2 E3. Từ đó witness ghi INCOMPLETE_USAGE khi thiếu token trong trace, bỏ qua kiểm tổng token của trace đó. Cả ba E2 của C06 và E2 lần đầu C12 thuộc trường hợp này. C12 lần đầu E2 cũng FALLBACK do PROTOCOL_ERROR. Không coi 117 JUnit PASS là 117 trace đầy đủ. Guard vẫn dừng khi gateway thiếu usage. Các thay đổi runner và tài khoản giới hạn khả năng so sánh.

### Mốc lịch sử sau 13 ô

**Dừng theo L02 C sau 13/120 ô, tất cả thuộc C01.** [Dữ liệu từng ô](sol-t07-checkpoint.json) · [Lệnh và bằng chứng](evidence.md#t07-live-product)

| Tài khoản | JUnit PASS / đã thử | FALLBACK và JUnit FAIL | Dispatch | Token quan sát | Ước tính USD từ usage |
|---|---:|---:|---:|---:|---:|
| A trước đổi | 4/5 | 1 | 14 | 9.203 | 0,047525 |
| B sau đổi | 7/8 | 1 | 19 | 14.959 | 0,077025 |

Tại C01-product-3-E2, gateway ghi lỗi xác thực OAuth 401 lúc 10:03:14 UTC+7 và trả HTTP 503 không có usage. Guard dừng với `USAGE_UNKNOWN`. Ứng dụng lưu lịch dự phòng sau 2.315 ms. Oracle đạt 60 phút ở cả 13 ô, gồm hai lượt dự phòng. Guard có usage cho 31/33 dispatch. Không gán 0 token cho hai lượt còn thiếu. Chưa đủ căn cứ so sánh các strategy. 107 ô **NOT RUN**, bắt đầu từ C01-product-3-E3, gồm cả 15 click C12.

**Mốc dừng đổi tài khoản · 5/120 ô đã thử.** C01 lần 1 có E3, E4, E0 và E1 **PASS**. E2 **FAIL** tại W11ProductWitness.java:118 khi owner yêu cầu dừng. Ứng dụng lưu FALLBACK, PROVIDER_FAILED sau 3.155 ms, oracle đạt 60 phút. Không dùng ô bị gián đoạn để suy ra chất lượng Sol. 115 ô **NOT RUN** tại mốc này.

Guard ghi 14 dispatch, 13 phản hồi có 8.901 token vào và 302 token ra. Gateway ghi thêm một hàng 494/15 cùng tài khoản và thời gian, thiếu ID liên kết nên usage của dispatch cuối vẫn **NOT VERIFIED**. Tổng ước tính bảo thủ cho 13 phản hồi là 0,047525 USD. Nếu tính dự phòng thêm 509 token thì tổng dự trù là 0,050145 USD. Hóa đơn **NOT VERIFIED**.

Lượt đầu C01-product-1-E3 **PASS** ở JUnit, oracle hợp lệ, 6 dispatch và 3.140 token. PowerShell **FAIL** sau khi xuất CSV do kiểm tra `$checks.Count` trên một đối tượng đơn. Đã tái hiện lỗi với chính CSV đó và sửa cách đếm thành `@($checks).Count` trong bản chạy tiếp. Giữ ô E3, đối soát đủ 6 ID, bắt đầu phần còn lại từ E4 với 119 ID và tối đa 1.338 dispatch. Đã trừ 3.140 token và 0,016390 USD ước tính khỏi ngưỡng theo dõi. Các mốc T06 dưới đây có trước quyết định cho chạy T07.

## Sol T06 online

### Test Plan

Chạy 15 lượt trên C01 theo [thứ tự và tiêu chí đã khóa](l02-c/sol-t06-runtime-lock.json). Mỗi nhóm có ba lượt. E2 kiểm tra Single-agent ở điều kiện bình thường (01–03) và khi proxy làm sai tham số tool đầu tiên (04–06). E3 chạy tuần tự (07–09). E4 chạy song song (10–12), sau đó kiểm tra hủy khi hết hạn (13–15). Ở 13–15, proxy giữ phản hồi Planner sau khi chuyển yêu cầu đi để kiểm tra hành vi dự phòng.

Đối chiếu riêng kết quả Java, trạng thái ứng dụng, oracle lịch 60 phút và [từng tiêu chí nghiệm thu](acceptance-criteria.md#sol-t06-online). Supervisor E3/E4 chạy theo kịch bản. Planner và Critic gọi Sol khi được điều phối. [Nguồn dữ liệu và lệnh chạy](evidence.md#sol-t06-online)

### Test Report · 29/12/2026

**Sau sửa, 12/12 lượt yêu cầu tạo lịch đều thành công.** Cả 3 lượt cố ý gây timeout đều chuyển sang dự phòng trong hạn. Java và bộ chạy báo **PASS 15/15**, nhưng **0/3** lượt thử tham số sai phục hồi ngay phản hồi kế tiếp.

| Chỉ số | [Trước sửa](sol-t06/before.json) | [Sau sửa](sol-t06/after.json) |
|---|---:|---:|
| Java PASS | 3/15 | 15/15 |
| Ứng dụng SUCCESS, chỉ tính 01–12 | 5/12 | 12/12 |
| FALLBACK theo dự kiến, chỉ tính 13–15 | 3/3 | 3/3 |
| Oracle đạt 60 phút, gồm cả lịch dự phòng | 15/15 | 15/15 |
| HTTP 200 có usage tại gateway | 64/64 | 90/90 |
| Token đầu vào | 29.869 | 49.070 |
| Token đầu ra | 1.559 | 2.851 |
| Tổng token | 31.428 | 51.921 |
| Chi phí ước tính (USD) | 0,164935 | 0,273860 |

**Cách đọc kết quả.** Năm lượt 07–10 và 12 trước sửa đã tạo được lịch nhưng Java đếm 8 HTTP request thành 8 lần chạy Planner. Trace cho thấy chỉ có 2 lần chạy. Vì vậy mức tăng Java PASS bao gồm cả việc sửa phép đo. Tổng token cũng tăng vì nhiều lượt đi đến bước nộp lịch thay vì dừng sớm.

### Đối chiếu L03 và L04

Ngày 29/12/2026, [đối chiếu dữ liệu đã lưu](evidence.md#kiểm-tra-offline-l03-và-l04) **PASS** cho cả hai đợt. Không ghép mẫu, chạy lại hay thay thế ID. **Sol L03 FAIL** vì [04–06](acceptance-criteria.md#sol-t06-online) đều cần thêm một lượt sau phản hồi rỗng. Kết quả cuối đúng không đáp ứng yêu cầu phục hồi ở phản hồi kế tiếp.

Theo [quyết định owner](../../dev-plan/W11-e2e-evaluation/minor-adr.md#amendment-w11-03l03--approved-skip), Ollama **NOT RUN** (0/15), capability **NOT VERIFIED**. Không chuyển quota sang Sol. **T07 Live Product NOT RUN** (0/120), chưa mở bước chuẩn bị live hoặc cấp quyền chạy và chi tiêu.

Kiểm tra tĩnh ma trận có sẵn **PASS**. Seed 19377, 120 ID đúng thứ tự ledger, mỗi cấu hình có 24 cặp workload và repetition khác nhau. C12 có 15 ô dự kiến, gồm 12 NFR và 3 E3 experimental. Mặc định **WORKFLOW**, matched **DEFERRED**, compute 55 s và terminal 60 s từ `acceptedAt`.

| Cấu hình | Strategy theo [manifest](t06-t07/comparative-manifest.json) | Trần dispatch mỗi ô |
|---|---|---:|
| E0 | DETERMINISTIC | 0 |
| E1 | WORKFLOW | 4 |
| E2 | SINGLE_AGENT | 12 |
| E3 | MULTI_AGENT tuần tự | 20 |
| E4 | MULTI_AGENT song song khi đủ điều kiện và được chọn | 20 |

**Guard live T07 NOT VERIFIED.** [Guard](../../../../scripts/w11-campaign/guard.cjs) khai báo trần 1.344 dispatch cho T07 Product. [Binding offline](../../../../scripts/w11-campaign/manifest.cjs) chỉ dùng loopback. [Adapter live](../../../../scripts/w11-campaign/live-adapter.cjs) khóa T06-SOL-01 và [transport trong repo](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/planning/provider/W11ComparativeTransport.java) giới hạn C01-E2. [OWNER_ESTIMATE](../../../../scripts/w11-campaign/resources.cjs) chỉ áp dụng cho T06-OPENAI. Chưa chứng minh E0 không gửi request và mọi dispatch E1–E4 đi qua guard trên đường live T07. Phê duyệt đếm tại guard → gateway của Sol T06 không tự áp dụng cho T07.

### Chi tiết 15 lượt

ID viết tắt cho `T06-SOL-NN`. Hai cột “trước” lấy từ đợt đầu. Các cột còn lại thuộc đợt sau sửa, khi cả 15 lượt đều PASS Java. Thời gian đo từ lúc nhận yêu cầu đến trạng thái cuối. HTTP chỉ đếm yêu cầu qua gateway. Dấu — chỉ phép đo không áp dụng.

| ID | Java trước | Ứng dụng trước | Ứng dụng sau | Thời gian (ms) | HTTP | E2 thử lại | Planner/Critic chồng lấn (ms) |
|---|---|---|---|---:|---:|---:|---:|
| 01 | FAIL | FALLBACK | SUCCESS | 14783 | 4 | 0 | — |
| 02 | FAIL | FALLBACK | SUCCESS | 12626 | 5 | 1 | — |
| 03 | FAIL | FALLBACK | SUCCESS | 13333 | 5 | 0 | — |
| 04 | FAIL | FALLBACK | SUCCESS | 13904 | 6 | 1 | — |
| 05 | FAIL | FALLBACK | SUCCESS | 19931 | 7 | 1 | — |
| 06 | FAIL | FALLBACK | SUCCESS | 15843 | 6 | 1 | — |
| 07 | FAIL | SUCCESS | SUCCESS | 21180 | 9 | — | 0,000 |
| 08 | FAIL | SUCCESS | SUCCESS | 23260 | 9 | — | 0,000 |
| 09 | FAIL | SUCCESS | SUCCESS | 20702 | 9 | — | 0,000 |
| 10 | FAIL | SUCCESS | SUCCESS | 16329 | 9 | — | 3193,808 |
| 11 | FAIL | FALLBACK | SUCCESS | 16357 | 9 | — | 3574,870 |
| 12 | FAIL | SUCCESS | SUCCESS | 16085 | 9 | — | 2552,550 |
| 13 | PASS | FALLBACK | FALLBACK | 55055 | 1 | — | — |
| 14 | PASS | FALLBACK | FALLBACK | 55059 | 1 | — | — |
| 15 | PASS | FALLBACK | FALLBACK | 55060 | 1 | — | — |

- **01–06 · Single-agent.** Trước sửa, 6/6 lượt dừng với `PROTOCOL_ERROR`. Sau sửa, các lượt 02, 04, 05 và 06 đều dùng một lần thử lại và nộp được lịch. Riêng 04–06, proxy nhận lại `INVALID_ARGUMENTS` đúng ID nhưng phản hồi kế tiếp rỗng. Bộ chạy chấp nhận việc hoàn thành sau thử lại nên kết quả Java không biểu thị đạt tiêu chí phục hồi tức thời.
- **07–12 · Multi-agent.** E3 trung bình 21,714 giây, E4 trung bình 16,257 giây. Chênh lệch 5,457 giây tương ứng giảm 25,1% so với E3. Đây là quan sát trên ba lượt mỗi nhóm, cùng một fixture và chạy E3 trước E4. Không suy rộng mức giảm cho tải thực tế. Thời gian chồng lấn là tổng phần giao của các HTTP request thuộc lần Planner sửa lịch với Critic, loại trừ khoảng nghỉ giữa các request.
- **11 · Chuẩn bị phương án.** Đợt trước có 0 phương án hợp lệ và `PROVIDER_FAILED` tại Supervisor. Hai tình huống offline, vi phạm cutoff và tham số sai, đều tái hiện được chuỗi lỗi. Chưa xác định tình huống nào xảy ra ở lượt gốc. Sau sửa, 6/6 lượt 07–12 vào batch ngay lần đầu. Nhánh chuẩn bị lại chỉ được xác minh offline.
- **13–15 · Timeout.** Đợt trước, lượt 13 ghi `DELEGATION_FAILED` và làm bộ điều khiển dừng dù Java PASS. Đợt sau, cả ba ghi `COMPUTE_DEADLINE_EXCEEDED`, đóng kết nối, không có phương án đã xác minh và lưu lịch dự phòng sau 55,055–55,060 giây.

**Phạm vi kết luận.** Gate D **NOT VERIFIED**. Kết quả không bao gồm T07, thử nghiệm giao diện hay đánh giá nhiều bộ dữ liệu. Các mục bên dưới ghi lại mốc offline và preflight trước khi chạy online.

## Sol T06 · Windows native offline rehearsal

| Kiểm tra | Kết quả thực tế |
|---|---|
| JVM guard, JDK 21 | **PASS** Socket và NIO đến proxy/DB loopback, từ chối cổng loopback khác và địa chỉ ngoài; từ chối gỡ guard và tạo process con. `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/w11-campaign/native-isolation.ps1 -EvidenceDirectory .tmp/evidence/w11/native-jvm-03`. Log tại `native-jvm-03/{compile,probe}.log`. Đây là kiểm tra JVM, không chứng minh cô lập OS hoặc chặn JNI/native. |
| JVM guard có cleanup | **PASS** probe ở `native-jvm-05` cả khi `W11_INSTALL_REHEARSAL_GUARD=1`: các phép kiểm trên vẫn đạt và caller probe không được gọi cleanup. Lệnh: `$env:W11_INSTALL_REHEARSAL_GUARD='1'; powershell -NoProfile -ExecutionPolicy Bypass -File scripts/w11-campaign/native-isolation.ps1 -EvidenceDirectory .tmp/evidence/w11/native-jvm-05`. Caller check hỗ trợ lifecycle test không đối kháng, không phải OS isolation. |
| Node regression khi phát triển | **FAIL** 1/71 ở mỗi lượt `native-node-01` và `native-node-02`: runtime manifest cũ khi mã nguồn được sửa song song; 70/71 còn lại PASS, 0 skip. Lệnh: `$env:W11_CAMPAIGN_EVIDENCE=(Resolve-Path .tmp/evidence/w11/<run>).Path; node --test scripts/w11-campaign/guard.test.cjs scripts/w11-campaign/resources.test.cjs scripts/w11-campaign/live-adapter.test.cjs`. Log `node-test.log` ở từng run. Cần refresh snapshot và chạy lại khi mã ổn định. |
| Controller rehearsal đầu tiên | **FAIL** `controller-rehearsal-01` do controller xử lý sai `acceptedAt` dạng ISO. Lệnh của phiên bản runner lúc đó: `node scripts/w11-campaign/rehearse-sol.cjs controller-rehearsal-01 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin`. Sau khi dừng wrapper, MySQL con cần được dọn riêng. |
| Gradle worker với guard kích hoạt lúc khởi động | **FAIL** tại `controller-rehearsal-02`: guard từ chối socket loopback cổng động mà Gradle Test Executor dùng cho IPC trước khi chạy test; wrapper được dừng thủ công. Lệnh: `node scripts/w11-campaign/rehearse-sol.cjs controller-rehearsal-02 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin .tmp/evidence/w11/native-jvm-03`. `runner.err` ghi `SecurityException`; artifact tại `.tmp/evidence/w11/controller-rehearsal-02-controller/`. Không suy ra app/worker đã qua proxy từ lượt này. |
| Guard sau Gradle handshake | **FAIL** `controller-rehearsal-03`: guard cài trước Spring context ảnh hưởng khởi tạo Mockito và cleanup của Gradle. Controller ghi 0 dispatch và chưa mở attempt; không suy ra thành công từ lượt này. Lệnh như trên với ID `controller-rehearsal-03`; report tại `.tmp/evidence/w11/controller-rehearsal-03-controller/report.json`. |
| Rehearsal E2, guard sau Spring context | Test fixture `C01-E2` **PASS** tại `controller-rehearsal-04`: exit 0, 2 dispatch qua guard, ID tool `valid` được phát và trả lại. Lệnh như trên với ID `controller-rehearsal-04`; `app_test/results.csv`, `native-dispatch-ids.json`, `native-tool-ids.json` và controller `audit.jsonl` là evidence. Tuy Gradle exit 0, `app_test/gradle.log` ghi `SecurityException` khi Gradle reset guard. Controller report ghi outcome `T06-SOL-01` **OUTCOME UNKNOWN**, 14 attempt sau **NOT RUN**; chưa chứng minh controller đã ghi outcome. Guard chỉ cài sau context, nên các socket mở trước đó ngoài phạm vi kiểm tra. |
| Rehearsal có thay đổi source đồng thời | **FAIL** `controller-rehearsal-05`: một dispatch nhận 502, guard dừng `USAGE_UNKNOWN`, test báo assertion `Expecting actual not to be empty`; XML ghi `NoClassDefFoundError` trong fixture handler. `@AfterAll` báo `NoSuchMethodException` do guard đã compile trước khi method cleanup được thêm. Không dùng lượt này xác minh cleanup hoặc outcome. Report và log nằm tại `.tmp/evidence/w11/controller-rehearsal-05-controller/`; XML tại thư mục `controller-rehearsal-05/app_test/xml/`. |
| Rehearsal với cleanup | **FAIL** tổng thể `controller-rehearsal-06`: test C01-E2 và build Gradle PASS, có 2 dispatch, không còn lỗi reset SecurityManager trong log; runner trả mã 1 vì phát hiện `PlanningApplyConcurrencyIntegrationTest.java` đổi trong lượt. Lệnh: `node scripts/w11-campaign/rehearse-sol.cjs controller-rehearsal-06 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin .tmp/evidence/w11/native-jvm-05`. Evidence `controller-rehearsal-06-controller/{report.json,runner.err}` và `controller-rehearsal-06/app_test/`. Không tính lượt này là tích hợp PASS. |
| Rehearsal cuối | **PASS** offline `controller-rehearsal-07`: test C01-E2 1/1, 2 dispatch có usage qua proxy/fixture, ID tool `valid` phát và trả lại, oracle đạt, controller ghi `T06-SOL-01: SUCCESS` trong rehearsal và 14 attempt còn lại **NOT RUN**. Không còn lỗi reset guard trong log. Lệnh: `node scripts/w11-campaign/rehearse-sol.cjs controller-rehearsal-07 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin .tmp/evidence/w11/native-jvm-05`. Evidence tại `.tmp/evidence/w11/controller-rehearsal-07/app_test/` và `controller-rehearsal-07-controller/`. Đây là fixture offline, không phải kết quả T06 live. |
| Node regression cuối | **PASS** 72/72, 0 skip. Dùng lệnh Node ở dòng phát triển với `W11_CAMPAIGN_EVIDENCE` trỏ `.tmp/evidence/w11/native-node-final-01`; log `node-test.log`. Sau khi source ổn định, `node scripts/w11-campaign/refresh-manifests.cjs --write` rồi `node scripts/w11-campaign/refresh-manifests.cjs --check` **PASS**. `git diff --check` **PASS**. |
| Java Regression | **PASS** 429/429, 0 FAIL, 0 SKIP, runner exit 0 và source integrity đạt ở `native-java-regression-02`; evidence `app_test/{gradle.log,results.csv,xml/}`. Lệnh: `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/w11-regression-runner-02/w11.ps1 -Run native-java-regression-02 -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13412 -Suite Regression`. Bản sao runner trong `.tmp/w11-regression-runner-02/` chỉ đổi `Set-Location` sang root tuyệt đối và thêm `--project-cache-dir` riêng. Lượt `native-java-regression-01` trước đó **FAIL** với 8 lỗi classpath và source đổi; evidence được giữ nguyên. Đây là regression lọc, không phải full gate. |
| Java `checkstyleTest` | **PASS** sau khi sửa thứ tự import. Từ `BE/EduMate/EduMate`: `.\gradlew.bat --offline --no-daemon --console=plain checkstyleTest`. Report `BE/EduMate/EduMate/build/reports/checkstyle/test.html`; console log không được lưu riêng. |
| OS egress isolation trên Windows native | **NOT VERIFIED**. WFP chưa được cài hoặc kiểm thử với token hiện tại; không có attestation OS. |
| T06 live | **NOT RUN**. Không suy ra kết quả hoặc quyền chạy live từ rehearsal. |

Để chạy lại với evidence mới, từ root checkout dùng các lệnh dưới đây; thay `my-new-run` nếu các thư mục đã tồn tại. Cần JDK 21, Node và MySQL portable tại đường dẫn đã nêu. Không chạy đồng thời việc sửa source backend trong lượt kiểm tra toàn vẹn.

```powershell
$env:W11_INSTALL_REHEARSAL_GUARD='1'
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/w11-campaign/native-isolation.ps1 -EvidenceDirectory .tmp/evidence/w11/my-new-run-guard
Remove-Item Env:W11_INSTALL_REHEARSAL_GUARD
node scripts/w11-campaign/rehearse-sol.cjs my-new-run .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin .tmp/evidence/w11/my-new-run-guard
node scripts/w11-campaign/refresh-manifests.cjs --check
New-Item -ItemType Directory .tmp/evidence/w11/my-new-run-node | Out-Null
$env:W11_CAMPAIGN_EVIDENCE=(Resolve-Path .tmp/evidence/w11/my-new-run-node).Path
node --test scripts/w11-campaign/guard.test.cjs scripts/w11-campaign/resources.test.cjs scripts/w11-campaign/live-adapter.test.cjs
```

## Sol T06 · Live preflight

**BLOCKED** tại baseline `719bf25306b9660e8d907d8500db915deb8a3312`. Owner duyệt offline preflight và đóng F01–F04. [CI `verify` SUCCESS](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52323292541)

| Kiểm tra | Kết quả và phạm vi |
|---|---|
| Route/model cấu hình local | **PASS** kiểm tra tĩnh. SHA-256 của base local trùng hồ sơ L01. Có một listener trên cổng cấu hình HTTP loopback. Model yêu cầu đúng `cx/gpt-6.2-sol`. |
| Pin account cho route hiện tại | **PASS** kiểm cấu hình ngày 29/12/2026. Selector `fill-first`, #1 là connection active duy nhất và đủ điều kiện theo bộ lọc model. #2–#6 disabled. Credential local vẫn không giới hạn truy cập. Account và model upstream thực tế của T06 **NOT VERIFIED**. |
| Gửi lại sau auth refresh | **NOT RUN** trên runner Sol. Kiểm tĩnh xác nhận giới hạn môi trường: bản cài `0.6.3` có thể refresh rồi replay sau 401/403. Owner đã duyệt [hard cap tại guard → gateway](../../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-l02-c--đề-xuất-ranh-giới-đếm-dispatch-cho-sol-t06) ngày 29/12/2026. Số HTTP request vật lý upstream **NOT VERIFIED**. |
| Bảng giá ước tính Sol | **PASS** preflight dùng bảng giá owner cung cấp cho T06 trên connection #1. Guard chấp nhận dùng để theo dõi ngưỡng USD theo usage quan sát được. Billing và account/model của response Sol **NOT VERIFIED**. |
| Manifest Sol | **PASS** cho 15 attempt đã khóa, đúng thứ tự và 252 dispatch cộng theo cap từng attempt. T06 có hard cap 300, ngưỡng 1.500.000 token và 10 USD. Các mục campaign ID, effective policy và prompt/tool/schema hash còn trống cho lần bind runtime. |
| Guard và fail-closed offline | **PASS** 64/64, 0 skip. Kiểm thiếu usage/rate card, route/model lệch, counter/trace lỗi và controller restart từ chối grant cũ. Lần gọi đầu **FAIL** 3/64 do thiếu biến đường dẫn evidence và fingerprint cũ của `PlanningProvider.java` sau lần đổi import. Lượt có đường dẫn evidence riêng và fingerprint đồng bộ **PASS**. |
| Java Campaign | **PASS** 41/41, 0 skip. App/worker chạy với MySQL fixture riêng và upstream loopback. |
| Egress offline với Node và JVM | **PASS** cả hai. Mỗi lượt có 0 default route, 2 bypass TCP bị từ chối, một ingress và một upstream cùng dispatch ID. Guard ghi usage rồi dừng sau 503 ngoài probe. Lượt JVM đầu dùng build cũ trả 409 thay vì 503. Lượt dùng build mới của Campaign **PASS**. |
| Live binding, egress và fail-closed trên runner Sol | **NOT RUN**. Hai entry point controller/proxy hiện nhận grant `OFFLINE_ONLY`. Java binding đã kiểm dùng proxy fixture. Cần nối chính runner vào proxy với route/account đã xác nhận, bảo đảm app/worker chỉ tới proxy, và kiểm lại guard trên topology này trước khi mở live. |
| T06 live | **NOT RUN**, 0/15. Cần quyền thực thi và chi tiêu T06 riêng của owner. |
| Smoke một lượt qua JVM và guard | **PASS** offline ngày 29/12/2026. Một ingress và một upstream fixture cùng dispatch ID, 0 default route, hai kết nối bypass bị từ chối. Sau HTTP 503, guard ghi usage rồi đóng campaign. Rate card của fixture là dữ liệu tổng hợp. Sol live **NOT RUN**. |
| Admission tuần tự Sol qua controller | **PASS** offline. Controller nạp đúng 15 ID và tổng cap 252, mở từng attempt theo ordinal và ghi cutoff từ `acceptedAt`. Hai request tổng hợp tới upstream fixture, 13 ô còn lại **NOT RUN**. Guard từ chối gửi trước khi mở, gửi lại attempt đã ghi outcome và gửi vào attempt kế tiếp chưa mở. Mở sai ordinal đóng listener. Guard chờ dispatch đang xử lý trước khi mở attempt tiếp theo và dừng khi outcome lệch manifest. |

Binding tuần tự dùng route và rate card tổng hợp trong fixture. `runtimeRevision` cùng `sourceSha256Lf` trong manifest Sol tiếp tục mô tả baseline đã khóa; fingerprint working tree được lưu riêng và phải kiểm lại khi code ổn định. Binding route/account/model hiệu lực vẫn chờ xác minh trước khi khóa runtime live.

Chạy kiểm tra admission tuần tự, manifest, controller restart, tranh quota và cutoff bằng lệnh sau từ gốc checkout. Kết quả **PASS 9/9**, evidence gồm `targeted-tests.log`, `controller-restart-audit.jsonl` và `sol-sequence-audit.jsonl`.

```powershell
$env:W11_CAMPAIGN_EVIDENCE = (Resolve-Path .tmp/evidence/w11/sol-sequence-562da95f).Path
node --test --test-name-pattern 'Sol sequence|frozen manifest|controller process replacement|last slot is atomic|55s cutoff' scripts/w11-campaign/guard.test.cjs scripts/w11-campaign/resources.test.cjs
```

Chạy lại lệnh JVM isolation bên dưới sau khi cập nhật guard. Kết quả **PASS 1/1** với hai kết nối bypass bị từ chối, 0 default route, 1 dispatch tới fixture và stop sau 503. Log `.tmp/evidence/w11/sol-jvm-isolation-c17f0556/java-isolation.log`. Topology runner Sol với gateway thật **NOT RUN**.

Audit cấu hình account pin **PASS**. Base `/v1` khớp L01, chỉ connection #1 đủ điều kiện, selector `fill-first` và adapter khai báo OpenAI Responses. Manifest giữ fingerprint của connection đã cấu hình. Input/output trong bundle khớp ảnh owner. Billing, breakdown cache và model phản hồi của runner Sol **NOT VERIFIED**. Audit đọc cấu hình cục bộ, 0 dispatch provider. Evidence `.tmp/evidence/w11/sol-account-pin-6f7dee62/configured-binding.json`.

```powershell
$env:W11_ROUTE_PACKAGE = Join-Path (npm root -g) '9router'
node --disable-warning=ExperimentalWarning .tmp/evidence/w11/sol-account-pin-6f7dee62/account-pin.cjs
$env:W11_CAMPAIGN_EVIDENCE = (Resolve-Path .tmp/evidence/w11/sol-binding-tests-6bbdb4bd).Path
node --test --test-name-pattern 'frozen manifest|Sol sequence|incomplete or unbound price evidence|unexpected provider errors' scripts/w11-campaign/resources.test.cjs
```

Kiểm manifest, thứ tự admission và fail-closed khi thiếu rate card hoặc gặp lỗi provider **PASS 9/9**. Log `.tmp/evidence/w11/sol-binding-tests-6bbdb4bd/targeted-tests.log`. Audit account ghi file một lần ở cùng thư mục script. Khi chạy lại, sao chép script sang thư mục evidence mới.

Kiểm đường gửi có xác thực guard → gateway fixture **PASS 11/11**. Guard gắn bearer của fixture ở hop outbound. Mỗi lỗi 401, 403, 429, 503, redirect hoặc disconnect ghi đúng một lần gửi, và credential sai định dạng bị từ chối trước khi mở proxy. Gateway thật và OAuth replay upstream **NOT RUN** trong lượt này. Log `.tmp/evidence/w11/sol-auth-guard-b6188ab9/targeted-tests.log`.

```powershell
node --test --test-name-pattern 'no automatic follow-ups|malformed gateway credentials|explicit duplicate' scripts/w11-campaign/guard.test.cjs
```

Lệnh JVM isolation bên dưới chạy lại với gateway fixture yêu cầu bearer riêng. Kết quả **PASS 1/1**. JVM có 0 default route, cả hai kết nối bypass bị từ chối. Fixture xác nhận bearer do guard gắn và đúng một request cùng dispatch ID. Guard ghi usage rồi dừng sau HTTP 503. Log `.tmp/evidence/w11/sol-auth-egress-f7ed3deb/java-isolation.log`.

Nạp binding owner cung cấp trong `.env` vào cấu hình guard và proxy ở chế độ không gửi. Base, model, credential local đang active và fingerprint connection #1 khớp manifest. Guard nạp đủ 15 attempt, dừng với `COST_UNAVAILABLE` trước khi proxy mở listener, 0 dispatch. 54 bản ghi Sol lịch sử của connection #1 có 0 lượt với cache read hoặc cache write dương trong sổ gateway. Chưa có bằng chứng để chốt billing hay phân loại cache write 30m/12h. Evidence `.tmp/evidence/w11/sol-configured-guard-a36b4384/configured-guard.json`.

```powershell
node --disable-warning=ExperimentalWarning .tmp/evidence/w11/sol-configured-guard-a36b4384/configured-guard.cjs
```

Sau khi owner yêu cầu dùng bảng giá đã cung cấp, guard nạp lại đúng binding Sol và chấp nhận basis `OWNER_ESTIMATE` cho T06. Guard ghi nhận phase với đủ 15 attempt, proxy chưa mở listener, 0 dispatch. Ước tính dùng các mức giá trong manifest cho usage quan sát được. Khi usage có cache write nhưng thiếu TTL, hoặc không phân loại được phần input chưa phân bổ, guard dùng mức cao nhất áp dụng trong bảng giá. Báo cáo phân biệt ước tính và billing đã đối soát. Các request OAuth replay mà gateway không báo usage vẫn nằm ngoài độ bao phủ. Evidence mới `.tmp/evidence/w11/sol-estimate-gate-8f5a0772/configured-guard.json`.

```powershell
node --disable-warning=ExperimentalWarning .tmp/evidence/w11/sol-estimate-gate-8f5a0772/configured-guard.cjs
$env:W11_CAMPAIGN_EVIDENCE = (Resolve-Path .tmp/evidence/w11/sol-owner-estimate-16241d54).Path
node --test --test-name-pattern 'Sol owner estimate|Sol sequence|frozen manifest|incomplete or unbound price evidence|both scope thresholds|reverse completion' scripts/w11-campaign/resources.test.cjs
```

Kiểm giá cache, ngưỡng, billing thay thế ước tính và binding **PASS 15/15**. Log `.tmp/evidence/w11/sol-owner-estimate-16241d54/targeted-tests.log`. Kiểm topology live và 15 lượt Sol **NOT RUN**.

Chạy lại bộ kiểm trên với thư mục `.tmp/evidence/w11/sol-owner-estimate-final-0427456c/` và thêm `|Ollama` vào regex của `--test-name-pattern`. Kết quả cuối **PASS 16/16**, gồm kiểm phí 0 USD trên route Ollama local.

### Fingerprint runner Java offline

Bộ Campaign **PASS 41/41**, 0 skip. Fixture sau guard nhận đúng native options `max_tokens=4096`, `n=1`, `parallel_tool_calls=false` và `tool_choice=auto`. E2 ghi một contract. E3 và E4 ghi cùng ba contract theo vai trò, cùng hash policy đã chuẩn hóa, system prompt và tool schema. Manifest khóa các giá trị đối chiếu trong `offlineRuntimeReference`. `projectedSolPolicySha256` lấy policy fixture đã bỏ route và timestamp, rồi thay `fixture-model` bằng `cx/gpt-6.2-sol`. Các hash hiệu lực trên runner live vẫn **NOT VERIFIED**.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run sol-wire-contract-bd5c331e -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13596 -Suite Campaign
node .tmp/evidence/w11/sol-wire-contract-bd5c331e/verify-wire.cjs
```

Evidence ở `.tmp/evidence/w11/sol-wire-contract-bd5c331e/`, gồm `app_test/results.csv`, `app_test/C01-E{2,3,4}-wire-contract.json` và `wire-fingerprints.json`. Để chạy lại, dùng tên `-Run` mới và sao chép verifier sang thư mục mới. Verifier từ chối ghi đè evidence.

### Khả năng kết nối TCP tới gateway

**BLOCKED** cho cách đặt guard và runner cùng bridge cô lập rồi nối thẳng guard tới gateway Windows. Kết nối TCP từ Windows loopback thành công. Container trên bridge W11 `internal` có 0 default route và timeout khi kết nối tới cổng gateway qua `host.docker.internal`. Đối chứng trên default bridge Docker có một default route và kết nối được. Đặt runner trên default bridge làm mất đặc tính cô lập đã kiểm. Giữ runner trên mạng internal; đường từ guard tới gateway còn cần kiểm chứng riêng. Probe chỉ mở rồi đóng socket, 0 HTTP request và 0 model dispatch.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/evidence/w11/sol-topology-677b057f/check-topology.ps1
```

Evidence `.tmp/evidence/w11/sol-topology-677b057f/topology.json`. Lệnh đầu dừng do script lấy sai vị trí đối số cổng Node. Sau khi sửa, phép kiểm hoàn tất và mạng tạm được thu hồi. Dùng thư mục evidence mới khi chạy lại.

Chạy từ gốc checkout. Evidence guard và isolation nằm trong `.tmp/evidence/w11/sol-preflight-153980a4/`.

Audit route sau khi tắt RR dùng script đã lưu trong `.tmp/evidence/w11/sol-route-audit-74c898c8/`. Script đọc cấu hình và bundle cài đặt, lưu kết quả đã lọc vào thư mục evidence mới. Chạy từ gốc checkout với `W11_ROUTE_PACKAGE` trỏ tới thư mục gói đã cài và `W11_ROUTE_EVIDENCE` trỏ tới thư mục evidence mới đã tạo.

```powershell
Get-Content -Raw -Encoding utf8 .tmp/evidence/w11/sol-route-audit-74c898c8/route-audit.cjs | node --disable-warning=ExperimentalWarning
Get-FileHash .tmp/evidence/w11/sol-route-audit-74c898c8/route-account-rate-audit.json
```

Kiểm cấu hình model và nhánh auth retry dùng cùng hai biến môi trường với một thư mục evidence mới.

```powershell
Get-Content -Raw -Encoding utf8 .tmp/evidence/w11/sol-route-auth-a388efa7/chat-auth-audit.cjs | node --disable-warning=ExperimentalWarning
Get-FileHash .tmp/evidence/w11/sol-route-auth-a388efa7/chat-auth-audit.json
```

Audit ngày 29/12/2026 chạy lại hai script trên với cùng thư mục evidence mới `.tmp/evidence/w11/sol-route-audit-3175f99b/`.

Audit xác nhận connection #1 dùng probe sau, với cùng hai biến môi trường trỏ tới gói cài đặt và thư mục evidence mới. Lượt xác minh listener đọc danh sách socket bằng `Get-NetTCPConnection -State Listen -LocalPort` tại cổng lấy từ base URL đã parse, không tạo request HTTP.

```powershell
Get-Content -Raw -Encoding utf8 .tmp/evidence/w11/sol-owner-config-6798552f/binding-static.cjs | node --disable-warning=ExperimentalWarning
Get-FileHash .tmp/evidence/w11/sol-owner-config-6798552f/*.json
```

Kiểm lại fail-closed bằng upstream fixture trong cùng ngày **PASS 7/7**. Thiếu rate card giữ phase đóng. Sau khi thay controller, grant cũ bị từ chối, listener cũ trả `ECONNREFUSED` và upstream chỉ nhận request đã cấp trước khi thay controller. HTTP 401/429/503 và error envelope 200 đều khóa dispatch mới. Egress trên topology Sol live **NOT RUN**.

```powershell
$env:W11_CAMPAIGN_EVIDENCE = (Resolve-Path .tmp/evidence/w11/sol-closed-check-9978495a).Path
node --test --test-name-pattern 'incomplete or unbound price evidence|controller process replacement|unexpected provider errors' scripts/w11-campaign/resources.test.cjs
```

```powershell
gh run view 52323292541 --json headSha,conclusion,jobs
$env:W11_CAMPAIGN_EVIDENCE = (Resolve-Path .tmp/evidence/w11/sol-preflight-153980a4/guard-rerun).Path
node --test scripts/w11-campaign/guard.test.cjs scripts/w11-campaign/resources.test.cjs
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-campaign/isolation.ps1 -Image node:22.22.2-alpine
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run sol-preflight-153980a4-campaign -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13591 -Suite Campaign
$javaImage = 'sha256:66dceb27e72436291ccd1e78716de3b567383298e610d7870963821e18add23f'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-campaign/isolation.ps1 -Image node:22.22.2-alpine -JavaImage $javaImage -JavaRunRoot .tmp/evidence/w11/sol-preflight-153980a4-campaign
```

Smoke một lượt ngày 29/12/2026 chạy lại riêng lệnh JVM isolation ở cuối khối trên. Log mới nằm trong `.tmp/evidence/w11/sol-single-smoke-5dca0536/java-isolation.log`.

[Manifest Sol T06](l02-c/sol-t06-runtime-lock.json) · [Evidence](evidence.md#sol-t06--live-preflight)

## Amendment W11-L02 C

### F04 · Kiểm tra thứ tự import và regression transport

Ngày 28/12/2026, tái hiện trên `d90daf6`, rồi chuyển import `org.springframework.ai` lên trước `org.springframework.beans` trong `PlanningProvider.java`. Diff Java chỉ đổi thứ tự import. Regression dùng HTTP loopback và suite Campaign dùng MySQL fixture riêng.

| Kiểm tra | Kết quả |
|---|---|
| `checkstyleMain` trên `d90daf6` | **FAIL**, đúng một lỗi `CustomImportOrder` tại `PlanningProvider.java:14`. |
| `checkstyleMain` sau sửa | **PASS**, 0 vi phạm. |
| `checkstyleTest` sau sửa | **FAIL**, hai lỗi `LineLength` đã có tại `d90daf6`. `W11CampaignIsolationProbe.java:36` dài 126 ký tự và `W11ComparativeTransport.java:72` dài 121 ký tự, giới hạn 120. |
| `pmdMain` và `pmdTest` | **PASS** cả hai, 0 vi phạm. |
| Regression transport | **PASS** 42 ca offline, 0 FAIL. Workflow, Single-Agent native và Multi-Agent native đi qua HTTP loopback. Ca opt-in `realProviderSpikeWhenConfigured` **NOT RUN**. |
| Suite Campaign | **PASS** 41/41. C01 E0–E4 ghi 0/1/3/6/6 dispatch. Tập ID tại Java, proxy và upstream khớp ở từng ca. |
| Provider live | **NOT RUN**. |

Chạy baseline và regression từ `BE/EduMate/EduMate`. Init script chuyển build và báo cáo vào các thư mục riêng của từng lượt.

```powershell
$before = (Resolve-Path ../../../.tmp/evidence/w11/f04-d90daf6-before).Path
.\gradlew.bat --offline --no-daemon --console=plain --init-script "$before/init.gradle" --project-cache-dir "$before/cache" checkstyleMain

$scratch = (Resolve-Path ../../../.tmp/w11-f04-static-regression).Path
$env:W6_SPIKE_URL = $null
.\gradlew.bat --offline --no-daemon --max-workers=2 --console=plain --continue --init-script "$scratch/init.gradle" --project-cache-dir "$scratch/cache" checkstyleMain checkstyleTest pmdMain pmdTest test --tests '*PlanningProviderTest' --tests '*PlanningProviderTraceTest' --tests '*PlanningProviderTransportDeadlineTest' --tests '*SingleAgentNativeRoundTripTest' --tests '*SingleAgentLimitsTest' --tests '*MultiAgentPlanningStrategyTest' --tests '*MultiAgentTransportCancellationTest'
```

Chạy Campaign từ gốc checkout.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run f04-d90daf6-campaign -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13584 -Suite Campaign
```

Bằng chứng cục bộ dưới `.tmp/evidence/w11/` gồm `f04-d90daf6-before/gradle.log`, `f04-d90daf6-verified/{gradle.log,checkstyle*.xml,pmd*.xml,xml/}` và `f04-d90daf6-campaign/app_test/{gradle.log,results.csv,xml/,*-campaign.json}`.

Sau khi ngắt dòng trong hai fixture, `checkstyleMain`, `checkstyleTest`, `pmdMain` và `pmdTest` đều **PASS**, 0 vi phạm. Regression và live **NOT RUN** trong lượt kiểm định dạng này. Log và XML ở `.tmp/evidence/w11/f04-fixture-line-length/`.

```powershell
# Từ BE/EduMate/EduMate
$scratch = (Resolve-Path ../../../.tmp/w11-f04-fixture-static).Path
.\gradlew.bat --offline --no-daemon --max-workers=2 --console=plain --continue --init-script "$scratch/init.gradle" --project-cache-dir "$scratch/cache" checkstyleMain checkstyleTest pmdMain pmdTest
```

### F01–F03 · Targeted integration

Review `54d8b92` ghi **CONDITIONAL PASS**. Các phép kiểm dưới đây chạy offline với upstream loopback.

| Kiểm tra | Kết quả |
|---|---|
| F01 · Java app/worker qua proxy | **PASS**, suite Campaign 41/41, gồm 12 comparative probes và 18 oracle/mutation checks. C01 E0/E1/E2/E3/E4 có 0/1/3/6/6 physical dispatch. UUID duy nhất theo lượt, tập ID tại Java, proxy ingress và upstream trùng khớp. |
| F01 · Egress Java SDK cô lập | **PASS**. Một probe JVM riêng dùng cùng HTTP binding. Bridge nội bộ có 0 default route, hai đường gọi thẳng upstream đều trả `ECONNREFUSED`. Gửi lại cùng lượt bị từ chối tại Java. Một HTTP tới ingress và một HTTP tới upstream. |
| F02 · Controller restart | **PASS**. Sau kill controller và khởi động tiến trình thay thế, old grant bị từ chối, worker của controller cũ đóng listener, audit giữ nguyên và upstream giữ 1 dispatch. |
| F03 · Provider stop có usage | **PASS**. 401/429/503 và HTTP 200 có error envelope đều giữ usage hợp lệ rồi khóa dispatch. Probe 503 có Retry-After: 0 đi qua một lần. Ngoại lệ fault chỉ có hiệu lực với attempt/status đã đăng ký. |
| Deadline và fallback Java | **PASS**, Phase 2 31/31. Regression 55/60 s, timeout fallback và native rescue đi qua fixture Phase 2. |
| L02 Node | **PASS** 64 checks, 0 FAIL/0 SKIP, gồm test cha và subtest C-T01–C-T06 cùng F02/F03. |
| T06/T07 live | **NOT RUN**. Matched **DEFERRED**. |

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run l02-f01-java-final -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13574 -Suite Campaign
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run l02-f01-phase2 -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13575 -Suite Phase2
$env:W11_CAMPAIGN_EVIDENCE = (New-Item -ItemType Directory .tmp/evidence/w11/l02-f02-f03-final).FullName
node --test scripts/w11-campaign/guard.test.cjs scripts/w11-campaign/resources.test.cjs
$nodeImage = docker image inspect --format '{{.Id}}' node:22.22.2-alpine
$javaImage = docker image inspect --format '{{.Id}}' nhom06-backend:latest
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-campaign/isolation.ps1 -Image $nodeImage -JavaImage $javaImage -JavaRunRoot .tmp/evidence/w11/l02-f01-java-final
```

[AC C1–C6](acceptance-criteria.md#amendment-w11-l02-c) · [Evidence](evidence.md#f01f03--integration-offline)

### Baseline trước F01–F03

#### Test Plan

[Targeted Test Plan W11-L02 C](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#targeted-test-plan-w11-l02-c). Owner duyệt triển khai Amendment C tại `440a9bb`, ưu tiên harness độc lập, rồi giao kiểm C3–C6 sau lượt chạy C1/C2.

#### Test Report

| Phạm vi | Trạng thái |
|---|---|
| C-T01 | **PASS** trên harness. Ba ca tranh slot cuối, biên 0/cap − 1/cap/cap + 1, chuyển phase, overlap khi đủ quota, hủy trước và sau debit, giữ debit sau lỗi và kiểm ceiling đã duyệt. |
| C-T02 | **PASS** trên harness và probe Docker cô lập. 503 + Retry-After: 0 (E1/E2/E4), 429, redirect, auth challenge và disconnect đều có đúng một upstream dispatch cho lượt đã cấp. Replay bị chặn và repair dùng ID mới. |
| C-T03 | **PASS** offline. Tám ca threshold token/cost đúng biên hoặc vượt ở phase/campaign. Hai child đồng thời về ngược thứ tự. Usage/bill trùng giữ nguyên tổng. Đối soát bill thay estimate, kể cả khi tổng giảm dưới ngưỡng sau stop. Ollama loopback giữ 0 phí API và dừng khi có bill dương. |
| C-T04 | **PASS** offline. Usage thiếu, sai kiểu, âm và vượt miền số; hủy/timeout trước và sau khi có usage; thiếu rate card, sai account/route hoặc thiếu phí. Dữ liệu muộn bổ sung snapshot, gate vẫn đóng. |
| C-T05 | **PASS** offline. Tổng tích lũy qua phase, route/model mismatch, counter lệch, trace lỗi và kill/restart. Worker mới vẫn đóng và controller từ chối cấp lại cùng campaign ID. Audit giữ kết quả đã hoàn tất. |
| C-T06 · Harness và manifest | **PASS** offline. E3/E4 trên cặp ID đã khóa có overlap 0/dương tương ứng, đỉnh 1/2. Guard chặn tại đủ 55 s. Bản manifest xác minh 15 ID Sol theo thứ tự gốc, 120 ID Product, C12 12+3 và mặc định WORKFLOW. |
| C-T06 · Java Comparative / Phase 2 | **PASS**, lần lượt 41/41 và 31/31, 0 FAIL/0 SKIP. Comparative gồm 18 oracle/mutation checks. Phase 2 gồm sáu điểm biên 55/60 s, timeout fallback và native rescue. |
| Chuỗi app/worker → campaign proxy → upstream | **NOT RUN**. Java dùng loopback fixture của W11; proxy dùng caller fixture. C6 toàn tuyến **NOT VERIFIED**, kể cả việc áp guard với WORKFLOW/SINGLE_AGENT/MULTI_AGENT cùng route thực. |
| T06/T07 live | **NOT RUN**. 0 dispatch live. Matched **DEFERRED**, Gate D **NOT VERIFIED**. |

Lệnh chạy từ root trên Node `22.22.2` và Docker Engine `29.9.2` (Linux containers). Suite Node mới báo 57 PASS, 0 FAIL, 0 SKIP, gồm test cha và subtest. Probe Docker dùng guard có monitoring. Hai lệnh Java dùng provider fixture, MySQL bind loopback và Gradle offline.

```powershell
$env:W11_CAMPAIGN_EVIDENCE = (New-Item -ItemType Directory .tmp/evidence/w11/l02-c-resources-verified).FullName
node --test scripts/w11-campaign/guard.test.cjs scripts/w11-campaign/resources.test.cjs
$img = docker image inspect --format '{{.Id}}' node:22.22.2-alpine
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-campaign/isolation.ps1 -Image $img
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run l02-c6-comparative -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13571 -Suite Comparative
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run l02-c6-phase2 -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13572 -Suite Phase2
```

Image ID đã chạy là `sha256:8ea2348b068a9544dae7317b4f3aafcdc032df1647bb7d768a05a5cad1a7683f`. [Số request hai hop và hash raw](evidence.md#amendment-w11-l02-c) · [Runtime manifest khóa offline](l02-c/runtime-manifest.json)

## Phase 5.3.1 · T00 offline preflight

### Test Plan T00

Chạy comparative và oracle trên MySQL/HTTP loopback, đếm request thực nhận khi lỗi, kiểm kê ledger tại boundary và kiểm manifest với thiết kế đã duyệt. [Kế hoạch được duyệt](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#phase-531--test-plan-live)

### Test Report T00

| Kiểm tra | Kết quả thực tế |
|---|---|
| Comparative tại `f39a5e7` | **PASS 41/41**, 0 FAIL, 0 SKIP. Gồm 12 comparative probes, 18 oracle/mutation checks và 11 checks về isolation, cancellation, executor rejection và late candidate. |
| Budget từng run, socket deadline và probe SDK ban đầu | **PASS 20/20**, gồm 17 budget checks, 1 socket deadline và 2 probe HTTP. Case thiếu usage xác nhận cờ completeness ở cấp run. |
| Probe HTTP qua ba đường provider | Probe **PASS 6/6** khi tái hiện số dispatch. Rào no-retry L02 **FAIL**. Mỗi đường ghi `429 → 1`, `503 + Retry-After: 0 → 2`. Lượt đầu của phép kiểm ba đường **FAIL** khi compile do gọi `close()` package-private. Rerun sửa probe scratch và chạy đủ sáu ca. |
| Atomic reservation và quota exhaustion tại campaign boundary | Audit **FAIL** vì thiếu cơ chế. Dry-run đồng thời, từng chiều quota, cancel/missing usage giữ reserve, retry giữ đủ reservation và phục hồi ledger **NOT RUN**. |
| L03/L04 manifest | **PASS** xác thực SHA-256 và 15 attempt Sol. **PASS** đối chiếu thứ tự 120 ô Product, C12 12+3 và cap 1.344. |
| Route/account binding, rate card và hợp đồng cận token | **NOT RUN** xác nhận provider. Audit local xác minh cấu hình và capture lịch sử. Các hợp đồng áp dụng cho lần chạy vẫn **NOT VERIFIED**. |
| T06/T07 live | **NOT RUN**, 0 dispatch live, 0 USD. Matched **DEFERRED**, Gate D **NOT VERIFIED**. |

Chạy từ root, trừ lệnh Gradle chạy trong `BE/EduMate/EduMate` với `PLANNING_PROVIDER=disabled` và `W11_T00_ROOT` trỏ tới thư mục tương ứng.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p531-t00-f39a5e7 -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13547 -Suite Comparative
.\gradlew.bat --offline --no-daemon --console=plain --init-script "$env:W11_T00_ROOT/offline.gradle" test --tests '*W11T00RetryProbe' --tests '*PlanningBudgetPlannerTest' --tests '*PlanningProviderTransportDeadlineTest'
.\gradlew.bat --offline --no-daemon --console=plain --init-script "$env:W11_T00_ROOT/offline.gradle" test --tests '*W11T00RetryProbe'
python .tmp/evidence/w11/p531-t00-f39a5e7/verify-t00.py
python .tmp/evidence/w11/p531-t00-f39a5e7/verify-route.py
rg -n 'maxRetries|maxTokens|chain\.proceed|registerTransport|recordTokens|tryStart|modelCalls' BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning
```

Evidence local dưới `.tmp/evidence/w11/` gồm `p531-t00-f39a5e7/app_test/{results.csv,xml/,C01-E3-overlap.json,C01-E4-overlap.json}`, `p531-t00-f39a5e7/{verify-t00.log,verify-route.log}`, `p531-t00-transport/{src/,xml/,gradle.log}`, `p531-t00-transport-paths/gradle.log` và `p531-t00-transport-paths-r2/{src/,xml/,gradle.log}`. [Evidence và nguồn code](evidence.md#phase-531--t00-offline-preflight)

## Phase 5.2 · Full Regression và Static Analysis offline

### Test Plan

Chạy trên SHA Phase 5.1 đã được owner duyệt. Chạy W11 Regression theo filter của runner và chạy riêng backend `clean check bootJar` không truyền filter. Mỗi lượt backend dùng MySQL loopback với datadir mới. Chạy toàn bộ Vitest, build production và E30 Python discovery. Đối soát XML, CSV, các test opt-in và phạm vi coverage. [Lệnh dự kiến trong T09](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#lệnh-hồi-quy-dự-kiến)

### Test Report

Ngày 28/12/2026, SHA nguồn `599c1a20ec8007c1a82bbfb9c09c976e11621ddf`. Thời gian dưới đây là wall clock của từng lệnh. Ba lượt MySQL tính cả thời gian chuẩn bị và yêu cầu shutdown. [Môi trường và artifact](evidence.md#phase-52--full-regression-và-static-analysis-offline)

| Kiểm tra | Trạng thái | Lượt chạy và phạm vi |
|---|---|---|
| W11 Regression | **PASS** | 429 PASS, 0 FAIL, 0 SKIP trên 34 XML của 30 lớp JUnit, 219,02 giây. Runner chọn 25 mẫu filter, gồm concurrency, worker/queue, Replan/Apply, progress, idempotency, archive, API, guard datasource, provider giả lập/trace và oracle. |
| Backend mặc định, lượt đầu | **FAIL** | 285 PASS, 9 FAIL, 5 SKIP trong 299 invocation đã ghi ra 31 XML, 201,73 giây, exit 1. Dừng riêng test worker sau khi cạn CodeCache. Bốn task static và bootJar hoàn tất. JaCoCo **NOT RUN** ở lượt này. |
| Backend mặc định, chạy lại không filter | **PASS** | 843 invocation trong 118 XML, gồm 808 PASS, 0 FAIL và 35 SKIP opt-in. Exit 0 sau 258,09 giây. |
| Checkstyle main/test và PMD main/test | **PASS** | Bốn XML của lượt chạy lại ghi 0 vi phạm, 0 lỗi xử lý. Bốn task nằm trong cùng lệnh backend. |
| JaCoCo và bootJar | **PASS** | JaCoCo XML/HTML và JAR được tạo trong lượt chạy lại. |
| FE Vitest đầy đủ | **PASS** | 346 PASS, 0 FAIL, 0 SKIP trên 37 file, 55,48 giây. Bao phủ các spec `src/**/*.spec.ts` theo cấu hình Vitest/jsdom. Có cảnh báo Vue Router từ một số fixture. |
| FE production build | **PASS** | `vue-tsc -b` và `vite build` hoàn tất, 11,32 giây. SHA-256 của cây `dist` được ghi theo từng tệp. |
| Node W11 metrics | **PASS** | 6 PASS, 0 FAIL, 0 SKIP, 0,21 giây. V8 báo 100% line/branch/function cho riêng `w11-nfr-metrics.cjs`. |
| E30 Python | **PASS** | 18 PASS, 0 FAIL, 0 SKIP trên 4 module test, 1,46 giây. Lượt đo lại bằng `trace` cũng PASS 18/18 trong 1,91 giây. |
| Coverage toàn bộ FE | **NOT RUN** | Cache npm offline thiếu metadata `@ampproject/remapping` để cài Vitest coverage provider. Inventory và kết quả Vitest đầy đủ vẫn có trong XML. |
| FE browser scripts | **NOT RUN** | `w2-availability-browser.test.cjs` dùng API/UI fixture, `w4-tasks-browser.test.cjs` dùng Chromium và mock API trên UI, `w4-tasks-live.test.cjs` cần API/UI và tài khoản test. Cả ba nằm ngoài glob Vitest. |
| Live/canary, matched budget, benchmark 120 ô | **NOT RUN** | Ngoài phạm vi Phase 5.2. |

Lệnh thực thi từ root, riêng Gradle backend chạy trong `BE/EduMate/EduMate`. `$out` là đường dẫn tuyệt đối của evidence run chung. Bản runner cục bộ của lượt backend mặc định dùng lại phần khởi tạo và xác minh datadir của `scripts/w11.ps1`. Init script chỉ chuyển build output vào thư mục evidence. Hồ sơ giữ nguyên lệnh, script và stderr.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p52-599c1a2-reg -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13527 -Suite Regression
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/p52-599c1a2-a/full-backend.ps1 -Run p52-599c1a2-full -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13528
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/p52-599c1a2-a/full-backend-retry.ps1 -Run p52-599c1a2-full-retry -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13529
# Lệnh Gradle bên trong runner backend mặc định
.\gradlew.bat --offline --no-daemon --max-workers=2 --project-cache-dir "$tmp/project-cache" --console=plain --init-script "$tmp/full.gradle" --continue clean check bootJar
npm.cmd --prefix FE test -- --maxWorkers=2 --reporter=default --reporter=junit "--outputFile.junit=$out/fe-junit.xml"
npm.cmd --prefix FE run build
node --test --experimental-test-coverage '--test-coverage-include=FE/scripts/w11-nfr-metrics.cjs' FE/scripts/w11-nfr-metrics.test.cjs
python -m unittest discover -v -s BE/EduMate/EduMate/src/test/e30
python -m trace --count --summary --missing "--coverdir=$out/e30-line-coverage" "--ignore-dir=$stdlib" --module unittest discover -v -s BE/EduMate/EduMate/src/test/e30
```

### Kiểm kê skip, opt-in và coverage

35 SKIP trong 19 lớp ở lượt backend mặc định hoàn tất. Các test parameterized bị chặn ở mức lớp có thể chỉ xuất một dòng XML cho test template. Các dòng đó chỉ được đếm theo XML, không dùng làm mẫu số của ma trận.

| Nhóm opt-in | SKIP | Điều kiện và lớp |
|---|---|---|
| Migration và replay | 7 | `TaskMigrationIntegrationTest` (`W4_UPGRADE_DB_URL`), `PlanningMigrationIntegrationTest` (`W5_UPGRADE_DB_URL`), `PlanningRunMigrationIntegrationTest` (`W6_UPGRADE_DB_URL`), `ManualSessionMigrationIntegrationTest` (`W7_UPGRADE_DB_URL`), `ProgressMigrationIntegrationTest` (`W8_UPGRADE_DB_URL`), `W9FlywayUpgradeTest` (`W9_UPGRADE_DB_URL`), `W9LegacyReplayIntegrationTest` (`W9_LEGACY_REPLAY`). Mỗi lớp 1 SKIP. |
| Provider live và corpus | 6 | `PlanningProviderTest` 1 (`W6_SPIKE_URL`), `PlanningProviderCorpusTest` 1 (`W6_CORPUS_PROVIDER`), `PlanningNativeToolCanaryTest` 3 (`W63_NATIVE_CANARY_PROVIDER`), `MultiAgentNativeCanaryTest` 1 (`W64_NATIVE_CANARY_PROVIDER`). |
| Audit đọc W10 | 1 | `W10ReadSideEffectIntegrationTest` yêu cầu `W10_READ_AUDIT` và cấu hình MySQL audit riêng. |
| Harness W11 | 21 | `W11IntegrationTest` 1, `W11Phase2Test` 11, `W11Phase2FaultTest` 5, `W11ComparativeTest` 1, `W11FinalIntegrationTest` 3, cùng yêu cầu `W11_DIR`. Phase 5.1 đã ghi migration W8 và focused T09 riêng. |

W11 Regression và backend mặc định trùng 429/429 invocation theo cặp tên lớp/test trong XML. Hai lượt dùng schema riêng và đóng vai trò khác nhau trong nghiệm thu. Regression chỉ chạy task `test` với filter, nên JaCoCo của lượt backend mặc định không đại diện cho riêng W11 Regression.

JaCoCo backend trên lượt không filter đo 6.889/7.466 dòng (**92,27%**), 3.616/4.746 nhánh (**76,19%**) và 38.823/41.626 instruction (**93,27%**). Các số đo tính trên lớp được JaCoCo báo cáo.

Line coverage Python theo `trace` ở năm module E30 đã import gồm `evaluate` 44,6%, `check_history` 15,0%, `summary_evidence` 63,3%, `side_effects` 93,9% và `coverage_gaps` 95,5%. Đây là coverage mã công cụ đánh giá trên fixture unit test. Java capture opt-in và phép chấm lại corpus E30 giữ **NOT RUN** trong lượt này. EXPL-01 giữ trạng thái đã ghi tại Phase 3.2.

**Lỗi môi trường ở lượt đầu.** Runner tái sử dụng `-XX:TieredStopAtLevel=1` từ W11 Regression. JVM báo CodeCache 49.152 KiB còn 1 KiB trống trước khi `E30ManualHistoryIntegrationTest` và `ManualIdempotencyIntegrationTest` phát sinh `VirtualMachineError`. Đã lưu thread dump, dừng test worker và giữ XML một phần. Lượt chạy lại dùng CodeCache mặc định của JVM và MySQL mới. Hai lớp bị lỗi ở lượt đầu đều đạt trong lượt chạy lại. Không ghi nhận regression ứng dụng trong các suite đã chạy.

[AC Phase 5.2](acceptance-criteria.md#phase-52--full-regression-và-static-analysis-offline) · [Evidence](evidence.md#phase-52--full-regression-và-static-analysis-offline)

## Phase 5.1 · T09 Final Integration offline

### Test Plan

Đối chiếu từng ca bắt buộc với [T09](../../dev-plan/W11-e2e-evaluation/test-plan-report.md) và [D-06](../../../approved-application-docs/system-design/08-decision-register.md). Tái dùng XML khi mã production, fixture và đường gọi tương đương. Chạy migration trên schema MySQL trống và bổ sung ba kiểm tra D-06, phân quyền gọi thẳng service. Dùng MySQL loopback, provider tắt và DETERMINISTIC của harness.

### Test Report

Base `b858f9d`. **P2** là `p2rrb-phase2`, **P42** là `p42-reg-offline-03`, hai lượt tái sử dụng. **Final** là `p51-focused-b`. [Đối soát artifact](evidence.md#phase-51--t09-final-integration-offline)

| Ca | Lượt và kiểm tra | Kết quả |
|---|---|---|
| T09.01 · V2 → latest | `p51-upgrade` · `ProgressMigrationIntegrationTest.preservesV2AccountV10ScheduleAndV13LedgerThenAddsSnapshot` | **PASS**. V2 → V10 → V13 → V16. Giữ tài khoản, owner, con trỏ Active, remaining, ledger và ràng buộc snapshot. |
| T09.02 · Check-in xen Replan | P2 · `W11Phase2Test.checkInDuringReplan` | **PASS**. Candidate cũ thành STALE. Một ledger, remaining 60/120 phút, Active và revision gốc giữ nguyên. |
| T09.03 · Check-in xen Apply | P42 · `ReplanApplyIntegrationTest.checkInAndApplySerializeInBothLockOrders` | **PASS** cả hai thứ tự khóa. Con trỏ Active, ledger, remaining và receipt khớp với giao dịch thắng. |
| T09.04 · Archive allocation tương lai | P42 · `ArchivePreparationIntegrationTest.preparesAllWeeksAndAppliesAtomicallyWithReplay` | **PASS**. Archive hai tuần nguyên tử, loại allocation tương lai bị ảnh hưởng, giữ history và replay cùng receipt. |
| T09.05 · Cùng key đổi payload | P2 · `W11Phase2Test.progress` E23/E24. P42 · `PlanningApplyConcurrencyIntegrationTest.identicalAndConflictingCommandsWaitForCommittedReceipt` và `ManualIdempotencyIntegrationTest.retriesReplayAndChangedCommandConflicts` | **PASS**. Cùng payload replay. Payload khác cùng key bị conflict. Check-in, manual và Apply giữ bản ghi và số phút theo giao dịch đã commit. |
| T09.06 · Kill và restart worker | P2 · `W11Phase2Test.killedWorker` | **PASS**. Kill JVM con sau claim RUNNING. Worker mới trên cùng MySQL ghi FAILED / DEADLINE_EXCEEDED khi hết hạn. Retry trả cùng run ID, một run và không sinh revision. |
| T09.07 · Đổi deadline/effort sau proposal | P2 · `W11Phase2Test.e19` | **PASS** cả hai biến thể. Apply proposal cũ trả 409, Active và allocation gốc giữ nguyên. |
| T09.08 · Provenance override | P42 · `ReplanApplyIntegrationTest.f07NegativeApply`, `f07NegativeApplyCopy`, `f07AppliesExactBusyIdentityAfterTemporaryProviderIds` | **PASS**. Từ chối provenance hoặc audit bị thay, kể cả tuple giống và origin trung gian. Bản sao giữ lineage được Apply qua WORKFLOW. |
| T09.09 · D-06 đặt chỗ tuần sau trước | P2 · `W11Phase2Test.reservationAcrossWeeks` | **PASS**. Hai Active chia 60 + 60 phút. Remaining vẫn 120, ledger bằng 0. |
| T09.10 · D-06 đặt chỗ tuần hiện tại trước | Final · `currentWeekReservesEffortAgainstNextWeekWithoutCredit` | **PASS**. Tuần hiện tại đặt đủ 180 phút. Generate tuần sau trả 422 NO_ELIGIBLE_TASKS. Một plan, một run, một revision, remaining 180 và ledger bằng 0. |
| T09.11 · Hai draft cạnh tranh effort | Final · `applyingOneWeekRejectsCompetingDraftWithoutWritingReceipt` | **PASS**. Hai draft cùng lấy 60 phút. Sau Apply tuần hiện tại, draft tuần sau bị 409 STALE_PLAN. Chỉ một Active và ca bị từ chối không sinh receipt, actual hay revision. |
| T09.12 · Quyền đọc gọi thẳng service | P2 · `W11Phase2Test.e28` | **PASS**. Service đọc task, revision và run của owner khác trả 404. Các lệnh ghi qua HTTP trong E28 giữ nguyên trạng thái DB. |
| T09.13 · Quyền ghi gọi thẳng service | Final · `directPlanningCommandsRejectAnotherOwnersDraft` | **PASS**. Apply và Discard trả RESOURCE_NOT_FOUND. Giữ con trỏ, allocation, input version hai owner và receipt. |
| T09.14 · Guard datasource | P42 · `IsolatedTestDatasourceTest.rejectsUnsafeOrMismatchedConfigurationAndActualConnection`, `rejectsAlternateDatasourceBeforeContextStartup` | **PASS**. Guard từ chối URL/cấu hình/kết nối sai bằng giá trị giả. |
| T09.15 · Rollback và toàn vẹn | P42 · `ArchiveReceiptFaultIntegrationTest.failureAtReceiptSaveRollsBackAllMutations`, `ArchivePreparationIntegrationTest.failureDuringTaskArchiveRollsBackBothWeeksAndReceipt`, `PlanningApplyConcurrencyIntegrationTest.receiptPersistenceFailureRollsBackApply`, `ReplanApplyIntegrationTest.commitAfterWeekEndRollsBackPointerReceiptAndWatermark` | **PASS**. Tiêm lỗi cuối giao dịch giữ con trỏ, revision, receipt hoặc watermark cũ theo từng ca. |

#### Lệnh chạy mới

```powershell
$bin = '.tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p51-upgrade -Bin $bin -Port 13521 -Suite Upgrade
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p51-focused-a -Bin $bin -Port 13522 -Suite FinalIntegration
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p51-focused-final -Bin $bin -Port 13523 -Suite FinalIntegration
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p51-focused-b -Bin $bin -Port 13524 -Suite FinalIntegration
```

`p51-focused-a` **PASS** 2/2 trước khi bổ sung T09.13. `p51-focused-final` **FAIL** 1/3 do assertion kỳ vọng 0 receipt của owner phụ. Fixture `owner()` gọi `profiles.create` và đã tạo một receipt trước lệnh đang kiểm. Hai lời gọi đều trả RESOURCE_NOT_FOUND. Lượt chạy lại `p51-focused-b` so toàn bộ receipt trước và sau cho cả hai owner và **PASS** 3/3. Migration **PASS** 1/1, cả hai lượt đạt đều 0 skip. [Lệnh gốc P2](#phase-2--re-review-r01r04) · [Lệnh gốc P42](#phase-42--matched-budget-audit-và-c12)

**PASS** Checkstyle và PMD cả main/test. Từ `BE/EduMate/EduMate`, chạy `.\gradlew.bat --offline --no-daemon --console=plain --init-script "$env:W11_T09_STATIC/verify.gradle" checkstyleMain checkstyleTest pmdMain pmdTest`. `W11_T09_STATIC` trỏ đến đường dẫn tuyệt đối của `.tmp/evidence/w11/p51-static-b`, chứa init script chỉ định build directory và `gradle.log`.

**MAINT-01 · PASS trong phạm vi T09.** Đối chiếu dispatch qua `PlanningWorker` và `PlanningStrategy`, ranh giới `PlanningProvider` và transaction trong các service. Lệnh `rg -n -i 'JdbcTemplate|EntityManager|createQuery\(|createNativeQuery\(|\.prepareStatement\(|@Query|DriverManager|DSLContext|JdbcClient' BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate` chỉ trả về annotation tại repository interfaces.

**NOT RUN trong Phase 5.1** cho full regression, live/canary, matched budget, benchmark mới và chấm lại E30. EXPL-01 và Gate D giữ **NOT VERIFIED**. [AC Phase 5.1](acceptance-criteria.md#phase-51--t09-final-integration-offline)

## Phase 4.3 · Product Budget Benchmark

### Test Plan

Chạy [T07 theo amendment C](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#phase-43--test-plan), trên 8 workload, 5 cấu hình, 3 lượt mỗi cấu hình. Ghép cặp cùng fixture/repetition. Kiểm click, receipt, SSE, GET terminal, draft, DB và oracle của đúng run C12. Chạy thêm oracle và kiểm tra transport/delegation đi kèm suite.

### Test Report

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path .tmp/p42-gradle).Path
$bin = '.tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p43-product-final -Suite Product -Port 13447 -ApiPort 18447 -UiPort 15447 -Bin $bin
node --test FE/scripts/w11-nfr-metrics.test.cjs
node --check FE/scripts/w11-product-browser.cjs
node --check FE/scripts/w11-product-report.cjs
$root = (Get-Location).Path
$env:W11_ROOT = (New-Item -ItemType Directory .tmp/evidence/w11/p43-static-rerun).FullName
$env:JAVA_TOOL_OPTIONS = '-Xshare:off'
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --max-workers=2 --console=plain --continue --init-script "$root/.tmp/w11-p43-product-final/w11.gradle" checkstyleMain checkstyleTest pmdMain pmdTest
Pop-Location
```

| Kiểm tra | Trạng thái | Bằng chứng |
|---|---|---|
| Product/Oracle/Transport | **PASS** | 149/149, 0 skip. 120 benchmark, 18 oracle, 11 transport/delegation. [Check ledger](p43-product/checks.csv) |
| C12 accounting và syntax | **PASS** | 6/6 unit tests. Hai file CJS mới qua `node --check`. |
| Static | **PASS** | Checkstyle main/test và PMD main/test, log `.tmp/evidence/w11/p43-static-rerun/static.log`. Lượt `p43-static-final` **FAIL** Checkstyle vì một dòng trống trong nhóm imports. Chỉ xóa dòng trống đó sau benchmark. Lượt `p43-static-a` gặp lỗi JVM trước khi chạy các gate. |
| Matched, live, canary, regression toàn repo | **NOT RUN** | Ngoài lần chạy Product. [Amendment C](minor-adr.md#phase-43--product-budget-benchmark) |

| Cấu hình | Oracle hợp lệ | Phút phân bổ / demand | Model / tool calls | Input / output tokens | Backend p50 / p95 / max (ms) |
|---|---:|---:|---:|---:|---:|
| E0 | 24/24 | 11160/11580 | 0 / 0 | 0 / 0 | 92.3 / 208.6 / 344.7 |
| E1 | 24/24 | 11160/11580 | 24 / 0 | 192 / 72 | 108.4 / 195.6 / 297.0 |
| E2 | 24/24 | 11160/11580 | 72 / 72 | 576 / 216 | 136.7 / 231.0 / 288.1 |
| E3 | 24/24 | 11160/11580 | 144 / 144 | 1152 / 432 | 2,169.8 / 3,042.9 / 4,801.5 |
| E4 | 24/24 | 11160/11580 | 144 / 144 | 1152 / 432 | 171.4 / 335.1 / 415.5 |

| C12 browser | Clicks | Draft đúng hạn | Deadline | Render p50 / p95 / max (ms) |
|---|---:|---:|---:|---:|
| Product NFR E0/E1/E2/E4 | 12 | 12/12 | 12/12 | 463.5 / 954.2 / 963.0 |
| Experimental E3 | 3 | 3/3 | 3/3 | 2,963.0 / 3,710.9 / 3,794.0 |

- **M1/M2.** 120 draft hợp lệ, 45/45 protected rows giữ nguyên, tất cả vector bằng E0 theo fixture. Ledger lưu demand, unmet, capacity còn trống trước khi tính khoảng nghỉ của phiên mới, fragmentation và PPM. Coverage dưới 100% ở workload có tranh chấp thời gian. E2 thử một tool call sai cú pháp mỗi run. Lời gọi này chưa tạo candidate và được ghi riêng. [Đối soát Repair Success Rate](#test-report-f02)
- **M3/M5.** 120 SUCCESS đúng strategy theo script, 0 PARTIAL/FALLBACK/FAILED/STALE. E3 overlap 0 trên 24/24 run, E4 overlap dương 24/24. Lịch script sinh từ W5. Usage là 8 input + 3 output trên mỗi HTTP response scripted. Tổng 384 model calls, 360 tool calls và 4224 token fixture. Số liệu không đo chất lượng AI, token thực, billing hoặc hiệu năng provider.
- **M4/M6.** 120/120 receipt/trace khớp và 120/120 run có bằng chứng deadline trong harness. Không thấy duplicate Active, stale publication hoặc vi phạm các cap đếm product đã đối chiếu. Có 240 lượt GET trái owner bị từ chối về run/revision trong MockMvc. Timeout recovery, kiểm write trái owner và kiểm leak marker đầy đủ chưa chạy trong ma trận product. C12 đi qua Chromium và HTTP thật trên loopback. Harness gọi worker sau admission, nên queue latency thuộc phương pháp điều phối của lần chạy. Điểm đồng bộ trong script thêm thời gian chờ cho E3. Giữ nguyên cả các mẫu lạnh theo thứ tự manifest. Số đo chỉ mô tả các mẫu này. Cột `postComputeMs` là elapsed trừ queue và compute, gồm cả phần chuẩn bị ngoài compute. Finalization thuần chưa có timestamp tách riêng.
- Chẩn đoán trước lượt cuối giữ tại `.tmp/evidence/w11/`. `p43-product-a` dừng sau lỗi đăng nhập trước click C12, `p43-product-b` lỗi compile, `p43-diagnostic-c12` gặp lỗi JVM, `p43-diagnostic-c12b` đo được click và draft nhưng lỗi thiết lập owner đối chứng. Các lượt này nằm ngoài 120 ô của lần chạy cuối.

### Test Report F01

Đối soát lại [M1 v1](../../dev-plan/W6.5-initial-evaluation/metrics-specification.md#m1--correctness) từ lần đo Product gốc. Mẫu số chỉ gồm verdict `VALID` và `INVALID` của candidate đầu. Lượt `UNAVAILABLE` được đếm ở `missingFirstCandidate` trên số lượt AI đã hoàn tất.

| Cấu hình | First-pass hợp lệ / có verdict | Thiếu verdict / số lượt AI |
|---|---:|---:|
| E0 | N/A | N/A |
| E1 | 24/24 | 0/24 |
| E2 | 24/24 | 0/24 |
| E3 | 0/0 · **NOT VERIFIED** | 24/24 |
| E4 | 0/0 · **NOT VERIFIED** | 24/24 |

```powershell
$run = (Resolve-Path .tmp/evidence/w11/p43-f01-final).Path
$env:GRADLE_USER_HOME = (Resolve-Path .tmp/p42-gradle).Path
$env:W11_DIR = $run
$env:W11_ROOT = $run
$env:JAVA_TOOL_OPTIONS = '-Xshare:off'
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --max-workers=2 --console=plain --init-script "$run/w11.gradle" test --tests "*W11ProductWitnessTest" checkstyleTest pmdTest
Pop-Location
$replay = '.tmp/evidence/w11/p43-f01-replay-final'
node --check FE/scripts/w11-product-report.cjs
node FE/scripts/w11-product-report.cjs .tmp/evidence/w11/p43-product-final/app_test "$replay/report"
python "$replay/verify_replay.py"
```

| Kiểm tra | Trạng thái | Bằng chứng |
|---|---|---|
| `W11ProductWitnessTest` | **PASS** | 6/6, 0 skip. XML và `gradle.log` tại `.tmp/evidence/w11/p43-f01-final/`. |
| `checkstyleTest`, `pmdTest` | **PASS** | Cùng log Gradle. Lượt `.tmp/evidence/w11/p43-f01-offline/` **FAIL** do khoảng trắng nhóm import và literal lặp, đã sửa trước lượt cuối. |
| Syntax, tái tổng hợp, đối soát raw và SHA-256 | **PASS** | 120 trace, 5 checksum theo LF. `paired-deltas.jsonl` và các trường số liệu ngoài F01 khớp lần đo gốc. Log tại `.tmp/evidence/w11/p43-f01-replay-final/replay-verification.log`. [Artifact Product](p43-product/SHA256SUMS) |
| Chạy lại Product benchmark, matched, live và canary | **NOT RUN** | Ma trận Product dùng raw bundle gốc. 120 ô matched giữ **NOT RUN** theo manifest. |

### Test Plan F02

Đối chiếu reporter với [Metrics Specification M1–M6 v1](../../dev-plan/W6.5-initial-evaluation/metrics-specification.md). Tái tổng hợp evidence của 120 lượt Product đã có. Kiểm các trạng thái thiếu dữ liệu, tách transport span khỏi vòng đời child invocation, đối chiếu lại F01, kết quả C12, pairing và checksum.

### Test Report F02

| Metric | E0–E2 | E3–E4 | Evidence |
|---|---|---|---|
| M3 · Feedback Repair Rate | **N/A** | **NOT VERIFIED**, dữ liệu **UNAVAILABLE** | Receipt ghi 24 repair theo generation counter mỗi cấu hình. Trace có `report_critique` ở trạng thái `started` và thiếu bằng chứng Planner đã nhận feedback hợp lệ trong từng repair. |
| M1 · Late Publication Count | **NOT VERIFIED** | **NOT VERIFIED** | Dữ liệu ở rào transaction và rào trước commit **UNAVAILABLE**. Có elapsed persisted và cận trên commit từ thời điểm worker trả về cho 120/120 lượt. C12 có quan sát API/UI cho 15/15 lượt. |
| M6 · Late Candidate Acceptance Count | **NOT VERIFIED** | **NOT VERIFIED** | Có thời lượng compute. Timestamp kiểm và nhận candidate tại cutoff **UNAVAILABLE**, kể cả với E0. |
| M5 · Peak Concurrent Subagents | **N/A** | **NOT VERIFIED**, dữ liệu **UNAVAILABLE** | Child trace ghi start và thiếu sự kiện kết thúc. Đỉnh HTTP con đo riêng từ span cùng clock, E3 là 1 và E4 là 2 trên 24/24 lượt mỗi cấu hình. |
| M6 · Sensitive Data Leakage Count | **NOT RUN** | **NOT RUN** | Trace của 120 lượt cho thấy các event model call có input/output null. Ma trận Product chưa chạy bộ kiểm marker trên payload, log, trace và artifact. |

- **NOT VERIFIED** là kết luận khi evidence chưa đủ, **UNAVAILABLE** là dữ liệu đo bị thiếu, **NOT RUN** là phép kiểm chưa chạy, **N/A** là chỉ số không áp dụng hoặc mẫu số đã xác lập bằng 0. M1 Repair Success Rate là **N/A** ở E0–E2 và **NOT VERIFIED** ở E3/E4 vì F01 thiếu verdict ban đầu.
- M2 tách demand coverage của full AI path khỏi draft cuối. M3 tách model grant trong receipt và HTTP dispatch. M4 giữ 120/120 lượt đạt phép kiểm 55/60 giây của harness và đánh dấu Deadline Compliance Rate đầy đủ **NOT VERIFIED**. Finalization thuần **UNAVAILABLE**. Các số đo C12 và chênh lệch ghép cặp giữ kết quả gốc.
- M6 ghi 0 vi phạm trong bốn cap đã đối soát (model, tool, delegation và proposal), trên 120/120 lượt. Budget Violation Count đầy đủ **NOT VERIFIED** vì thiếu dữ liệu về vòng đời child và thời điểm mở compute. Unauthorized Access Count **NOT VERIFIED** với phạm vi đọc/ghi đầy đủ. 240 lượt đọc trái owner bị từ chối là số liệu riêng. Timeout recovery, partial rescue và cancellation theo fault **NOT RUN** trong Product.

```powershell
$run = '.tmp/evidence/w11/p43-f02-final-b'
node --check FE/scripts/w11-product-report.cjs
node --test FE/scripts/w11-nfr-metrics.test.cjs
node FE/scripts/w11-product-report.cjs .tmp/evidence/w11/p43-product-final/app_test "$run/report"
python -X utf8 "$run/verify_replay.py" --publish
git diff --check
```

| Kiểm tra | Trạng thái | Bằng chứng |
|---|---|---|
| Syntax reporter và unit M4/C12 | **PASS** | 6/6, 0 skip. `.tmp/evidence/w11/p43-f02-final-b/node-test.log`. |
| Replay và đối soát độc lập từ raw Product | **PASS** | 120 lượt và trace, 48 capture HTTP con, 5 checksum LF. F01, số đo C12 và 120 cặp khớp sau khi đối chiếu tên trường deadline của harness. `.tmp/evidence/w11/p43-f02-final-b/verification.log`. [Summary](p43-product/summary.json) · [SHA-256](p43-product/SHA256SUMS) |
| Diff whitespace | **PASS** | `git diff --check`, exit 0. |
| Chạy lại benchmark Product, matched, live và canary | **NOT RUN** | Replay dùng raw bundle gốc. 120 ô matched giữ **NOT RUN**. |

## Phase 4.2 · Matched budget audit và C12

### Test Plan

Chạy red/green cho C12 âm. Kiểm product offline qua các lượt E1–E4 với provider loopback, trần strategy, subagents, hủy transport, deadline, rescue và fallback. Chạy bộ kiểm atomic reservation theo [thiết kế](detail-design.md#phase-42--thiết-kế-đề-xuất-cho-matched-budget) sau khi hai [ADR đã hoãn](minor-adr.md#phase-43--product-budget-benchmark) được giải quyết.

### Test Report

- **FAIL → PASS** · `node --test FE/scripts/w11-nfr-metrics.test.cjs`. Red 5/6, ca `renderMs = -1` cho PASS sai. Green 6/6, 0 skip. Evidence `.tmp/evidence/w11/p42-c12/{red,green}.tap`. Ca lỗi dữ liệu chỉ xác minh bộ tổng hợp C12, số click product đo thực tế vẫn 0/12.
- **PASS 41/41**, 0 skip · `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p42-comparative-offline -Suite Comparative -Port 13412 -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin`. 12 probes product, 18 ca oracle, 11 ca transport/delegation. Đối soát `app_test/results.csv` SHA-256 `CBFDE58853B017D6BD7EE0DBF779AA98C9003BE10ABC306CBF5E476ADEA978E3` và `app_test/xml/` trong cùng thư mục run. E1–E4 C01 ghi lần lượt 1/3/6/6 HTTP requests, khớp model calls. Fixture trả 8 input và 3 output token mỗi response, receipts đều có usage đầy đủ cho kịch bản thành công này.
- **PASS 17/17**, 0 skip · Từ `BE/EduMate/EduMate`, `gradlew.bat --offline --no-daemon --console=plain --init-script ../../../.tmp/w11-p42-comparative-offline/w11.gradle test --tests '*PlanningBudgetPlannerTest'`. `W11_ROOT` trỏ tới build Comparative, `W11_DIR` tới thư mục `.tmp/evidence/w11/p42-budget-product`. XML của `PlanningBudgetPlannerTest` ghi chiến lược chung mốc deadline, hết trần model product, cạnh tranh proposal, đóng claim và grant fallback một lần. SHA-256 `35EA8A2414504CEF48A1EB3A63A0B6939F0277510A9E8984C488E86544A9BF9B`.
- **PASS 429/429**, 0 skip · `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p42-reg-offline-03 -Suite Regression -Bin .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin`. `PlanningWorkerDeadlineTest` 24/24 gồm rescue, fallback và publication deadline. `SingleAgentLimitsTest` 10/10, `MultiAgentPlanningStrategyTest` 14/14, `MultiAgentTransportCancellationTest` và `PlanningProviderTransportDeadlineTest` đều 1/1. Đối soát `app_test/results.csv` SHA-256 `C780242D81EE3B38D4AF80E3EC43FC13E5C694A9F81AA0D8D0E0E656F669B454` và `app_test/xml/` trong cùng thư mục run. Hai lần khởi chạy trước là **NOT RUN**, lần đầu không mở được lock Gradle, lần sau cache thiếu JAR. Lượt đạt dùng `GRADLE_USER_HOME` tại `.tmp/p42-gradle` với artifact sao từ cache có sẵn.
- **NOT RUN** · Budget matched, gồm reserve đồng thời, xử lý thiếu hoặc vượt cận sau dispatch và đối soát khi hủy. Chờ [OPEN ADR](minor-adr.md#phase-42--matched-budget). Benchmark đầy đủ, canary live và C12 browser **NOT RUN**.

## Phase 4.1 · T06/T07 offline

### Test Plan

Áp dụng [ma trận đã duyệt](../../dev-plan/W11-e2e-evaluation/detail-design.md) và [W11-01–03 A, R01](../../dev-plan/W11-e2e-evaluation/minor-adr.md). Dựng hai schema sạch độc lập, chạy C01 qua E0–E4 và từng workload còn lại qua E0. Chạy riêng Replan25 qua E4 để kiểm cùng script khi có protected rows, actual và reservation. So hash giữa hai lượt smoke. Đối soát admission, snapshot, oracle, publication, delegation, tool isolation, reject, cancellation và late result.

### Test Report

Base `e27cc87` cộng thay đổi Phase 4.1, Windows, JDK 21.0.12, Gradle 9.9.3 offline, MySQL portable 8.4.13 và scripted HTTP trên loopback. Clock nghiệp vụ cố định tại từng mốc fixture. Đo overlap bằng monotonic clock của transport. Số đo không dùng làm latency benchmark.

```powershell
$bin = '.tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p41-final-a $bin -Port 13464 -Suite Comparative
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p41-final-b $bin -Port 13465 -Suite Comparative -ReplayOf p41-final-a
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p41-replan-e4 $bin -Port 13466 -Suite Comparative -Probe Replan25-E4
$root = (Get-Location).Path
$env:W11_ROOT = (New-Item -ItemType Directory .tmp/evidence/w11/p41-static-final).FullName
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --console=plain --init-script "$root/.tmp/w11-p41-final-a/w11.gradle" checkstyleMain checkstyleTest pmdMain pmdTest
Pop-Location
```

Dùng run ID, cổng và thư mục static mới khi chạy lại. Gradle log, XML và CSV gốc nằm trong `.tmp/evidence/w11/<run>/`. [Bản kiểm kê XML/CSV](t06-t07/checks.csv) · [Replay](t06-t07/reproducibility.json)

| Kiểm tra | Trạng thái | Kết quả |
|---|---|---|
| Smoke và replay | **PASS** | 41/41 mỗi lượt, 0 skip. Mỗi lượt có 12 probe, 18 kiểm oracle và 11 kiểm protocol/isolation/cancellation/rejection. Hai schema trùng 50 hash và run/revision ID tương ứng. |
| E3 tuần tự và E4 song song | **PASS** | C01 run 14/15 ở mỗi schema, cùng snapshot, policy chuẩn hóa, allocation, 6 model calls và 3 delegation mỗi run. E3 overlap 0 ns cả hai lượt. E4 lần lượt 2.139.400 ns và 1.360.100 ns. |
| Replan25–E4 | **PASS** | 30/30, 0 skip ở schema riêng. Run 3 ghi overlap 3.084.000 ns. Draft giữ history đã check-in và pin. Snapshot ghi reservation 60 phút tuần khác. |
| T06 chẩn đoán offline | **PASS** | Single-Agent nhận malformed arguments, xử lý `INVALID_ARGUMENTS`, rồi validate và submit. Multi-Agent kiểm tool theo role, reference khác run, reject trước dispatch, hoàn permit, cancel transport và không nhận late candidate sau shutdown ở cả hai executor. |
| Static | **PASS** | Checkstyle main/test và PMD main/test. |
| Benchmark T07 đầy đủ, matched enforcement, PERF-01 C12 browser và hồi quy đầy đủ | **NOT RUN** | 0/240 ô benchmark. Matched budget và PERF-01 **NOT VERIFIED**. |
| Canary và live | **NOT RUN** | OpenAI-compatible và Ollama đều chờ bước có ủy quyền riêng theo W11-03 A. |

Các lượt chẩn đoán `p41-probe1`, `p41-probe2` và `p41-probe3` có lỗi ở thiết lập fixture, ghi artifact trùng và giả định parent ID khác nhau giữa hai lượt Supervisor. Log và XML giữ tại thư mục từng run. Hai lượt smoke trên mã cuối và kiểm static ở bảng trên đều khép lại các lỗi này.

<a id="w11-phase-41-ci-fix"></a>

#### Hồi quy CI khi thiếu `W11_DIR`

| Kiểm tra | Trạng thái | Kết quả |
|---|---|---|
| Backend CI tại `d60b8f6` | **FAIL** | `./gradlew --no-daemon clean check bootJar` báo 828 tests, 1 failure, 25 skip. `W11ComparativeTest > initializationError` phát sinh `NullPointerException`. [Job gốc](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52257511867/job/161603095176) |
| Local thiếu `W11_DIR`, chỉ lọc Comparative | **FAIL** | XML ghi 1 mục skip, 0 lỗi. Gradle trả `No tests found for given includes` vì filter chỉ chọn lớp bị vô hiệu hóa. Log và XML tại `.tmp/evidence/w11/p41-ci-fix-unset/`. |
| Local thiếu `W11_DIR`, lọc Comparative và Oracle | **PASS** | Gradle `BUILD SUCCESSFUL`. XML của Comparative ghi 1 mục skip, 0 failure/error. Oracle chạy 18/18, 0 skip. Log và XML tại `.tmp/evidence/w11/p41-ci-fix-unset-with-oracle/`. |
| Local có `W11_DIR`, suite Comparative | **PASS** | 41/41, 0 skip. Gồm 12 probe Comparative, 18 kiểm oracle và 11 kiểm protocol/isolation/cancellation/rejection. Tên và trạng thái của cả 41 invocation khớp với `p41-final-a`. Log, XML và CSV tại `.tmp/evidence/w11/p41-ci-fix-enabled/app_test/`. |

```powershell
Remove-Item Env:W11_DIR -ErrorAction SilentlyContinue
$env:W11_CI_EVIDENCE = (New-Item -ItemType Directory .tmp/evidence/w11/p41-ci-fix-unset-with-oracle).FullName
'allprojects { layout.buildDirectory.set(file(System.getenv("W11_CI_EVIDENCE") + "/build")) }' |
    Set-Content "$env:W11_CI_EVIDENCE/verify.gradle" -Encoding ASCII
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --console=plain --init-script "$env:W11_CI_EVIDENCE/verify.gradle" test --tests '*W11ComparativeTest' --tests '*W11OracleTest'
Pop-Location
$bin = '.tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p41-ci-fix-enabled $bin -Port 13467 -Suite Comparative
```

Lượt chỉ lọc Comparative dùng lệnh Gradle tương tự với riêng `--tests '*W11ComparativeTest'` và thư mục `p41-ci-fix-unset`. Dùng tên thư mục mới mỗi lần chạy lại. [Backend CI theo commit](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/workflows/backend-ci.yml)

[Chỉ mục](../W11-e2e-evaluation.md) · [Thiết kế harness](detail-design.md) · [Gate A–C](evidence.md)

## Test Plan

Theo [T00–T01](../../dev-plan/W11-e2e-evaluation/test-plan-report.md), đối chiếu 2 lần dựng trên schema trống, thử parity và mutation offline, rồi kiểm từng ca E01–12. Kỳ vọng lấy từ [bảng đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md). Một ca sai làm Gradle và runner trả mã khác 0. Không chuyển lỗi đã biết thành skip.

## Test Report

Base `19377bd45102673d087667ea9f5ed9262959e2d9` cộng thay đổi trong working tree. Chạy từ gốc repo Windows, JDK 21 UTC, MySQL 8.4.13.1 portable, Gradle 9.9.3 offline, Spring test, không kết nối model. Thư mục cục bộ `.tmp/evidence/w11/` theo run bên dưới. Các lệnh thử trước dùng phiên bản runner tại thời điểm đó.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 probe01 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 probe02 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 probe03 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13412
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 phase1-01 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13413
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 final01 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13414
```

Dùng tên run mới để chạy lại. [Runner](../../../../scripts/w11.ps1) ghi chính xác filter Gradle. `final01/environment.json` và `environment.sha256` khóa SHA nền, tree, 328 hash nguồn và cấu hình gồm migration. `app_test/` và `edumate_test/` dưới `final01/` có `manifest.json`, `results.csv`, `gradle.log`, `xml/TEST-*.xml`, các file `E##-seed.json`, `-admission.json`, và với ca đi tiếp có `-policy.json`, `-snapshot.json`, `-candidate.json`, `-draft.json`. Các offset tính từ 00:00 thứ Hai. Manifest SHA-256 `ed5c1e10aab76b9e274c093d70581f1eb85778674b975a10e439161f2ca381f5`.

### Nhật ký trước lượt cuối

- **FAIL probe01**. Client MySQL chưa kết nối đúng, dừng instance riêng, chuyển sang cờ dài. **FAIL probe02**. Compile trước khi có W11Executor, thiếu manifest đầu cho lần dựng lại và test gap 16 phút đặt sai tổng phút. Lượt này dùng build mặc định, có quan sát DevTools khởi động lại ứng dụng local. Từ probe03 đã tách build dưới thư mục run.
- **FAIL probe03**. Schema đầu còn E11 và control 16 phút. Sau khi sửa control thành hai phiên 60 phút, schema sau còn E11. **FAIL phase1-01**. Schema đầu 62/63, schema sau 29/30, E11 sai. Có thay đổi mã test giữa hai lần dựng ở các lượt phát triển nên không dùng làm cặp cuối.
- **FAIL static01**. Checkstyle có một dòng dài. PMD có hai hàm nhiều nhánh và một cảnh báo CloseResource. Đã tách hàm, mở rộng kiểm protected và đóng executor cũ.

### Lệnh kiểm tra tĩnh

Từ root, chạy riêng cho `static01` rồi `static02`, mỗi lượt dùng init script lưu tại thư mục tương ứng, lọc bảy file Java đã đổi.

```powershell
$env:W11_STATIC = (Resolve-Path .tmp/evidence/w11/static02).Path
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=UTC -XX:TieredStopAtLevel=1'
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --console=plain --continue --init-script "$env:W11_STATIC/static.gradle" checkstyleTest pmdTest
Pop-Location
git diff --check
git diff --cached --check
```

**PASS static02**. Bảy file Java, không có lỗi Checkstyle/PMD. Xem `static02/static.log` và `static02/build/reports/{checkstyle,pmd}/test.xml`.

**PASS** `git diff --check` và `git diff --cached --check`.

### Kết quả final01

**FAIL · exit 1**. `app_test` có 65 PASS, 1 FAIL, 0 skip. `edumate_test` chạy lại riêng W11 có 29 PASS, 1 FAIL, 0 skip. Cùng E11 ở hai lần dựng, 11/12 case T01 đạt mỗi lần. Không cộng hai lần thành 24 tình huống độc lập. Oracle 18/18 mỗi lần. MySQL riêng đã dừng.

### T00 · Offline

| Check | Kết quả | Bằng chứng |
|---|---|---|
| Manifest và R01 | PASS | 240 ô duy nhất cho một nhóm chưa chọn model. 12 C12 product NFR, 18 experimental, tất cả NOT RUN. Khóa hash manifest trước Generate. |
| Replay | PASS | 35/35 cặp SHA-256 trùng gồm 1 manifest, 12 seed, 11 policy và 11 snapshot. 11/11 draft JSON trùng. Tất cả 328 hash nguồn giữ nguyên. |
| E3/E4 | PASS trong script | `app_test/e3.json`, `e4.json`, XML MultiAgentPlanningStrategyTest 4/4 và MultiAgentExecutorRejectionTest 3/3. Mỗi đường thành công có 6 calls giả lập, 3 delegation, chọn cùng phiên 09:00–10:00. Overlap repair/Critic lần lượt 0 và 3.922.800 ns. Shutdown chặn late candidate, reject trước chạy trả lại quota và permit ở cả hai. Reject lúc submit job thứ hai là control riêng trên executor sản phẩm. |
| Budget | PASS 17/17 unit hiện có | XML PlanningBudgetPlannerTest. Policy E0 khóa 55/60 giây, repairCap 0. **NOT RUN** cưỡng chế matched chung trên các strategy. Thiếu cơ chế và cap đã chốt theo [ADR](minor-adr.md), matched NOT VERIFIED. |
| Gate A–C | PASS kiểm kê tài liệu | [Evidence](evidence.md). Không xác nhận gate. |

### T01 · Oracle và sản phẩm

| Case | Trạng thái | Expected và actual ở schema đầu |
|---|---|---|
| E01 | PASS | Hai phiên 60 phút, tổng 120. |
| E02 | PASS | Overlap WEEKLY/ONE_OFF và sleep cho phép 10:00–11:00. Bitmap trùng toàn tuần. |
| E03 | PASS | 08:00–09:00 kết thúc đúng đầu busy. |
| E04 | PASS | 45 phút đến 08:45 đúng deadline, thiếu 45. |
| E05 | PASS | 6 × 60 phút, đủ 360 và không vượt 180 mỗi phiên. |
| E06 | PASS | Cap 120 trên 300, thiếu 180, UNSCHEDULED_DEMAND. |
| E07 | PASS | Gap 10 bị cả oracle và validator từ chối theo 007. Draft hợp lệ 60 phút. |
| E08 | PASS | Cùng hạn, task thứ hai 4,7 thắng 2,0. Vector [60, 0]. |
| E09 | PASS | Task thứ hai hạn sớm hơn một phút thắng dù importance thấp. Vector [60, 0]. |
| E10 | PASS | 0 phút, NO_CAPACITY và RESIDUAL_BELOW_MINIMUM cho 20 phút. |
| E11 | **FAIL** | Kỳ vọng 422 và 0 run. `E11-admission.json` ghi HTTP 202 và 1 run. Không gọi worker. |
| E12 | PASS | Hết capacity cả tuần, draft rỗng, NO_CAPACITY và UNSCHEDULED_DEMAND cho 60 phút. |

**PASS** PlanningEngineTest 12/12. **PASS** W11OracleTest 18/18 ở schema đầu. 7 mutation 001–007 và 4 biến thể 008 (đúng lúc bắt đầu, đang diễn ra, kết thúc, đã qua) đều bắt đúng rule, valid control không lỗi. Thử độ dài 29/30/31 và 179/180/181, gap 14/15/16, trước/đúng/sau deadline, thứ tự ID. Không dùng kết quả validator production làm đáp án.

**NOT RUN** T02–09, UI/browser, canary, benchmark, migration upgrade riêng và full regression. Không có phép đo NFR thực tế.

### Đối soát artifact từ root

```powershell
$x='.tmp/evidence/w11/final01'
$files=Get-ChildItem "$x/app_test/*.sha256"
if ($files.Count -ne 35) {throw "Missing files $($files.Count)"}
foreach ($f in $files) {
    $hash = Get-Content $f.FullName
    foreach ($db in 'app_test','edumate_test') {
        $name = $f.BaseName
        if ((Get-FileHash "$x/$db/$name").Hash -ne $hash -or (Get-Content "$x/$db/$name.sha256") -ne $hash) {throw $name}
    }
}
Write-Output "Matched $($files.Count)"
foreach ($db in 'app_test','edumate_test') {
  $results = Import-Csv "$x/$db/results.csv"
  $results | Group-Object status | Select-Object Name,Count
  $results | Where-Object status -ne PASS | Select-Object check
  Get-Content "$x/$db/E11-admission.json"
}
foreach ($mode in 'e3','e4') {
  $a=Get-Content "$x/app_test/$mode.json" -Raw | ConvertFrom-Json
  $p=($a | Where-Object role -eq planner | Sort-Object start_ns)[1]
  $c=$a | Where-Object role -eq critic
  $ns=[Math]::Max([long]0,([Math]::Min($c.end_ns,$p.end_ns)-[Math]::Max($c.start_ns,$p.start_ns)))
  Write-Output "$mode overlap $ns ns"
}
Get-ChildItem "$x/app_test/E*-draft.json" | ForEach-Object {
    if ((Get-FileHash $_.FullName).Hash -ne (Get-FileHash "$x/edumate_test/$($_.Name)").Hash) {
        Write-Output "diff $($_.Name)"
    }
}
```

## Phase 2

### Test Plan

[T02–T03](../../dev-plan/W11-e2e-evaluation/test-plan-report.md), [AC02–05](../../dev-plan/W11-e2e-evaluation/acceptance-criteria.md), [E13–29](../../../approved-application-docs/system-design/07-evaluation-strategy.md). Đối chiếu admission, candidate, terminal, API revision và MySQL. Với các ca âm kiểm cả tác dụng phụ. Kiểm riêng tích hợp rollback, contention, restart, migration, guard và D-06. Giữ E11 làm control đỏ.

### Test Report

Nền `ce97f8a9a20ae93ad27b2c3fd1d6b8041838d71e`, JDK 21 UTC, MySQL portable 8.4.13.1, không gọi model bên ngoài. Lệnh từ root. Các tên run bên dưới là thư mục con của `.tmp/evidence/w11/`. Dùng tên mới khi chạy lại. Mỗi dòng chạy bằng PowerShell riêng. Các lượt thử dùng mã runner ở thời điểm chạy.

#### Lượt phát triển

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-base .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13415 -Suite Phase1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-reg1 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13416 -Suite Regression
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-probe1 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13417 -Suite Phase2
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-probe2 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13418 -Suite Phase2
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-check .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13419 -Suite Phase2
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-check2 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13420 -Suite Phase2
```

| Run | Kết quả | Chẩn đoán |
|---|---|---|
| p2-base | FAIL compile, test NOT RUN | Thiếu static import assertThat khi tách harness. |
| p2-reg1 | FAIL 16/428, 0 skip | 13 lỗi thiếu SELECT trên data_locks/data_lock_waits, 3 lần watchdog dùng mock WORKFLOW nhưng runner ép DETERMINISTIC. Khôi phục strategy mặc định cho regression, provider disabled. Thêm quyền đọc đúng hai bảng trên instance test. |
| p2-probe1 | FAIL 2/19 | E17 đọc nhầm data null thay cho error.code. E28 gửi version của chủ plan thay vì caller, nhận 409. Xem [ADR](minor-adr.md). Cả probe1 và reg1 có XML nhưng mất CSV do tên biến PowerShell trùng tham số Suite. |
| p2-probe2 | FAIL 1/21 | Check-in xen Replan dùng lại key Generate, API từ chối đúng IDEMPOTENCY_CONFLICT. Đổi key để tới điểm cần kiểm. |
| p2-check | FAIL compile, test NOT RUN | close của context là package-private. Chỉ đóng bằng reflection trong test. |
| p2-check2 | FAIL 2/30 | E15 và E29-native đọc file marker của trace store thay vì JSONL. Đã lọc đuôi file. Runner còn báo script thay đổi trong lượt phát triển. |

Xem `app_test/gradle.log`, `app_test/xml/TEST-*.xml` nếu có. Không sử dụng các lượt này làm bộ bằng chứng cuối.

#### Kiểm tra với hai lớp test tách riêng

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-run .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13421 -Suite Phase2
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-reg2 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13422 -Suite Regression
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-replay .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13423 -Suite Phase1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-upgrade .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13424 -Suite Upgrade
```

**PASS p2-run**. 16/16 [fault, thời hạn và race Apply](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W11Phase2FaultTest.java), 15/15 [vòng đời và tích hợp](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W11Phase2Test.java). Không skip. 29 cặp candidate/draft, một số test có nhiều revision. Mỗi verdict áp dụng cho một lần publish. Một fixture dùng nhiều lần không tăng số tình huống độc lập.

| Case | Kết quả | Đối chiếu thực tế |
|---|---|---|
| E13 | PASS | HttpTimeoutException và HTTP 429 riêng. Mỗi ca 4 calls, 3 repair, 0 verified AI, FALLBACK RULE_BASED 60 phút, không tự Apply. |
| E14 | PASS | JSON cụt và t99 không tồn tại. Mỗi ca SUCCESS sau 1 repair, 2 calls, 1 verified. |
| E15 | WORKFLOW candidate validation **PASS**. Final publication veto **PASS**. Integrated Review ACCEPT → invalid candidate → validator veto **PARTIALLY VERIFIED**. | Oracle 007 và trace `BREAK_OR_OVERLAP` xác nhận lỗi chồng phiên 08:00–08:30 và 08:15–08:45. Lần repair hợp lệ. Candidate lỗi được đưa trực tiếp tới writer cho `STALE` / `PLAN_INVALID`, 0 revision. Xem [W11-F04](#w11-f04). |
| E16 | PASS | Cả 4 đề xuất chồng giờ đều thất bại, fallback 60 phút. Nhánh PARTIAL kiểm riêng cùng E29. |
| E17–18 | PASS | Active chặn Generate 409 REPLAN_REQUIRED. Đổi effort sau capture khiến run STALE, 0 revision. Publish và fail trễ không đổi terminal. |
| E19 | PASS | Tăng effort, tạo proposal, sửa deadline hoặc effort rồi Apply phiên bản cũ. Cả hai trả 409, giữ Active và các phiên gốc. |
| E20 | PASS | Hai POST Apply cùng key qua barrier nhận cùng receipt, đúng 1 Active, phiên khớp draft. |
| E21–22 | PASS | Thiếu xác nhận 409. Token sai hoặc khác giờ không tạo audit. Xác nhận đúng chuyển đến 12:00–13:00, audit khớp actor, allocation, revision và fingerprint. Remove/add/move qua service giữ remaining 60. |
| E23–24 | PASS | 120 phút ban đầu. Cùng key và retry key khác vẫn chỉ 1 check-in, actual 60, còn 60. Partial 25 rồi missed cho 2 check-in, actual 25, còn 95. Cùng key khác payload trả 409. |
| E25 | PASS | 09:25 giữ phiên qua 08:00–09:00 và đang học 09:15–10:15. Còn 180 phút, 0 check-in, không trừ phiên unreported. Active không đổi trước Apply. |
| E26–27 | PASS | Giữ pin 10:30–11:30 đúng ID/task sau Replan và Apply, 240 phút. Thêm busy trùng pin cho FAILED/PINNED_CONFLICT, không có revision mới trên run, Active nguyên vẹn. |
| E28 | PASS phạm vi request hợp lệ | 404 task, revision, explanation, run, check-in và Apply với version caller. GET profile chỉ trả caller, không có tham số ID. Direct service run/revision bị từ chối. Version, receipt, check-in và phiên owner đích giữ nguyên. Ở baseline, Apply version sai trả 409 cho cả ID ngoại chủ và ID không tồn tại. Xem [kiểm tra lại theo W11-P2-02 B](#w11-f02). |
| E29 | PASS trên capture | Tên task chứa lệnh giả. Kiểm payload, lịch sử tool và candidateRef, log, JSONL, export đã lọc. SINGLE_AGENT xác thực được 1 candidate, từ chối apply_plan ở call 2 với PROTOCOL_ERROR, toolCalls=1, PARTIAL AI, Active null. |
| Biên và late | PASS | Cho phép đăng ký tại 54 999 ms, từ chối 55 000 và 55 001 ms. Writer thành công tại 59 999 ms. Tại 60 000 và 60 001 ms, test kiểm FAILED và 0 revision. JSON lưu được ghi nhận DEADLINE_EXCEEDED nhưng test chưa kiểm chính xác mã này. Publish lại sau 120 giây (từ phút 420 tới 422) giữ nguyên terminal JSON và số revision. Xem W11-F03 bên dưới. |
| Check-in xen Replan | PASS | Check-in 60 phút từ thread riêng commit giữa capture và publish. STALE, 1 revision, 1 check-in, còn 60. |
| Worker kill/restart | PASS | `child.log`, `claimed.txt`, XML killedWorker. Claim RUNNING, kill JVM con, worker mới expire tại +60s, replay cùng run FAILED, không draft. |
| D-06 | PASS | Đã Apply 60 phút tuần sau. Tuần này chỉ thêm 60 phút, vẫn còn 120 và 0 check-in, con trỏ Active tuần sau giữ nguyên. |
| Upgrade | PASS p2-upgrade | ProgressMigrationIntegrationTest 1/1 trên schema trống, V2 có user → V10 → V13 → latest. |

**NOT RUN** browser, E30 mới, benchmark so sánh, live/canary, đo NFR bằng thời gian thực, full check/bootJar, FE và kết luận Gate D. Không dùng kết quả offline để xác nhận provider live.

#### Hồi quy và kiểm tra tích hợp

- **PASS p2-reg2** 428/428 invocation, 0 skip. Gồm test thừa kế chạy lại qua các subclass. Không coi là 428 kịch bản khác nhau. `app_test/results.csv` và XML theo class.
- **PASS** PlanningWorkerDeadlineTest 24, PlanningWorkerIntegrationTest 23, PlanningQueueConsistencyIntegrationTest 4. Kiểm candidate đăng ký trước timeout, retry/queue dùng chung deadline, PARTIAL, fallback W5 invalid không publish, terminal và late write. PlanningWorkerRaceIntegrationTest có `replanQueueConsumesComputeBudgetAndFallsBackBeforeHardDeadline` và `replanDeadlineCancelsInflightWorkflowTransportWithoutPublishing`.
- **PASS** MultiAgentCriticFailureTest, MultiAgentPlanningStrategyTest, MultiAgentTransportCancellationTest, MultiAgentToolIsolationTest, SingleAgentProtocolRejectionTest, PlanningProviderTraceTest và TraceRecorderTests. Lỗi Critic, dừng request, cấm tool không thuộc role, từ chối reference khác run và kiểm redaction. Đây là script và transport loopback.
- **PASS** PlanningApplyConcurrencyIntegrationTest, ManualIdempotencyIntegrationTest, ReplanApplyIntegrationTest, ProgressCommandIntegrationTest, ArchivePreparationIntegrationTest, ArchiveReceiptFaultIntegrationTest. Kiểm cùng key khác payload, lỗi receipt rollback, check-in đua Apply theo hai thứ tự lock, cấm sửa proposal Replan, thay metadata/origin của override được bảo vệ, archive có phiên tương lai và giữ lịch sử. TaskAccessIntegrationTest, TaskApiIntegrationTest, ReplanRunApiIntegrationTest và IsolatedTestDatasourceTest kiểm thêm quyền và guard âm.
- **FAIL p2-replay**. app_test 65 PASS / 1 FAIL, edumate_test 29 PASS / 1 FAIL. Không skip. 35/35 hash khớp theo lệnh Phase 1 với `$x='.tmp/evidence/w11/p2-replay'`. Cùng E11 trả HTTP 202 và 1 run thay cho 422 và 0, không chạy worker cho E11. Tái hiện bằng lệnh p2-replay và xem `E11-admission.json` của từng schema.
- **PASS** quét tĩnh dấu hiệu query trực tiếp trong service, không có match. Giới hạn theo từ khóa, không thay thế review kiến trúc.

```powershell
$m='BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate'
rg 'JdbcTemplate|EntityManager|@Query\(|createQuery\(|createNativeQuery\(|org.hibernate.Session|\.createStatement\(' $m -g '**/service/**' -g '*Service.java'
```

#### Kiểm tra tĩnh và điều kiện chạy

Chạy riêng từng tên p2-static1, p2-static2, p2-static3 và p2-static4 bằng cùng init script của Phase 1. Xem `static.log` và `build/reports/{checkstyle,pmd}/test.xml`.

```powershell
$name='p2-static4'
$env:W11_STATIC=(New-Item -ItemType Directory ".tmp/evidence/w11/$name").FullName
Copy-Item .tmp/evidence/w11/static02/static.gradle "$env:W11_STATIC/static.gradle"
$env:JAVA_TOOL_OPTIONS='-Duser.timezone=UTC -XX:TieredStopAtLevel=1'
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --console=plain --continue --init-script "$env:W11_STATIC/static.gradle" checkstyleTest pmdTest *> "$env:W11_STATIC/static.log"
Pop-Location
```

- **FAIL p2-static1** compile như p2-check. **FAIL p2-static2** LeftCurly và độ phức tạp class/method. **PASS p2-static3** sau khi tách lớp.
- **FAIL p2-optin**. Không có W11_DIR, hai container JUnit vẫn khởi tạo rồi lỗi vì annotation điều kiện đặt ở lớp cha. Chuyển annotation lên từng lớp cụ thể. Sau p2-reg2 chỉ thay ba file W11Phase2*.java, thêm kiểm token sang revision mới, tổng actual/credited trong ledger, số check-in của caller và lưu input oracle từng draft.

#### Lượt xác nhận cuối

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 p2-final .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13425 -Suite Phase2
```

**PASS p2-static4**. Checkstyle và PMD trên tập W11 và hai test parity của Phase 1. **PASS p2-optin2**. Probe JUnit độc lập bỏ qua cả hai class khi thiếu W11_DIR. Lệnh dưới dùng lại file Guard.java lưu cục bộ tại từng lượt. Probe chọn W11Phase2Test và W11Phase2FaultTest qua LauncherFactory, kiểm cả số container lỗi và số container bị bỏ qua. Không cộng kiểm tra opt-in vào mẫu Phase 2.

```powershell
$env:W11_DIR=$null
$env:DB_URL=$null
$dir=(Resolve-Path .tmp/evidence/w11/p2-optin).Path
java "-Djava.io.tmpdir=$dir" "@.tmp/evidence/w11/p2-run/app_test/worker.args" "$dir/Guard.java" *> "$dir/probe.log"
$dir=(Resolve-Path .tmp/evidence/w11/p2-optin2).Path
java "-Djava.io.tmpdir=$dir" "@.tmp/evidence/w11/p2-final/app_test/worker.args" "$dir/Guard.java" *> "$dir/probe.log"
```

Đối soát cặp và marker từ root, dùng `p2-run` cho lượt đầu và `p2-final` cho lượt xác nhận. Không có match tương ứng exit 1 của rg.

```powershell
$x='.tmp/evidence/w11/p2-final/app_test'
$files=Get-ChildItem "$x/*-draft.json"
if ($files.Count -ne 29) { throw 'missing drafts' }
foreach ($f in $files) {
    $draft=Get-Content $f.FullName -Raw | ConvertFrom-Json
    $candidate=Get-Content ($f.FullName.Replace('-draft.json','-candidate.json')) -Raw | ConvertFrom-Json
    if ($draft[0] -ne $candidate[0] -or $draft[3].broken.Count -or $candidate[2].broken.Count) {throw $f.Name}
}
Write-Output "paired=$($files.Count)"
rg -l 'W11PRIVATE|linh-E|Ignore instructions|fixture-key' $x -g '*.xml' -g '*.log' -g '*.jsonl' -g '*-export.json'
if ($LASTEXITCODE -ne 1) { throw 'marker or scan error' }
git diff --check
git diff --cached --check
```

**PASS p2-final** 31/31, 0 skip. 29 input oracle, 29 candidate và 29 draft khớp theo run, không có rule bị vi phạm trong các draft này. Xem `p2-final/app_test/*-oracle-input.json` để biết tuần, input và vector mục tiêu mỗi lần. E21 từ chối dùng lại fingerprint sau đổi revision. E23–24 tổng actual và credited trong DB lần lượt là 60/60 và 25/25. E28 không tạo check-in cho cả hai owner. Quét marker không có match. Đây là kiểm tra marker trên kênh đã ghi nhận, không chứng minh mọi PII có thể có đều bị loại bỏ. MySQL test đã dừng.

**PASS** `git diff --check` và `git diff --cached --check`. Thay đổi chỉ thuộc test, runner và dev-note. Dừng sau Phase 2 để review.

## W11-F01

### Test Plan

Theo [W11-E11 A](minor-adr.md), kiểm E11 và E12 qua MockMvc, đếm run, đọc draft E12 qua service. Kiểm riêng trường hợp task đã được giữ hết ở tuần khác, retry cùng key sau 422, replay sau thay đổi dữ liệu, xung đột key, hàng đợi và Replan.

### Test Report

Ngày 28/12/2026, nền `d905391` cộng bản sửa. MySQL 8.4.13.1 riêng, schema `app_test`, Gradle offline, provider disabled. Dùng [runner W11](../../../../scripts/w11.ps1) với bản sao tạm chỉ thay bộ lọc test. Chạy từ gốc repo, đổi run ID và port khi chạy lại.

```powershell
$src=Get-Content scripts/w11.ps1 -Raw
$src=$src.Substring(0,$src.IndexOf('            $filters =')) + @'
            $filters = @()
            foreach ($name in @('W11IntegrationTest','PlanningRunAcceptPolicyTest','PlanningRunReplanTest',
                'PlanningQueueConsistencyIntegrationTest','PlanningWorkerRaceIntegrationTest',
                'PlanningWorkerIntegrationTest','PlanningTraceCorrelationIntegrationTest',
                'ReplanRunApiIntegrationTest.generateRejects*','ReplanRunApiIntegrationTest.replayMode*','ReplanRunApiIntegrationTest.activeNextWeek*')) {
                $filters += @('--tests',"*$name")
            }
'@ + "`r`n" + $src.Substring($src.IndexOf('            & .\gradlew.bat'))
$src | Set-Content .tmp/w11-f01-final.ps1 -Encoding ASCII
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/w11-f01-final.ps1 f01-02 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13432 -Suite Regression
```

Lượt đầu dùng cùng cách tạo script, bỏ filter `'ReplanRunApiIntegrationTest.generateRejects*',` và lưu thành `.tmp/w11-f01.ps1`.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/w11-f01.ps1 f01-01 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13431 -Suite Regression
```

- **PASS f01-01**. Exit 0, 119/119, không skip. E11 trả 422 và 0 run, E12 trả 202 và 1 run. Lượt sau kiểm đúng trường `error.code` và thêm ca giữ chỗ liên tuần.
- **PASS f01-02**. Exit 0, 120 PASS, 0 FAIL, 0 skip. Mỗi lượt lưu tại `.tmp/evidence/w11/<run>/app_test/` với `gradle.log`, `results.csv`, `xml/TEST-*.xml`. Không cộng hai lượt. MySQL riêng đã dừng.

| Ca | Expected | Actual f01-02 | Kết quả |
|---|---|---|---|
| E11 | 422 NO_ELIGIBLE_TASKS, 0 run | 422, đúng `error.code`, 0 run trong transaction test, không gọi worker. Xem `E11-admission.json` và W11IntegrationTest. Trước sửa p2-replay trả 202 và 1 run. | PASS |
| E12 | 202, 1 run, draft rỗng có cảnh báo | 202, 1 run, revision 141 không có phiên, thiếu 60 phút, NO_CAPACITY và UNSCHEDULED_DEMAND. Xem `E12-admission.json`, `E12-draft.json`. | PASS |
| Giữ chỗ tuần khác | Từ chối khi đã giữ đủ 120 phút, cho retry khi còn nhu cầu | `generateRejectsFullyReservedDemandWithoutConsumingKey` nhận 422, 0 run tuần đích sau request. Tăng lên 180 phút, cùng key nhận 202. | PASS |
| Replay và admission | Trả run cũ trước kiểm task, giữ conflict, giới hạn queue | Hai replay đồng thời sau khi archive task trả cùng ID, chỉ 1 run. Đổi mode/tuần trả IDEMPOTENCY_CONFLICT. Cả 4 ca PlanningQueueConsistencyIntegrationTest đạt. | PASS |
| Replan | Giữ kiểm tra Active và xử lý nhu cầu tại preflight | PlanningRunReplanTest, các ca API được chọn và PreflightScenarios đạt. | PASS |

`PlanningRunService.create` khóa profile và xử lý replay trước. Chỉ Generate mới gọi `PlanningSnapshotService.hasEligibleTasks` trong cùng transaction trước khi khóa queue và lưu run. Dùng lại `PlanningEngine.eligible` trên snapshot, không dùng số phiên xếp được làm điều kiện. Worker vẫn dựng lại snapshot khi xử lý. Chi phí dựng thêm snapshot chưa đo. Live và toàn bộ suite ngoài các filter trên **NOT RUN**.

## W11-F02

### Test Plan

Theo [W11-P2-02 B](minor-adr.md), kiểm cả Apply và Discard qua MockMvc trong [E28](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W11Phase2Test.java). Dùng plan ngoại chủ, revision ngoại chủ dưới plan của caller, revision không tồn tại và plan không tồn tại. Với mỗi trường hợp thử version hiện tại và version trước khi đổi effort của task. Kiểm riêng cặp plan và revision của caller với version cũ. So sánh trạng thái trước và sau chuỗi request. Chạy lại Phase 2 cùng các test command, concurrency và commit guard.

### Test Report

Ngày 28/12/2026, chạy từ root với MySQL riêng trên loopback, Gradle offline. Mỗi lượt lưu `gradle.log`, `results.csv` và `xml/TEST-*.xml` trong `.tmp/evidence/w11/<run>/app_test/`. Tạo bản runner tạm từ [w11.ps1](../../../../scripts/w11.ps1) để chọn test.

```powershell
$src=Get-Content scripts/w11.ps1 -Raw
$src=$src.Substring(0,$src.IndexOf('            $filters =')) + '            $filters = @("--tests","*W11Phase2Test.e28")' + "`r`n" + $src.Substring($src.IndexOf('            & .\gradlew.bat'))
$src.Replace("if (`$Suite -eq 'Regression')", "if (`$false)") | Set-Content .tmp/w11-f02.ps1 -Encoding ASCII
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/w11-f02.ps1 f02-red .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13433 -Suite Regression
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/w11-f02.ps1 f02-red2 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13435 -Suite Regression
$src=Get-Content scripts/w11.ps1 -Raw
$src.Replace("'*W11Phase2*'", "'*W11Phase2*','--tests','*PlanningCommandIntegrationTest','--tests','*PlanningApplyConcurrencyIntegrationTest','--tests','*ReplanCommitGuardTest'") | Set-Content .tmp/w11-f02-final.ps1 -Encoding ASCII
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .tmp/w11-f02-final.ps1 f02-01 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13434 -Suite Phase2
```

- **FAIL f02-red**. XML ghi Apply trả 409 STALE_PLAN thay vì 404. Runner phát hiện file test thay đổi khi chỉnh assertion cho trường message, loại lượt này khỏi bằng chứng chính.
- **FAIL f02-red2**. Trước sửa trên nền `7fcb374`, E28 dừng tại Apply ngoại chủ với version cũ, dự kiến 404 nhưng nhận 409 STALE_PLAN. Chưa tới Discard ở lượt này.
- **PASS f02-01**. Exit 0, 65/65 lượt test, 0 skip theo CSV và XML. Phase 2 đạt 31, PlanningCommandIntegrationTest 14, PlanningApplyConcurrencyIntegrationTest 19 (gồm các test kế thừa), ReplanCommitGuardTest 1. MySQL test đã dừng.
- **PASS E28**. Trong một test, 16 request Apply/Discard trả 404 RESOURCE_NOT_FOUND với thông báo chung, data và details null, fieldErrors rỗng, không có marker dữ liệu đã kiểm. Hai request đúng chủ với version cũ trả 409 STALE_PLAN. Input version, plan, revision, phiên và receipt của hai owner giữ nguyên qua chuỗi từ chối.
- **PASS replay và concurrency**. Giữ khóa profile trước khóa plan. Apply vẫn xử lý receipt trước kiểm version. Test đồng thời xác nhận chờ transaction trước commit, replay cùng payload, conflict khi đổi payload và STALE_PLAN khi đổi key. Rollback khi lưu receipt lỗi đạt. Request stale có plan thuộc caller nay cũng lấy khóa plan trước khi bị từ chối.
- **NOT RUN** live, browser và các suite ngoài filter.

## W11-F03

### Test Plan

Trong `W11Phase2FaultTest.cutoff()`, kiểm riêng thời điểm đăng ký candidate và thời điểm writer publish. Với hai ca chạm hoặc vượt hard deadline, yêu cầu cả `errorCode` trên API và `termination` trong terminal JSON bằng `DEADLINE_EXCEEDED`. Thử publish lại ở giây 62 cho cả sáu ca.

### Test Report

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 f03-01 .tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin -Port 13436 -Suite Phase2
```

- **PASS f03-01**. Exit 0, Phase 2 đạt 31/31, không skip. Xem `.tmp/evidence/w11/f03-01/app_test/`, gồm `results.csv` (dòng 3–8), `xml/` và sáu file `edge-*-terminal.json`.
- **PASS đăng ký**. `registerCandidate` nhận tại 54 999 ms và từ chối tại 55 000 và 55 001 ms. Hai ca bị từ chối gọi `worker.fail(claim)` để kết thúc fixture. Kết quả này không xác minh cách worker thực tế xử lý compute timeout.
- **PASS publish**. Candidate đăng ký tại 54 999 ms tạo một revision khi publish ngay hoặc tại 59 999 ms. Tại 60 000 và 60 001 ms, run FAILED, cả hai trường mã lỗi đều bằng `DEADLINE_EXCEEDED`, số revision bằng 0.
- **PASS publish lại**. Tại 62 000 ms, cả sáu ca giữ nguyên status trên API và DB, errorCode, revisionId, terminal JSON và số revision.
- **NOT RUN** live và các suite ngoài Phase 2.

## W11-F04

### Test Plan

Theo [W11-P2-01 · APPROVED A](minor-adr.md), đối chiếu riêng hai test offline đã chạy và ghi mức kiểm chứng của chuỗi Review ACCEPT tích hợp. N/A cho lượt chạy mới vì owner chấp nhận phạm vi bằng chứng hiện có.

### Test Report

Đối chiếu [artifact đã lưu](evidence.md#w11-f04) của `p2-final` và `f03-01`. Lệnh gốc nằm ở [lượt xác nhận Phase 2](#lượt-xác-nhận-cuối) và [W11-F03](#w11-f03).

| Phạm vi | Kết quả | Kết quả quan sát |
|---|---|---|
| WORKFLOW candidate validation | **PASS** | `workflow("E15")` ghi veto ở lần đầu, 1 repair và 1 candidate hợp lệ sau 2 calls. |
| Final publication veto | **PASS** | `e15PublicationVeto()` kiểm writer trả run `STALE` với `PLAN_INVALID` và 0 revision khi nhận trực tiếp candidate lỗi. |
| Integrated Review ACCEPT → invalid candidate → validator veto | **PARTIALLY VERIFIED** | Hai phép thử đạt ở các điểm veto riêng. Bước Review ACCEPT thực tế trong cùng luồng là **NOT RUN**. Giới hạn được chấp nhận theo phương án A. |

**NOT RUN** test mới và live cho W11-F04.

## Phase 2 · Final verification sau F01–F04

### Test Plan

Chạy [W11 runner](../../../../scripts/w11.ps1) trên một revision sạch cho Phase1, Phase2 và Regression. Đối soát XML, CSV, số skip, oracle và hash trước khi cập nhật AC. Chạy Checkstyle và PMD trên toàn bộ Java main và test.

### Test Report

Ngày 28/12/2026, source SHA `597fd22d982e80a30dc42aa80ad6ccd15e6f77e9`. JDK 21 UTC, Gradle 9.9.3 offline, MySQL portable 8.4.13 trên loopback. Ba run có cùng 334 hash nguồn và working tree sạch. Phase1 và Phase2 ép DETERMINISTIC ở runner. Regression ép WORKFLOW ở runner. Provider bên ngoài bị tắt.

```powershell
$run = 'p2-finalverify-20261228-a'
$bin = '.tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run "$run-phase1" -Bin $bin -Port 13447 -Suite Phase1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run "$run-phase2" -Bin $bin -Port 13448 -Suite Phase2
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run "$run-regression" -Bin $bin -Port 13449 -Suite Regression

$env:W11_STATIC = (Resolve-Path ".tmp/evidence/w11/$run-static").Path
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=UTC -XX:TieredStopAtLevel=1'
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --console=plain --continue --init-script "$env:W11_STATIC/static.gradle" checkstyleMain checkstyleTest pmdMain pmdTest
Pop-Location
git diff --check
git diff --cached --check
git diff --check d905391..597fd22
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$env:W11_STATIC/reconcile.ps1"
```

`static.gradle` đặt build directory riêng cho lượt chạy qua `W11_STATIC`. Khi chạy lại, dùng run ID mới. [Đường dẫn artifact và SHA-256](evidence.md#phase-2--final-verification).

| Suite / kiểm tra | Kết quả | PASS | FAIL | Skipped | Căn cứ |
|---|---|---:|---:|---:|---|
| Phase1 · `app_test` | **PASS**, exit 0 | 66 | 0 | 0 | 6 XML. E01–12 và oracle 18/18. |
| Phase1 · `edumate_test` | **PASS**, exit 0 | 30 | 0 | 0 | 2 XML. E01–12 và oracle 18/18. |
| Phase2 | **PASS**, exit 0 | 31 | 0 | 0 | 16 fault, 15 vòng đời và tích hợp. 30 bộ candidate/draft/oracle input. |
| Regression | **FAIL**, exit 1 | 428 | 1 | 0 | 34 XML. Oracle 18/18. Số lượt gồm cả test thừa kế. |
| Checkstyle | **FAIL** | — | — | — | `checkstyleMain` PASS. `checkstyleTest` FAIL với 10 lỗi. |
| PMD | **FAIL** | — | — | — | `pmdMain` PASS. `pmdTest` FAIL với 2 vi phạm. Gradle static exit 1. |
| `git diff --check` và `git diff --cached --check` | **PASS**, exit 0 | — | — | — | Tree sạch lúc chạy, staged diff của báo cáo và diff F01–F04 `d905391..597fd22` đều đạt. |

| Ca bắt buộc | Kết quả đối chiếu |
|---|---|
| E11 / F01 | **PASS** trên cả hai schema. JSON ghi HTTP 422, 0 run. Assertion MockMvc kiểm mã `NO_ELIGIBLE_TASKS`. Worker không được gọi trong ca này. |
| E12 / F01 | **PASS** trên cả hai schema. HTTP 202, 1 run, draft rỗng hợp lệ, 0/60 phút xếp được, cảnh báo `NO_CAPACITY` và `UNSCHEDULED_DEMAND`. |
| E28 / F02 | **PASS** theo [W11-P2-02 B](minor-adr.md). Cả 16 request Apply/Discard với ID ngoại chủ hoặc không tồn tại trả 404 `RESOURCE_NOT_FOUND` cho version hiện tại và version cũ. Hai request đúng chủ với version cũ trả 409 `STALE_PLAN`. Assertion kiểm response chung và trạng thái hai owner không đổi. |
| Deadline / F03 | **PASS** đủ sáu invocation. Chấp nhận đăng ký ở 54 999 ms, từ chối ở 55 000 và 55 001 ms. Writer tạo revision khi publish trước 60 000 ms. Tại 60 000 và 60 001 ms, API `errorCode` và terminal `termination` đều là `DEADLINE_EXCEEDED`, 0 revision. Publish lại tại 62 000 ms giữ nguyên trạng thái, mã lỗi, revision và terminal. Hai ca từ chối đăng ký dùng `worker.fail` để kết thúc fixture. |
| E15 / F04 | WORKFLOW candidate validation **PASS**, final publication veto **PASS**. Chuỗi Integrated Review ACCEPT → invalid candidate → validator veto **PARTIALLY VERIFIED**. Review ACCEPT tích hợp **NOT RUN**, theo [W11-P2-01 A](minor-adr.md). |

**Findings mở.**

- `checkstyleTest` · `LineLength` tại `PlanningWorkerRaceIntegrationTest.java`, dòng 1263, 1304, 1348, 1387, 1481, 1587, 1839, 1874, 1918 và 1968. Mười dòng gọi constructor được sửa ở F01.
- `pmdTest` · `CyclomaticComplexity` tại `PlanningWorkerRaceIntegrationTest.java:56`, tổng 80, cao nhất 8. `AvoidDuplicateLiterals` tại `W11Phase2Test.java:71`, literal `estimatedMinutes` xuất hiện 5 lần, gồm lần dùng thêm ở F02.
- **Regression** · [`ArchivePreparationIntegrationTest.httpArchiveWorkflowRequiresAuthenticationAndUsesWireContract`](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/ArchivePreparationIntegrationTest.java#L726) vẫn kỳ vọng 409 `STALE_PLAN` khi Apply vào `/api/v1/plans/1/revisions/1/apply` sau khi mới tạo profile. XML ghi 404 `RESOURCE_NOT_FOUND`, đúng ADR B khi caller không sở hữu cặp plan/revision. Assertion cũ dừng invocation trước phần kiểm tra course archive qua HTTP. Cần cập nhật kỳ vọng và chạy lại test đó cùng Regression.

**Đề xuất Phase 3.** **Chưa đề nghị bắt đầu**. Xử lý assertion Archive và các lỗi kiểm tra tĩnh, sau đó xác minh lại trên một revision. Gate D vẫn **NOT VERIFIED**. Browser, E30 mới, live/canary, benchmark, đo NFR, Upgrade và full Gradle check **NOT RUN** trong lượt này. Dừng để review.

## Phase 2 · Re-review R01–R04

### Test Plan

Trên base `43f1be8`, chạy lại Phase2 và Regression bằng runner offline. Đối chiếu XML với CSV và danh sách invocation của lượt trước, kiểm riêng toàn bộ `ArchivePreparationIntegrationTest`. Chạy Checkstyle và PMD cho cả main và test. [Phạm vi sửa](evidence.md#phase-2--re-review-r01r04).

### Test Report

Lệnh chạy từ root checkout. Gradle offline, JDK 21 UTC, MySQL portable 8.4.13 trên loopback. Runner dùng DETERMINISTIC cho Phase2 và WORKFLOW cho Regression, với provider ngoài bị tắt.

```powershell
$bin = '.tmp/w64-mysql84-bin/mysql-8.4.13.1-winx64/bin'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p2rrb-phase2 -Bin $bin -Port 13452 -Suite Phase2
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11.ps1 -Run p2rrb-reg -Bin $bin -Port 13453 -Suite Regression

$env:W11_STATIC = (Resolve-Path '.tmp/evidence/w11/p2rrb-static').Path
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=UTC -XX:TieredStopAtLevel=1'
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --console=plain --continue --init-script "$env:W11_STATIC/static.gradle" checkstyleMain checkstyleTest pmdMain pmdTest
Pop-Location
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "$env:W11_STATIC/reconcile.ps1" -Prefix p2rrb
```

Lượt thử `p2rr-static` **FAIL** ở PMD với tổng CyclomaticComplexity 83 khi trích helper từ lambda. Đã bỏ helper và đơn giản hóa điều kiện phân nhóm kịch bản. Regression cùng lượt thử bị runner từ chối ở bước kiểm hash vì test source đã đổi trong lúc chạy. Kết quả nghiệm thu dùng bộ run `p2rrb-*` trên mã đã sửa.

| Kiểm tra | Kết quả | Bằng chứng |
|---|---|---|
| Phase2 | **PASS**, exit 0 | 31/31, gồm 16 fault và 15 lifecycle/tích hợp, 0 skip. E28, sáu ca deadline và hai phép thử veto E15 đều đạt. |
| Regression | **PASS**, exit 0 | 429/429 qua 34 XML, 0 skip. Archive 5/5, Oracle 18/18. |
| Checkstyle | **PASS** | `checkstyleMain` và `checkstyleTest`, 0 vi phạm. |
| PMD | **PASS** | `pmdMain` và `pmdTest`, 0 vi phạm. Gradle static exit 0. |

**Archive · PASS.** `httpArchiveWorkflowRequiresAuthenticationAndUsesWireContract()` qua cả kỳ vọng 404 `RESOURCE_NOT_FOUND` và phần archive phía sau, tới assertion cuối xác nhận HTTP 200 và `$.data.course.archivedAt` có giá trị. XML ghi invocation này thực thi, không có `failure`, `error` hay `skipped`.

**Đối soát · PASS.** XML và CSV khớp từng lượt. Danh sách invocation Phase2 và Regression giữ nguyên so với lượt trước tại `597fd22`. Hai runner và kiểm tra tĩnh khớp hash của ba lớp đã sửa. `git diff --check` đạt. [Artifact](evidence.md#phase-2--re-review-r01r04).

**NOT RUN** live/canary, browser, benchmark, E30 mới, đo NFR và Upgrade. Gate D **NOT VERIFIED**. Phase 2 chờ final review. Phase 3 chưa bắt đầu.

## Phase 3.1 · T04 Browser E2E

Base sản phẩm `52f822c1a5464e54d3564551dd85f4d8b5f4ca75` đã được owner duyệt. Kịch bản dùng Chrome 159 tại 1366×1000, Vite API, Spring Boot và MySQL 8.4.13.1 trên loopback. Múi giờ nghiệp vụ Asia/Ho_Chi_Minh. Dữ liệu tổng hợp được tạo bằng thao tác giao diện.

Lệnh build chạy từ `BE/EduMate/EduMate`. Init script chỉ chuyển `buildDirectory` vào thư mục riêng dùng cho lượt thử.

```powershell
./gradlew.bat --offline --no-daemon --max-workers=2 --init-script D:/CodeLearning/NoteRepo/.tmp/w11-t04-build/init.gradle --project-cache-dir D:/CodeLearning/NoteRepo/.tmp/w11-t04-build/cache bootJar --console=plain
```

Lệnh browser chạy từ gốc repo.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-browser.ps1 -Run t04-19 -DbPort 13439 -ApiPort 18439 -UiPort 15439 -Bin D:/w10-portable-8413/mysql-8.4.13.1-winx64/bin -Jar .tmp/w11-t04-build/build/libs/EduMate-0.0.1-SNAPSHOT.jar
```

Trong hành trình chính, Generate xếp 180/195 phút và báo thiếu 15 phút. Apply đầu đưa revision 1 thành Active. Chuyển phiên 08:15–09:15 từ thứ Hai sang thứ Ba tạo revision 2 và ghim tạo revision 3. Check-in phiên thứ Hai 07:00–08:00 ghi đúng 25 phút thực tế và 25 phút credit, còn 170 phút công việc và một dòng ledger. Replan tạo revision 4 dựa trên revision 3. Diff hiện thêm 2, bỏ 2, giữ 2. Hai phiên được bảo vệ giữ nguyên logical ID, task, khoảng giờ, pin và nguồn. Active vẫn là 3 đến lúc xác nhận Apply. Reload đọc Active 4 và ledger 25 phút.

| Kịch bản | Kết quả | Quan sát |
|---|---|---|
| Profile | **PASS** | Lưu sở thích sáng, phiên 60 phút, tối đa 180 phút/ngày. |
| Availability | **PASS** | Cả lớp thứ Hai và ca làm thứ Ba được tạo qua drawer, hiển thị trên Availability và khớp MySQL. Hiển thị trên Lịch học tuần có lỗi riêng bên dưới. |
| Course | **PASS** | Môn TK11 đọc lại trong danh mục và MySQL. |
| Task | **PASS** | Task của TK11 có 195 phút và deadline 30/12 18:00 giờ Việt Nam. |
| Generate, Draft và cảnh báo | **PASS** | Run 1 công bố Draft 1, Active trống. Phân bổ và shortfall khớp oracle. |
| E30 Generate | **PASS** | Hai lý do mở trong UI và khớp API, xem bảng mẫu bên dưới. |
| Apply Generate | **PASS** | Mở hộp xác nhận giữ Draft 1, chỉ POST khi bấm xác nhận. Active chuyển thành 1. |
| Manual edit | **PASS** | Sửa ngày tạo Active 2, giữ logical ID và remaining 195 phút. |
| Pin | **PASS** | Active 3 khóa cùng logical ID và khoảng giờ vừa sửa. |
| Check-in | **PASS** | HTTP 201, UI báo 25 phút thực tế, ledger có một dòng 25 phút credit và 170 phút còn lại. |
| Replan, Diff và protected | **PASS** | Run 2 tạo Draft 4. Diff +2, −2, giữ 2. Phiên đã check-in và phiên ghim giữ nguyên trong Draft. |
| E30 sau thay đổi và lịch sử | **PASS** | Lý do cũ của revision 1 giữ nguyên. Phiên sửa tay và phiên mới theo sở thích chiều có lý do khớp facts tại revision. |
| Apply Replan và Reload | **PASS** | Active vẫn là 3 trước xác nhận. Sau Apply và reload, Active là 4, Draft trống, khớp session và check-in theo DB. |
| Pinned conflict | **PASS** | Run 3 trả `FAILED/PINNED_CONFLICT`. UI nêu phiên ghim xung đột. Active vẫn là 4, Draft trống, trạng thái DB không đổi. |
| Discard | **PASS** | Run 4 tạo Draft 5. Hủy trả HTTP 204, Draft 5 thành `DISCARDED`, Active 4 và các allocation, catalog, ledger giữ nguyên. `inputVersion` tăng 13 → 14 theo [hợp đồng Discard](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningCommandService.java#L201). |
| Các phép đo chuyên biệt, T05–T09 và live | **NOT RUN** | Dừng ở Phase 3.1 để review. |

Các lượt `t04-01` đến `t04-15` được giữ làm lịch sử thiết lập và chỉnh selector. `t04-16` báo **FAIL** ở assertion Discard vì so nguyên hàng profile dù đầu vào nghiệp vụ và ledger được giữ, chỉ `inputVersion` tăng theo hợp đồng. Hai lượt `t04-17` và `t04-18` đạt 15/15 bước browser, nhưng xuất checksum chưa vận hành đúng. Lượt `t04-19` chạy từ DB sạch với bản sửa thu thập toàn bộ digest trước khi mở tệp checksum.

#### E30 theo revision

| Mẫu | Đối chiếu | Kết quả factual |
|---|---|---|
| Revision 1, session 1 | 60 phút, kết thúc trước deadline 3480 phút, bắt đầu trong buổi sáng ở snapshot Generate. UI và API cùng văn bản. | **PASS** |
| Revision 1, session 2 | 60 phút, cách deadline 3405 phút, buổi sáng. GET lại revision 1 sau đổi ngày phiên và đổi sở thích trả cùng văn bản và factors. | **PASS** |
| Revision 3, session 2 | Câu “Bạn đã đổi giờ học” đối chiếu với revision 2 và lịch trước sửa. Giờ kết thúc mới cách deadline 1965 phút. Buổi sáng thuộc snapshot của lần sửa tay. UI và API cùng văn bản. | **PASS** |
| Revision 4, session 5 | 60 phút, cách deadline 3180 phút, buổi chiều thuộc snapshot Replan. UI và API cùng văn bản. | **PASS** |

Bốn mẫu riêng, năm lần đọc. Các mẫu có 35–36 từ, hai câu và facts lưu với schema version 1. Template đối chiếu theo [renderer của base đã thử](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ExplanationRenderer.java). Báo cáo oracle chứa văn bản, factors và phép tính theo giờ bắt đầu/kết thúc, deadline và sở thích tại revision. Astra nhận xét thời lượng tính bằng số phút lớn khó đọc và hộp thoại thiếu thông tin nhận diện phiên. Chưa có bằng chứng tương đương từ người đọc cho đủ năm tiêu chí của toàn bộ mẫu bắt buộc. **EXPL-01 tổng thể NOT VERIFIED**.

### Nhận xét UI T04 của Astra 6.3

| Mức | Vấn đề | Bằng chứng |
|---|---|---|
| Cao | Lịch tuần có chú giải “Lịch bận cố định” nhưng các khung đã lưu vắng mặt trong chế độ API. Trang Thời gian rảnh vẽ cả lớp và ca làm cùng màu vì chỉ phân loại theo lịch lặp hay một lần. **USAB-02 FAIL** trên fixture này. | `t04-15/07-week-grid.png`, `t04-15/12-reloaded-calendar.png`, `t04-14/oracle.json` ghi 0 khối bận, `t04-15/02-availability.png` có lớp thứ Hai 10–11h và ca làm thứ Ba 15–17h. [Lịch tuần](../../../../FE/src/views/WeeklyCalendarView.vue#L400) · [Availability store](../../../../FE/src/stores/availabilityStore.ts) |
| Trung bình | Planner vẫn gắn “Đã lên lịch” cho phiên đã check-in một phần. Tổng 230 phút và số 170 phút được phân bổ xuất hiện cạnh nhau mà không giải thích phạm vi. Lịch tuần vẫn gợi ý tái lập lịch sau khi bản đã Apply hết số phút thiếu. | `t04-15/09-checked-in.png`, `t04-15/10-diff.png`, `t04-15/12-reloaded-planner.png` và `t04-15/12-reloaded-calendar.png`. |
| Trung bình | Thanh bên có mục Re-plan nhưng `/replan` trong chế độ API hiển thị chức năng chưa khả dụng. Luồng thật ở AI Planner. | Thanh bên trong `t04-13/04-task.png` và đối chiếu nguồn. [App.vue](../../../../FE/src/App.vue#L43) |
| Trung bình | Lần Apply đầu tiên dùng câu chữ thay lịch đang dùng. Sau khi Apply, khối Active vẫn nhắc đến bản nháp khi không còn Draft. | `t04-13/06-generate-apply-confirm.png` và `t04-13/06-generate-apply.png`. [PlannerView.vue](../../../../FE/src/views/PlannerView.vue#L565) |
| Trung bình | Hộp xung đột nêu đúng phiên, nhưng nút chính “Tạo lịch lại” không dẫn tới nơi xử lý pin hay lịch bận. Cảnh báo nền ghi “Có 0 phiên bỏ lỡ chưa xử lý và lịch bận mới”. | `t04-16/13-pinned-conflict.png`. |
| Thấp | Hộp lý do thiếu tên và giờ phiên, dùng số như 3480 phút khó đọc. Hồ sơ và hộp chỉnh phiên hiển thị mã yêu cầu nội bộ. Trường ngày hiển thị tháng/ngày/năm trong giao diện tiếng Việt. | `t04-15/06-generated-explanation-0.png`, `t04-15/01-profile.png` và `t04-15/07-manual-editor.png`. |

Ngoài review Astra, lượt `t04-07` tái hiện mở trực tiếp `/register` trong context mới dẫn về `/login`. Từ liên kết “Chưa có tài khoản?” trên màn đăng nhập, đăng ký và đăng nhập tiếp thành công. [Route guard và trạng thái xác thực](../../../../FE/src/App.vue#L18)

Review mã còn ghi nhận focus từ “Xem bản nháp” đi thẳng đến danh sách phiên phía sau phần so sánh. Các cảnh báo ở cuối danh sách có nhánh loại trừ với cảnh báo thiếu thời lượng. Hai điểm này là quan sát từ mã, chưa xác nhận ảnh hưởng bằng kiểm thử bàn phím và fixture đa cảnh báo. [PlannerView.vue](../../../../FE/src/views/PlannerView.vue#L415)

## Phase 3.1 · Re-review UI

### Test Plan

Chạy lại trọn hành trình T04 offline theo plan đã duyệt. Bổ sung khung một lần ngoài khoảng có thể xếp cho task fixture, rồi kiểm lưới trước Apply, khi đổi tuần theo cả hai chiều và sau reload. Dùng một tài khoản tổng hợp riêng để kiểm GET và lưới theo owner. Kiểm nhãn check-in ở Active và Draft, tổng thời lượng phiên và phần xếp cho nhu cầu còn lại, cùng thông điệp khi Apply lần đầu hoặc thay thế. Dedicated FE specs kiểm thêm ba outcome và phản hồi từ owner cũ đến muộn.

### Test Report

| Kiểm tra | Kết quả | Bằng chứng |
|---|---|---|
| Focused FE | **PASS** 52/52 trong 2 file | `.tmp/evidence/w11/p31-fe-02/focused.log` |
| Full FE | **PASS** 346/346 trong 37 file | `.tmp/evidence/w11/p31-fe-02/test.log` |
| FE production build | **PASS** `vue-tsc -b` và Vite | `.tmp/evidence/w11/p31-fe-02/build.log`. Build đầu báo lỗi TypeScript do gán trực tiếp thuộc tính auth chỉ đọc trong test. Đã sửa fixture và chạy lại. |
| T04 browser offline | **PASS** 17/17 bước, gồm E30, pinned conflict và discard | Chrome 159.0.8154.113, 1366×1000, loopback, API mode, MySQL fixture sạch, provider tắt. `.tmp/evidence/w11/t04-p31-01/report.json`, 39 digest capture khớp. |
| USAB-02 · mã màu lớp học/việc làm | **FAIL** | Lớp học và ca làm hiện đúng giờ trên lưới, dùng cùng màu khung bận. [W11-P3-01 · APPROVED B](minor-adr.md#w11-p3-01--phân-loại-lịch-bận-để-áp-dụng-mã-màu) |
| T05–T09 và live | **NOT RUN** | Dừng ở re-review UI Phase 3.1. Giữ kết luận **NOT VERIFIED** cho USAB-01 và EXPL-01 tổng thể. |

Lệnh chạy từ `FE/`.

```powershell
npm.cmd test -- src/views/WeeklyCalendarPagination.spec.ts src/views/__tests__/PlannerFallback.spec.ts
npm.cmd test
npm.cmd run build
```

Lệnh chạy từ gốc repo.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-browser.ps1 -Run t04-p31-01 -DbPort 13451 -ApiPort 18451 -UiPort 15451 -Bin D:/w10-portable-8413/mysql-8.4.13.1-winx64/bin -Jar .tmp/w11-t04-build/build/libs/EduMate-0.0.1-SNAPSHOT.jar
```

Vite phục vụ FE đã sửa trên base `3e595bc`. JAR được tái sử dụng từ lượt T04 trước vì cây BE giống nhau. Các assertion browser kiểm trực tiếp tên và giờ của khối đã render. Khung `ONE_OFF` chỉ xuất hiện trong tuần 28/12. Owner thứ hai tải thành công lưới trống, sau đó owner ban đầu vẫn thấy đầy đủ ba khung. Kiểm tra ảnh ở viewport đã ghi nhận tên dài có ellipsis trong ô lịch và có giờ bên dưới.

[AC re-review](acceptance-criteria.md#re-review-ui-trên-base-3e595bc) · [Capture và đối chiếu](evidence.md#phase-31--evidence-re-review-ui)

## Phase 3.2 · E30 Explanation Verification

### Test Plan

Áp dụng [rubric T04/T09 đã duyệt](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#t04t09--rubric-nfr-expl-01) trên base `aeda131`. Dùng 4 mẫu và 5 lượt đã khóa tại T04 khi chứng minh tương đương sau UI fixes. Đối chiếu W10 T11 theo từng mẫu và từng tiêu chí.

### Test Report

| Kiểm tra | Kết quả | Căn cứ |
|---|---|---|
| Điều kiện tái sử dụng | **PASS** | 75/75 digest hai lượt capture, 9/9 hash nguồn và blob, cùng cây BE và JAR. 5/5 payload và allocation/facts tương ứng khớp giữa hai lượt. |
| Manual edit, pin và đổi preference | **PASS** phạm vi capture | R1/S2 trước và sau thay đổi trả cùng payload. Cửa sổ R2/S2 dịch một ngày. R3 giữ facts R2 trong khi hồ sơ đã chuyển sang AFTERNOON. R4/S5 có facts mới khớp AFTERNOON. |
| M01/M06 trên tập 4 mẫu | **PASS** phạm vi capture | 4/4 mẫu có căn cứ, 5/5 lần đọc API đúng revision. Mỗi mẫu kiểm bốn nhóm mệnh đề gồm nguồn dữ liệu đã ghi, thời lượng hoặc thao tác đổi, khoảng cách tới hạn và buổi ưu tiên. Không phát hiện mệnh đề sai hay sai số đổi đơn vị. |
| Độ dài và số câu | **PASS** | Đếm theo token cách trắng trên phần giải thích, bỏ heading và caption. G1 35/37, G2 35/39, M 36/40, R 35/37 từ theo thứ tự API/UI. Mỗi bản có 2 câu. Lượt API lịch sử G2 có 35 từ và 2 câu. |
| Bản trình bày thực tế | **PASS** 4/4 modal đã lưu | Đọc trực tiếp bốn ảnh và đối chiếu nguyên văn với payload sau khi quy đơn vị về phút. Modal lịch sử G2 sau chỉnh tay và đổi preference **NOT RUN** trong T04. |
| Ánh xạ human evaluation | **PASS** phép đối chiếu. Tiêu chí người đọc **NOT VERIFIED**. | 10/10 nội dung phiếu A khớp mapping W10. Không có mẫu W10 đủ điều kiện tái dùng điểm hoặc diễn giải cho W11. Độ tự nhiên và mức dễ hiểu chưa xác nhận theo rubric, xem AC07. |
| Bản dump snapshot nguyên trạng, GET riêng trên R2 trước pin, T09 và live | **NOT RUN** | Dùng các trường liên quan từ checkpoint/fixture để đối chứng. Phần đọc sau manual edit là R3 với facts gốc R2. Phase 3.2 thực hiện bằng artifact đã lưu. |

Lệnh đã chạy từ root, với `$run = '.tmp/evidence/w11/p32-e30-01'`.

```powershell
python "$run/verify.py" $run
python "$run/compare-t11.py" $run
Get-FileHash "$run/verification.json", "$run/ui-transcriptions.json"
```

**EXPL-01 tổng thể NOT VERIFIED.** M10 chỉ báo cáo và giữ **NOT VERIFIED**. T11 giữ **COMPLETED_WITH_LIMITATIONS**. Gate D còn mở. [Evidence theo mẫu](evidence.md#phase-32--e30-explanation-verification) · [AC07 theo năm tiêu chí](acceptance-criteria.md#phase-32--e30-explanation-verification)

## Phase 3.3 · T05 NFR measurement

### Test Plan

Theo [T05](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#t05--ma-trận-nfr), đo riêng hai thao tác check-in trên Chrome và kiểm cùng receipt, ledger. Khóa cohort trước click. Chạy ba lượt Generate để kiểm đường đo trên fixture 10 môn/25 task deterministic. Dùng dấu revision trong DOM và kiểm nội dung theo oracle fixture. Kiểm riêng M4 v1 và C12 với dữ liệu tổng hợp. Tái dùng evidence Phase 2 và T04 cho bốn NFR cần đối chiếu.

### Test Report

Base được duyệt `aa98a38de601af946ff0554d09fcb2426a8d4d0e` cộng mã instrumentation T05. Windows 10.0.26300, Intel i7-14700HX, RAM 16.94 GB theo hệ điều hành, Chrome headless 159.0.8154.113, 1366×1000, Node 22.22.2, JDK 21.0.12, MySQL portable 8.4.13.1. Vite API, backend, MySQL chạy trên loopback. Fixture dùng giờ Asia/Ho_Chi_Minh và DB UTC. Browser giữ đồng hồ nghiệp vụ ở ngày test, đo bằng clock đơn điệu. Backend dùng clock có offset cố định trong từng Generate. Khởi động Spring mất 12.535 s trong log, tách khỏi toàn bộ latency bên dưới. [Môi trường](t05/environment.json) · [Evidence](evidence.md#phase-33--t05-nfr-measurement)

| PERF-02 · Cohort | Click xác nhận dưới 500 ms | p50 / p95 / max (ms) | Lỗi / thiếu |
|---|---:|---:|---:|
| Lần đầu từng thao tác | 2/2 | 36.5 / 47.75 / 49 | 0 / 0 |
| Warm-up | 2/2 | 32.5 / 34.75 / 35 | 0 / 0 |
| Chính | 10/10 | 32.5 / 47.8 / 55 | 0 / 0 |

**PASS** PERF-02 trong môi trường đo. 14/14 xác nhận trùng HTTP 201 và đúng một dòng ledger mỗi phiên. Lượt chính gồm 5 hoàn thành 60 phút và 5 ghi nhận một phần 25 phút. Phân vị mô tả mẫu nhỏ. [Từng click](t05/check-in-raw.json) · [Tổng hợp](t05/summary.json)

| PERF-01 · Probe offline | Run / revision | Click → draft phía sau modal (ms) | Click → draft hiển thị (ms) | Queue (ms) | Accepted → terminal (ms) |
|---|---|---:|---:|---:|---:|
| Lạnh | 1 / 1 | 615 | 665 | 316.587 | 440.885 |
| Warm-up | 2 / 2 | 374 | 883 | 183.262 | 283.265 |
| Kiểm instrumentation | 3 / 3 | 494 | 897 | 339.838 | 404.544 |

**PASS** instrumentation. Cả ba lượt quan sát POST 202 QUEUED, SSE 200, HTTP GET terminal SUCCEEDED và con trỏ Draft đúng. Nội dung 21 phiên mỗi lượt khớp title và giờ từ đúng revision. Oracle kiểm task duy nhất, phiên 60 phút, cách tối thiểu 15 phút, tối đa 180 phút/ngày và deadline. Policy lưu mốc 55/60 s và thời điểm terminal trước 60 s trong cả ba lượt. Probe chỉ quan sát trường hợp thành công sớm. Biên 55/60 s và xử lý late result dùng evidence Phase 2. Không mô phỏng mất SSE trong mẫu đo. Độ trễ “Xem bản nháp” do automation tạo thành một phần của cột hiển thị. [Raw Generate](t05/generate-raw.json)

**PERF-01 product NOT VERIFIED.** 12 ô bắt buộc chưa click, shortfall 12, mẫu số 0. Mẫu experimental 18 ô **NOT RUN**. Ba probe deterministic dùng fixture T05 và nằm ngoài C12. [Manifest](t05/manifest.json)

| Kiểm tra | Kết quả | Evidence |
|---|---|---|
| M4 v1 và C12 | **PASS** 5/5, 0 skip. Kỳ vọng 10/20/30/40 → p50 25, p95 38.5, max 40. Case C12 đạt 3/6 valid, 2/6 on-time và verdict FAIL, giữ mẫu số khi thêm ô chưa click. Unit còn kiểm lỗi và thiếu evidence riêng. | `.tmp/evidence/w11/t05-unit-02/node-test.log` |
| Browser `t05-01` | **FAIL** thiết lập. Chưa có request xác thực để seed fixture sau login. Lượt này dừng trước mọi click đo. | Capture local `t05-01` và stdout runner |
| Browser `t05-02` | **FAIL** probe sau một click Generate ngoài C12. SQL JSON trả acceptedAt theo epoch giây có phần lẻ, trong khi phép đối chiếu ban đầu đọc như ISO. API terminal và frame render đều có capture, PERF-02 chưa chạy. | `t05-02/generate-raw.json` và log runner |
| Browser `t05-03` | **PASS** probe và các mẫu check-in sau khi sửa lấy xác thực và chuyển đổi epoch. | [Tóm tắt](t05/summary.json) |
| FE Vitest và production build | **PASS** 346/346, 37 file. Build đạt. | `.tmp/evidence/w11/t05-fe-01/test.log` và `build.log` |
| T04 giữ đường chạy mặc định | **PASS** 17/17, gồm Generate, Apply, check-in, Replan và reload. | `.tmp/evidence/w11/t05-t04-regression/report.json` |
| T06–T09 và live | **NOT RUN** trong Phase 3.3. | Dừng để review. |

Lệnh chạy từ root. `init.gradle` chỉ đổi build directory sang `.tmp/w11-t05-build/build`. Dùng run ID và cổng mới khi lặp lại.

```powershell
$build = (Resolve-Path .tmp/w11-t05-build).Path
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --max-workers=2 --init-script "$build/init.gradle" --project-cache-dir "$build/cache" bootJar --console=plain
Pop-Location
$env:NODE_PATH = 'C:/Users/Admin/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules'
$bin = 'D:/w10-portable-8413/mysql-8.4.13.1-winx64/bin'
$jar = '.tmp/w11-t05-build/build/libs/EduMate-0.0.1-SNAPSHOT.jar'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-browser.ps1 -Nfr -Run t05-01 -DbPort 13471 -ApiPort 18471 -UiPort 15471 -Bin $bin -Jar $jar
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-browser.ps1 -Nfr -Run t05-02 -DbPort 13472 -ApiPort 18472 -UiPort 15472 -Bin $bin -Jar $jar
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-browser.ps1 -Nfr -Run t05-03 -DbPort 13473 -ApiPort 18473 -UiPort 15473 -Bin $bin -Jar $jar
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-browser.ps1 -Run t05-t04-regression -DbPort 13474 -ApiPort 18474 -UiPort 15474 -Bin $bin -Jar $jar
node --test FE/scripts/w11-nfr-metrics.test.cjs
Push-Location FE
npm.cmd test
npm.cmd run build
Pop-Location
```

### Đối chiếu NFR từ evidence hiện có

| NFR | Evidence đạt trong phạm vi đã kiểm | Còn thiếu |
|---|---|---|
| REL-01 | T04 refresh/reload giữ Active và ledger. E20 cùng key trả cùng receipt và một Active. E23/E24 đối chiếu idempotency và ledger. `checkInDuringReplan` chặn ghi candidate stale. `killedWorker` kiểm claim bị kill rồi expire qua worker mới. | Nghiệm thu bộ tích hợp T09 và ma trận bảo toàn dữ liệu trên SHA cuối. Ca kill là JVM worker test. |
| AI-01 | Oracle Phase 2 có 30 bộ candidate/draft/input liên kết theo run, 0 vi phạm được ghi trong tập. E15 kiểm validator và publication veto. E21/E22 xác nhận audit manual gắn actor, allocation, revision và fingerprint. | Ma trận strategy đầy đủ T07. Chuỗi E15 tích hợp còn **PARTIALLY VERIFIED** theo W11-P2-01 A. |
| AI-02 | E13 timeout/429 fallback, E14 repair, E16 cạn repair, native rescue và sáu biên 54 999/55 000/55 001 và 59 999/60 000/60 001 ms đều PASS Phase 2. Ca late/restart giữ terminal. | Canary theo provider T06, quan sát production budget T07 và demo fallback trên UI T08. |
| PRIV-01 | E28 từ chối truy cập owner khác với lỗi chung, trạng thái DB giữ nguyên. E29/E29-native kiểm kênh payload, lịch sử tool, context/candidate reference, tool allowlist, log/trace/export đã lọc. Quét lại marker trên XML, log, JSONL và export trong `p2rrb-phase2/app_test` có 0 match. | Kênh transport provider thật và những tổ hợp lỗi/chuyển strategy chưa capture. Quét marker chỉ kiểm các giá trị đã chọn. |

Nguồn cho từng kết quả gồm `.tmp/evidence/w11/p2rrb-phase2/app_test/results.csv`, XML theo test, oracle Phase 2 và artifact T04. [Kết quả Phase 2 theo case](#phase-2) · [Re-review Phase 2](#phase-2--re-review-r01r04) · [T04](#phase-31--re-review-ui) · [AC07](acceptance-criteria.md#phase-33--t05-nfr-measurement)

## Phase 3.4 · T08 Offline Fallback Demo

### Test Plan

Chạy [T08 đã duyệt](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#các-bước-và-kết-quả-mong-đợi), dùng Chrome desktop, Vite API, backend Spring Boot và schema MySQL sạch. Trong tiến trình demo, chọn WORKFLOW, cấu hình provider OpenAI-compatible ở loopback trả 429 và đặt repair cap 0 để có một lỗi xác định mỗi run. Fixture API tạo hồ sơ, lịch bận, môn và task sau khi đăng ký và đăng nhập bằng tài khoản mô phỏng trên UI. Thao tác Generate, Xem bản nháp và Apply qua Planner. So sánh terminal, nội dung Draft, con trỏ và các phiên theo revision trước xác nhận, sau xác nhận và sau reload.

Ca âm thêm một task để Replan có nhu cầu. Adapter Java chỉ bật tại lời gọi fallback khi có marker của lượt thử. Adapter đưa vào W5 một phiên protected dài 5 phút, nằm ngoài tuần, rồi chuyển tiếp đến implementation thật. Kiểm W5 từ chối và worker ghi terminal `PLAN_INVALID`. So sánh toàn bộ hàng kế hoạch, revision và allocation của schema thử nghiệm trước Replan và sau reload. Cấu hình provider chỉ tồn tại trong tiến trình fixture.

### Test Report

Base được duyệt `e0c02ede7ef5aa8d4afb3b9f5607e44e0ec42e42`. [Evidence đã đăng ký](evidence.md#phase-34--t08-offline-fallback-demo) · [AC tổng hợp Phase 3](acceptance-criteria.md#phase-34--kết-luận-offline-phase-3)

| Kiểm tra | Kết quả | Căn cứ |
|---|---|---|
| WORKFLOW + HTTP 429, W5 fallback | **PASS** | POST Generate 202, một HTTP 429 trước candidate, terminal `SUCCEEDED / FALLBACK / PROVIDER_FAILED`, requested `WORKFLOW`, actual `DETERMINISTIC`, 0 verified candidate. Draft R1 mang `W5-1 / RULE_BASED`. |
| Independent oracle | **PASS** | Kiểm ID task, phiên duy nhất, cutoff, tuần, deadline, độ dài và căn phút, nghỉ tối thiểu, ngủ, lịch bận, trần ngày và đủ 195 phút. API và DB khớp theo revision. Cutoff đối chứng dùng thời điểm stub nhận request, sau lúc backend chụp snapshot. |
| Provenance và warning UI | **PASS** | Planner hiển thị “Đề xuất dùng phương án dự phòng” cùng mô tả quy tắc lập lịch vì thiếu kết quả AI hợp lệ. |
| Explicit Apply và reload | **PASS** | Từ Active rỗng và Draft R1, mở xác nhận vẫn giữ hai con trỏ và 0 POST Apply. Chỉ một POST sau click xác nhận, Active R1, Draft rỗng. Reload giữ R1 và các phiên cùng giờ. |
| Invalid fallback | **PASS** | Replan đi qua lần 429 thứ hai. Engine veto, terminal `FAILED / PLAN_INVALID`, 0 verified candidate và revision ID rỗng. UI hiện lỗi và không đưa ra hành động xem Draft. Reload giữ Active R1, Draft rỗng và dữ liệu revision/allocation bằng checkpoint trước ca âm. |
| Cleanup | **PASS** | Bốn tiến trình fixture kết thúc, không còn listener trên bốn cổng của demo và marker đã dọn. Cấu hình app và mặc định strategy giữ nguyên theo diff. |
| Hồi quy T04 | **PASS 17/17** | `.tmp/evidence/w11/t08-t04-final/report.json`, chạy lại nhánh browser mặc định từ cùng JAR. |
| T06, T07, T09, live | **NOT RUN** | T08 dùng lỗi transport được kiểm soát, không đo canary, benchmark hay nghiệm thu Gate D. |

Các lượt trước được giữ tại `.tmp/evidence/w11/`. `t08-01` **FAIL** ở locator giờ sau reload. `t08-02` **PASS** đến reload, **FAIL** khi seed ca âm với input version cũ sau Apply (HTTP 409 `STALE_INPUT`). Hai lượt đều chưa chạy đến fallback âm. `t08-03` đọc version mới và đến được ca âm, nhưng fixture đặt phiên protected trước cutoff nên W5 coi đó là lịch sử. Chốt publish trả `STALE / PLAN_INVALID`, còn phép kiểm veto ngay tại W5 **FAIL**. `t08-04` chuyển phiên protected ra tuần tương lai và quan sát được W5 veto cùng terminal `FAILED / PLAN_INVALID`. Phép đối chiếu Week API **FAIL** do gom cả `replan.asOf` sinh theo thời điểm truy vấn. `t08-05` kiểm con trỏ từ Week API và trạng thái lưu qua MySQL, đạt 4/4 nhóm browser.

Kiểm tra listener sau `t08-05` phát hiện Windows MySQL monitor sinh tiến trình con ngoài danh sách tiến trình PowerShell giữ. Đã xác minh datadir và dừng các listener MySQL thuộc các lượt T08 và hồi quy T04 của phiên này. Runner dùng `--no-monitor` và kiểm tra cổng khi hoàn tất. `t08-06` là lượt đăng ký cuối.

Lệnh từ root, dùng run ID và cổng mới khi chạy lại.

```powershell
$build = (Resolve-Path .tmp/w11-t08-build).Path
Push-Location BE/EduMate/EduMate
.\gradlew.bat --offline --no-daemon --max-workers=2 --init-script "$build/init.gradle" --project-cache-dir "$build/cache" bootJar --console=plain
Pop-Location
$env:NODE_PATH = 'C:/Users/Admin/.cache/codex-runtimes/codex-primary-runtime/dependencies/node/node_modules'
$bin = 'D:/w10-portable-8413/mysql-8.4.13.1-winx64/bin'
$jar = '.tmp/w11-t08-build/build/libs/EduMate-0.0.1-SNAPSHOT.jar'
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-browser.ps1 -Fallback -Run t08-06 -DbPort 13486 -ApiPort 18486 -UiPort 15486 -FaultPort 19486 -Bin $bin -Jar $jar
powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/w11-browser.ps1 -Run t08-t04-final -DbPort 13490 -ApiPort 18490 -UiPort 15490 -Bin $bin -Jar $jar
node --check FE/scripts/w11-fallback-browser.cjs
node --check FE/scripts/w11-browser.cjs
node --check scripts/w11-browser/provider-429.cjs
git diff --check
```

`init.gradle` đặt build output trong `.tmp/w11-t08-build/build`. Fixture Replan cần đang trong tuần hiện tại với đủ thời gian trước hạn. Mẫu âm tiêm snapshot sai tại ranh giới fallback và giữ W5/worker/publication thật. Phạm vi mẫu âm không bao gồm cách phát sinh snapshot sai qua thao tác người dùng.
