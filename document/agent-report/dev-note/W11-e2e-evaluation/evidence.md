# Evidence · W11

## Bàn giao

Tự rà soát [Final Acceptance](acceptance-criteria.md#final-acceptance) ngày 29/12/2026 trên `0d996eb`, theo yêu cầu owner. Đây là rà soát của tác nhân thực hiện. Quyết định duyệt, merge và phát hành thuộc owner.

| Phạm vi | Đối chiếu với Phase 5.2 tại `599c1a2` |
|---|---|
| Backend | `git diff --name-only 599c1a2 0d996eb -- BE FE` trả về 5 file main và 10 file test. Thay đổi ở PlanningNativeTransport, PlanningProvider, PlanningProviderConfiguration, SingleAgentPlanningStrategy và TraceRecorder cần kiểm transport, provider, retry và trace. Tree `BE/EduMate/EduMate/src/main` tại `0d996eb` là `db942e7b073ed8cd735691193baaa7fc9f22c1c7`. |
| FE | `git rev-parse 599c1a2:FE 0d996eb:FE` cùng trả `fe7cb64b139d282800f69b9855377e6e50dd1283`. Thay đổi FE trong bàn giao chỉ là README. Dùng lại [Vitest 346/346 và build](test-plan-report.md#phase-52--full-regression-và-static-analysis-offline). Không suy ra có E2E mới với backend đã đổi. |
| Product | Đối chiếu [cells.csv](phase-5-3-5/cells.csv) bằng `Import-Csv` và `Group-Object group,oracle,full,junit`. Oracle đạt 120/120 từng nhóm. Live giữ 3 JUnit FAIL, 106 delegation và 2 dispatch thiếu usage. Mẫu, số liệu và phê duyệt cũ giữ nguyên. |

### W11-H01 · Thứ tự kết thúc HTTP

[CI be8f0e8](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52453610988) **FAIL**, [CI 1c43f2f](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52454764725) **PASS**, [CI 0d996eb](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52455534827) **FAIL**. Cùng source BE theo `git diff be8f0e8 0d996eb -- BE`. Hai lượt lỗi cùng ghi 865 invocation, 1 FAIL, 28 SKIP. Xem [assertion tại thời điểm lỗi](https://github.com/PhDuy2005/NoteRepo-DoAn2/blob/0d996eb514e8743da43aa01e68df592499dddba2/BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/planning/provider/MultiAgentPlanningStrategyTest.java#L394-L400).

Nhánh `serial=false` vượt kiểm tra overlap, rồi thất bại khi kiểm `planner.start < critic.end < planner.end`. Server mở latch ngay sau khi ghi response. Client ghi `end_ns` trong `PlanningNativeTransport.finishSpan` sau đó theo lịch thực thi của thread riêng. Latch cũ không bảo đảm thứ tự giữa hai client. Artifact HTML xác nhận assertion false, thiếu timestamp gốc để xác định thứ tự cụ thể của từng lần lỗi. Không suy ra vi phạm deadline hoặc mất overlap trong production.

## Phase 5.3.5

Nguồn tại `be8f0e8` gồm [120 ô live](sol-t07-120.json), [checkpoint 13 ô](sol-t07-checkpoint.json), [ledger offline](p43-product/run-ledger.jsonl), [JUnit offline](p43-product/checks.csv), [tổng hợp offline](p43-product/summary.json), [cặp gốc](p43-product/paired-deltas.jsonl) và [SHA-256](p43-product/SHA256SUMS). Chỉ đếm 120 test W11ComparativeTest theo ID, không cộng test phụ. Checkpoint là một phần của 120 ô live.

[extract.cjs](phase-5-3-5/extract.cjs) đọc bản lưu cục bộ `.tmp/evidence/w11/sol-product-01…05`, các thư mục theo ID và `p43-product-final`. Script đối chiếu số dispatch, token, snapshot và overlap, chỉ xuất [giá ước tính cùng số đo HTTP](phase-5-3-5/guard-spans.csv) và [ordinal task cùng số phút](phase-5-3-5/task-map.json). Không xuất lịch thô. Chi phí lấy từ estimatedPicoUsd tại guard, chia 10¹² ra USD. Theo bảng giá owner ngày 29/12/2026 cho Sol, trên một triệu token, input 2 USD, output 10 USD, đọc cache 0,10 USD, ghi 30 phút 2,50 USD hoặc 12 giờ 5 USD. [Monitor](../../../../scripts/w11-campaign/resources.cjs) dùng mức bảo thủ khi thiếu thông tin cache. Không thay usage thiếu bằng ước lượng.

[Tệp xuất và phương pháp](phase-5-3-5/README.md) · [Lệnh kiểm tra](test-plan-report.md#phase-535)

## T07 Live Product

Các lệnh dưới đây ghi lại lịch sử thực thi từ gốc repo. Mỗi lệnh có `--live` phát sinh chi phí. Không chạy lại các ID đã thử.

```powershell
node .tmp/evidence/w11/sol-product-01/live.cjs --live
node .tmp/evidence/w11/sol-product-02/live.cjs --live
node .tmp/evidence/w11/sol-product-03/live.cjs
node .tmp/evidence/w11/sol-product-03/live.cjs --live
node .tmp/evidence/w11/sol-product-03/checkpoint.cjs
node .tmp/evidence/w11/sol-product-04/check-guard-offline.cjs
node .tmp/evidence/w11/sol-product-04/live.cjs --live
node .tmp/evidence/w11/sol-product-05/live.cjs --live
node .tmp/evidence/w11/sol-product-04/final.cjs save
node .tmp/evidence/w11/sol-product-04/enrich.cjs
```

Lệnh checkpoint **PASS** khi đối soát 13 ID theo thứ tự ledger, 33 dispatch duy nhất, giới hạn mỗi ô, JUnit, oracle và terminal. [Snapshot kết quả](sol-t07-checkpoint.json) chỉ cộng token từ phản hồi có usage. Trường `unknown` đếm dispatch thiếu usage.

Phần 04 và 05 cùng tài khoản C. Kiểm guard offline **PASS**. Runner live 01 **FAIL** khi đếm CSV, 02 bị ngắt, 03 **FAIL** HTTP 503, 04 **FAIL** khi witness thiếu usage trong trace, 05 **PASS** 96/96 JUnit với giới hạn đo ghi trong báo cáo. Hai lệnh tổng hợp cuối **PASS** cho [120 ô](sol-t07-120.json), bao gồm khớp ID, hash snapshot chuẩn hóa bỏ ID dòng bảo vệ, policy, trần từng ô, dispatch, oracle, terminal và 15 render. Đường dẫn cục bộ theo mẫu `.tmp/evidence/w11/sol-product-<part>-<id>/app_test/`.

Hai thư mục đầu thuộc tài khoản ban đầu. Thư mục thứ ba thuộc [quyết định đổi tài khoản](../../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-t07-02--đổi-tài-khoản-sol). Đối chiếu `configured-binding.json`, `campaign.json`, `audit.jsonl` từng phần với `native-dispatch-ids.json`, JUnit XML, oracle và terminal tại thư mục cùng tên thêm hậu tố `-<ID>/app_test/`. Guard chạy trong JVM và proxy loopback. Không xác nhận cô lập toàn hệ điều hành. [Test Report](test-plan-report.md#t07-live-product)

## Sol T06 online

[So sánh 15 lượt](test-plan-report.md#sol-t06-online) · [Tiêu chí nghiệm thu](acceptance-criteria.md#sol-t06-online) · [Thay đổi trong PR #17](https://github.com/PhDuy2005/NoteRepo-DoAn2/pull/17)

Ngày 29/12/2026, hai đợt cùng gửi `cx/gpt-6.2-sol` và nhận `gpt-6.2-sol` trên Windows native qua proxy loopback. Mỗi đợt dùng một working tree và bộ chạy riêng. Đợt sau thay đổi cả prompt, logic phục hồi và phép đo nên không thể quy toàn bộ chênh lệch cho một thay đổi.

| Bản tổng hợp | Nguồn dưới `.tmp/evidence/w11/` | SHA-256 của JSON chuẩn hóa LF |
|---|---|---|
| [Trước sửa](sol-t06/before.json) | `sol-rerun-01/summary.json` trên nền `5ed478a`. Lượt 01–13 ở `sol-rerun-01`, lượt 14–15 tiếp tục ở `sol-rerun-01-b` với ngân sách còn lại. | `dda67226fc89223daf1bd6fe70559b55c8c5b544141aae904d1ac8d87e8abf80` |
| [Sau sửa](sol-t06/after.json) | `sol-step5-01/summary.json` trên nền `ec3f0a7` cùng thay đổi chưa commit khi chạy, sau đó ghi nhận trong `69c28e8` và `b82a8b1`. | `501acd7044390c1fbfc1c1dce4b50bbebd342c2afe96e964d6cf5ac44ae9ce70` |

Hai tệp giữ nguyên schema của từng lần tổng hợp. Thời gian và số lần gửi trước sửa dùng `elapsedMs` và `dispatch`, sau sửa dùng `ms` và `http`. Trường `verified` là số phương án được xác minh. `scripted` đếm lượt Supervisor giả lập. Không so trực tiếp `overlapMs` giữa hai đợt vì mã tổng hợp cũ lấy phần giao lớn nhất, mã mới cộng các phần giao thực tế.

### Kiểm tra offline L03 và L04

Ngày 29/12/2026, chạy từ gốc repo bằng PowerShell. **PASS** cho đối chiếu hai bản tổng hợp và cấu hình offline. Lệnh đầu xác nhận cả ba phản hồi rỗng, dẫn đến [L03 FAIL](test-plan-report.md#đối-chiếu-l03-và-l04). Lệnh sau chỉ đọc ma trận hiện có.

```powershell
node -e "
const assert=require('node:assert/strict')
const base='./document/agent-report/dev-note/W11-e2e-evaluation/'
for(const [name,dir] of [['before','sol-rerun-01'],['after','sol-step5-01']]){
  const x=require(base+'sol-t06/'+name+'.json'), r=x.rows
  assert.deepEqual(x,require('./.tmp/evidence/w11/'+dir+'/summary.json'))
  assert.deepEqual(r.map(t=>t.id),Array.from({length:15},(_,i)=>'T06-SOL-'+String(i+1).padStart(2,'0')))
  assert.equal(r.reduce((s,t)=>s+(t.http??t.dispatch),0),x.calls)
  assert.equal(x.input+x.output,x.tokens)
  assert.equal((5*x.input+10*x.output)/1e6,x.estimatedUSD)
  assert(r.every(t=>t.oracle[0]===60))
  console.log(name,r.filter(t=>t.java==='PASS').length,x.calls,x.tokens,x.estimatedUSD)
  if(name==='after'){
    assert(r.every(t=>t.status==='PASS' && t.ms<=60000))
    assert(r.slice(0,12).every(t=>t.actual==='SUCCESS'))
    assert(r.slice(12).every(t=>t.actual==='FALLBACK' && t.closed && t.termination==='COMPUTE_DEADLINE_EXCEEDED'))
    assert(r.slice(3,6).every(t=>t.invalidReturned && t.immediateRecovery===false && t.nextFinish==='stop' && t.nextTextLength===0 && t.retries===1))
  }
}"

node -e "
const m=require('./scripts/w11-campaign/manifest.cjs').prepareManifest()
const r=m.productAttempts
console.log(m.mode,m.seed,m.defaultStrategy,m.matched,m.computeMs,m.executionMs,r.length,new Set(r.map(t=>t.id)).size)
for(const e of ['E0','E1','E2','E3','E4']){
  const a=r.filter(t=>t.configuration===e)
  console.log(e,a.length,new Set(a.map(t=>t.fixture+'-'+t.repetition)).size,a.filter(t=>t.fixture==='C12').length,[...new Set(a.map(t=>t.maxHttpDispatches))])
}"
```

### Đường chạy và giới hạn bằng chứng

- Bộ chạy cục bộ tạo bản sao test Java để nối guard, ghi terminal và chạy các probe ngoài C01-E2. Có guard JVM, không có xác nhận cô lập mạng ở mức hệ điều hành. Không dùng kết quả này để kết luận runner chuẩn chạy được đủ 15 lượt từ một checkout mới.
- Đợt sau dùng policy C01 từ `supervisor-comparative-01/app_test/`, thay model fixture bằng Sol rồi kiểm tra hash từng lượt. E2 dùng `w6.3-single-agent-v3`. E3/E4 giữ `w6.4-multi-agent-v3`. [Lock thiết kế](l02-c/sol-t06-runtime-lock.json) giữ mốc lịch sử và trạng thái dự kiến. Không cập nhật ngược `NOT RUN` trong lock thành kết quả live.
- Mỗi thư mục chạy có `campaign.json`, `audit.jsonl`, `wire.jsonl` và `report.json`. Thư mục cùng cấp có hậu tố `-T06-SOL-NN/app_test/` giữ JUnit, `results.csv`, trace và oracle. Đây là bằng chứng cục bộ. Hai JSON đính kèm chỉ chứa kết quả tổng hợp.
- Đếm tại guard → gateway. Không còn yêu cầu đang xử lý hoặc thiếu usage khi kết thúc mỗi phần. Số lần gửi vật lý phía upstream và hóa đơn **NOT VERIFIED**. Theo [cách tính chi phí](../../../../scripts/w11-campaign/resources.cjs), khi thiếu thông tin ghi cache, bộ chạy dùng mức ước tính bảo thủ. Hai tổng khớp phép tính `(input × 5 + output × 10) / 1.000.000` USD với số token trong bảng. Chi phí không gồm các lượt chẩn đoán ngoài hai đợt.

### Lệnh đã chạy

Các lệnh dưới đây ghi lại thứ tự gọi script từ thư mục gốc. `W11_ROUTE_PACKAGE` trỏ đến bản cài đặt cục bộ. Mỗi thư mục đã dùng chỉ dành cho đối chiếu. `live.cjs` gửi yêu cầu có chi phí. Hai lệnh `audit-run.cjs` và `report.cjs` chỉ tổng hợp dữ liệu đã lưu.

```powershell
node .tmp/evidence/w11/sol-rerun-01/account-pin.cjs
node .tmp/evidence/w11/sol-rerun-01/prepare.cjs
node .tmp/evidence/w11/sol-rerun-01/live.cjs
node .tmp/evidence/w11/sol-rerun-01-b/account-pin.cjs
node .tmp/evidence/w11/sol-rerun-01-b/prepare.cjs
node .tmp/evidence/w11/sol-rerun-01-b/live.cjs
node .tmp/evidence/w11/sol-rerun-01/audit-run.cjs
node .tmp/evidence/w11/sol-rerun-01/report.cjs

node .tmp/evidence/w11/sol-step5-01/account-pin.cjs
node .tmp/evidence/w11/sol-step5-01/prepare.cjs
node .tmp/evidence/w11/sol-step5-01/live.cjs
node .tmp/evidence/w11/sol-step5-01/audit-run.cjs
node .tmp/evidence/w11/sol-step5-01/report.cjs
```

Lệnh kiểm tra snapshot offline `node scripts/w11-campaign/refresh-manifests.cjs --check` **PASS**. Kết quả này chỉ xác nhận fingerprint nguồn.

Các mục sau giữ lịch sử chẩn đoán và kiểm kê offline, gồm mốc `19377bd`.

## Sol T06 · Windows native offline rehearsal

Ngày 29/12/2026, working tree có thay đổi chưa commit. `runtimeRevision` và `sourceSha256Lf` trong [Sol lock](l02-c/sol-t06-runtime-lock.json) giữ baseline `719bf25306b9660e8d907d8500db915deb8a3312`; đối chiếu từng hash với `git show` tại revision đó sau chuẩn hóa LF không có mục lệch hoặc thiếu. `workingTreeSourceSha256Lf` là snapshot riêng, không đại diện một commit hoặc quyền chạy live. [Script refresh và kiểm tra](../../../../scripts/w11-campaign/refresh-manifests.cjs) tính lại từ nguồn hiện tại; chạy `--check` sau khi code ổn định để phát hiện snapshot cũ.

Windows token ở Medium, nhóm Administrators chỉ deny-only. WFP chưa được thiết lập hoặc xác minh. JVM guard cho rehearsal dùng SecurityManager của JDK 21, không cô lập JNI/native, socket kế thừa hoặc tiến trình khác; không có attestation OS. Xem [kết quả kiểm tra](test-plan-report.md#sol-t06--windows-native-offline-rehearsal).

Rehearsal `controller-rehearsal-07` lưu kết quả test và oracle ở `.tmp/evidence/w11/controller-rehearsal-07/app_test/`, admission/usage và outcome ở `.tmp/evidence/w11/controller-rehearsal-07-controller/`. Lượt Node cuối lưu log tại `.tmp/evidence/w11/native-node-final-01/node-test.log`. Các file `.tmp` là evidence cục bộ, không phải artifact đã commit.

## Sol T06 · Live preflight

Ngày 29/12/2026 owner chọn bảng ước tính OpenAI trong ảnh đính kèm cho Sol T06. Dòng `gpt-6.2-sol` ghi input $2, output $10, cached input $0,10, cache write 30m $2,50 và 12h $5. Manifest lưu theo USD mỗi triệu token, đơn vị giả định do ảnh cắt không hiện đơn vị. Giá đã ghi nhận cho ước tính, billing áp dụng cho account #1 chưa xác minh.

Kiểm tra local đọc `OPENAI_BASE_URL` và `OPENAI_MODEL` từ `.env`, parse URL, đối chiếu SHA-256 và model với manifest T00, rồi kiểm listener bằng `Get-NetTCPConnection -State Listen`. Snapshot chỉ giữ kết quả đối chiếu và số listener. Route HTTP loopback có listener, còn upstream/account/model hiệu lực và rate card chưa có bằng chứng.

Lượt kiểm tiếp mở cơ sở dữ liệu của route local bằng `node:sqlite` với `readOnly: true` và đọc catalog giá local. Cấu hình ghi `round-robin` với 6 kết nối upstream active. Credential local khớp một bản ghi active có `accessRestricted=0`. 185 bản ghi Sol lịch sử đi qua 3 connection ID và có ước tính local dương. Catalog có 0 mục giá cho alias yêu cầu và 0 mục cho cặp upstream/model quan sát. Các ước tính lịch sử thiếu xác nhận billing áp dụng. Snapshot chỉ lưu số đếm và trạng thái đã lọc. Không phát request tới provider.

| Bằng chứng | SHA-256 |
|---|---|
| Manifest Sol T06 tại lượt preflight lịch sử, chuẩn hóa LF; file hiện tại đã được cập nhật | `c2c50f7d2f4cc4c05acb216a23205bb71d024e9a653cd6356fb88e1bc0fd3e09` |
| `sol-wire-contract-bd5c331e/wire-fingerprints.json` | `28176571563e36489e76f65e56c5dfa431300b54280ceb98d86ff7dc68c6d288` |
| `sol-topology-677b057f/topology.json` | `5b7e3c3832ab8079b8a783f05a56b5f4e02f34c04f6eae34461b5d1866295bd6` |
| `sol-estimate-gate-8f5a0772/configured-guard.json` | `9e043632076e08b17d33b7f9ec900c6862e043518bf356f867c9b1f5fb44d815` |
| `sol-account-pin-6f7dee62/configured-binding.json` | `102ce8f9687e7655ff7d6c416900528a23f4a2daa7760689dbfe00171d765c62` |
| `sol-preflight-153980a4/local-route.json` | `fd6218fd9db97767aae455021a17a0a649fe5d514fd14b11e432a4585aec6252` |
| `sol-preflight-153980a4/guard-rerun/tests.tap` | `5aa1ad21af7922869a3c8b0473074d28b3d5947aa05426a274833b10cc9d2dae` |
| `sol-preflight-153980a4/node-isolation.log` | `647a1db07a7a4eb247234b5a0b6d0f68e64320fa0d3d2bfce65b930fd88764e6` |
| `sol-preflight-153980a4/java-isolation-current.log` | `124809231e20efec3ee1af4ef2525f9b183ccac0a721f30144e7f6ac47d40a10` |
| `sol-preflight-153980a4-campaign/app_test/results.csv` | `cbfde58853b017d6bd7ee0dbf779aa98c9003be10abc306cbf5e476adea978e3` |
| `sol-route-audit-917e5875/route-account-rate-audit.json` | `a32d08b7b2dd6fe7ed220f403f47d7ce05134d206e5f9b40c267d7fe357a47b7` |
| `sol-route-audit-74c898c8/route-account-rate-audit.json` | `5a2e80a464e7fe9c7bce87a7d545ac770f654f20ef745db8f1efde86fe6ae200` |
| `sol-route-auth-a388efa7/chat-auth-audit.json` | `424fa48eb80f0f9361a8e49221162e0f24cb0be0bd6fb2e02083d46dd6e8a10f` |
| `sol-route-audit-3175f99b/route-account-rate-audit.json` | `e09f0ade90e3de3fb1d20abc1367606d29095431b03404a0a3bb203798d8b163` |
| `sol-route-audit-3175f99b/chat-auth-audit.json` | `cf0ef1214afe7d1776b6ba12004bb7be01733fad7711f1eaa79dcc5215c30b03` |
| `sol-closed-check-9978495a/focused.tap` | `b8f87d1c35087ed04c9730f37c99c883d8334cebb4520d5fae93b229ad90d086` |
| `sol-owner-config-6798552f/binding-static.json` | `7d7f63ca3283d68d401ddad45f95bd780d5380911eacd1b3f5cebceabfc0d535` |
| `sol-owner-config-6798552f/listener.json` | `794646ddf34b44714509152cfbcd3f3269feb13e1414d09b45399377e1a58a98` |
| `sol-single-smoke-5dca0536/java-isolation.log` | `f4b0435be1b55d0cfed4f9b82f0245b77e7bf28cb252e832953681affe628f31` |

Audit `sol-route-audit-74c898c8` sau khi owner tắt RR đọc lại cấu hình riêng của Sol và cấu hình global. Cả hai đều bỏ trống, nên bộ chọn account của bản cài `0.6.3` dùng mặc định `fill-first`. Kiểm mã của handler chat cho thấy nhánh fallback loại account vừa lỗi và tiếp tục chọn account khác cho cùng request. Vẫn có 6 kết nối upstream active, credential vẫn không giới hạn và catalog local vẫn có 0 mục giá phù hợp. Kết quả là kiểm tĩnh cấu hình và mã cài đặt. Không phát request provider.

Audit `sol-route-auth-a388efa7` xác nhận cả 6 kết nối active đều dùng OAuth và đều qua được bộ lọc model cấu hình trước khi xét cooldown. Handler chat gọi bộ chọn account mà thiếu account pin. Sau HTTP 401/403, executor có thể refresh credential rồi thực hiện lại cùng request trên account đó. Vì vậy, giới hạn model còn một account chỉ xử lý khả năng đổi account. Route vẫn cần vô hiệu hóa hoặc loại bỏ nhánh gửi lại sau auth refresh để đáp ứng giới hạn một dispatch. Audit chỉ đọc, 0 dispatch live.

Audit ngày 29/12/2026 (`sol-route-audit-3175f99b`) xác nhận còn 1/6 kết nối active. Kết nối duy nhất dùng OAuth và đủ điều kiện theo bộ lọc model cấu hình. Base local và model yêu cầu khớp hồ sơ, nhưng handler vẫn thiếu account pin trong runtime và vẫn có thể gửi lại sau auth refresh. Catalog local chưa có mục giá áp dụng. Kiểm tĩnh, 0 dispatch live.

Audit `sol-owner-config-6798552f` xác nhận priority #1 active và #2–#6 disabled, với selector mặc định `fill-first`. Base loopback khớp fingerprint L01, có một listener và một credential local active khớp cấu hình. Registry của bản cài `0.6.3` khai báo `cx/gpt-6.2-sol` qua OpenAI Responses với model upstream kỳ vọng `gpt-6.2-sol`. Account và model upstream thực tế của T06 **NOT VERIFIED**. Nhánh refresh/replay của executor chạy khi gặp 401/403, dùng auth và refresh thành công. Nhánh này thiếu điều kiện cấu hình tắt và độc lập với chiến lược chọn connection. Bản cài có bảng ước tính Sol đi kèm. Rate card áp dụng cho account #1 **NOT VERIFIED**. Snapshot chỉ giữ kết quả đã lọc, 0 dispatch live.

Audit `sol-account-pin-6f7dee62` lưu fingerprint của ID connection #1 đã cấu hình, theo mẫu SHA-256 `w11-sol-configured-connection:<connectionId>`. Đọc cùng snapshot SQLite read-only, 54 lượt Sol lịch sử mang ID đó và có ước tính dương tại gateway. Giá input/output trong bundle khớp ảnh owner. Chưa có bằng chứng billing áp dụng, giá cache hoặc response của T06. Lưu `configuredGateway` riêng với các trường binding hiệu lực còn trống. [Test Report](test-plan-report.md#sol-t06--live-preflight)

Artifact cục bộ nằm dưới `.tmp/evidence/w11/`. Manifest giữ ordinal, ID, repetition, executor, expected terminal, cap và 24 fingerprint nguồn. Evidence timeout/cancel áp dụng Amendment C, ghi usage và billing chưa đối soát, giữ quyết định dừng nếu usage thiếu.

## Amendment W11-L02 C

### F01–F03 · Integration offline

- Suite Campaign chạy luồng enqueue → Java worker → campaign proxy → scripted upstream → verifier/publication. C01 E0/E1/E2/E3/E4 có lần lượt 0/1/3/6/6 physical dispatch. Với mỗi cấu hình, UUID do Java cấp khớp ingress và upstream, cùng counter ba cấp. E3/E4 cùng snapshot và normalized policy, oracle `broken=[]`, vector `[60]`. E3 overlap 0 ns, E4 5.485.900 ns với đỉnh 2 child. Các lượt E3/E4 dùng cùng cấu hình route/model fixture và proxy riêng theo lượt.
- Probe egress chạy binding SDK trên JVM Linux riêng trong Docker. Cả loopback của caller lẫn IP bridge của proxy đều từ chối kết nối trực tiếp tới cổng upstream. 503 + Retry-After: 0 ghi ID `38a7c919-747e-4ffa-94cf-5c209469a465` đúng một lần ở mỗi hop. Lần gọi lại cùng lượt bị chặn tại Java. Stop snapshot có 2 input, 1 output, 0 ID thiếu usage và lý do `UNEXPECTED_PROVIDER_ERROR`.
- Controller bị kill ở cấp tiến trình. Tiến trình mới trả session mới, trạng thái CLOSED và từ chối replay chính grant cũ. Cổng cũ trả `ECONNREFUSED`. Audit byte-for-byte giữ nguyên và upstream chỉ có request đã cấp trước kill. Probe kiểm riêng việc worker bị kill khi controller còn sống cũng đạt.
- C-T03–C-T05 chạy lại cùng F03. Proxy tiếp nhận usage hợp lệ trên 401/429/503 và HTTP 200 có error envelope. Các request hợp lệ tiếp theo bị chặn trước upstream. Usage và chi phí quan sát trong phép kiểm là số liệu fixture.

| Artifact | SHA-256 |
|---|---|
| `.tmp/evidence/w11/l02-f01-java-final/app_test/results.csv` | `cbfde58853b017d6bd7ee0dbf779aa98c9003be10abc306cbf5e476adea978e3` |
| `.tmp/evidence/w11/l02-f01-phase2/app_test/results.csv` | `0da8f2022cc48824cd0142fbae80a1668fa55f76f73e91621e04643db608433b` |
| `.tmp/evidence/w11/l02-f01-docker-r1/isolation.log` | `1f566bc549773da4a12ac101671bc6a2ab802ff5863f82afe76902792a78ec0c` |
| `.tmp/evidence/w11/l02-f02-f03-final/tests.tap` | `2d7611881663f1ae6cac634c4064062d06b419251f8a121372dd67d451ddaa78` |
| `.tmp/evidence/w11/l02-f02-f03-final/controller-restart-audit.jsonl` | `af2c1fb6038aec1ec72004e20748c5af51dbca8200321856caf60d5f1eef2025` |

Suite Campaign lưu ID và counter của từng probe vào `C01-E0-campaign.json` đến `C01-E4-campaign.json` trong `.tmp/evidence/w11/l02-f01-java-final/app_test/`. JVM Docker dùng image ID `sha256:66dceb27e72436291ccd1e78716de3b567383298e610d7870963821e18add23f`. [Lệnh test và giới hạn](test-plan-report.md#f01f03--targeted-integration)

### C-T03–C-T06

- Ca hai child về ngược thứ tự dừng ở phase token 5 khi đã debit 2 dispatch. Tại stop có 1 dispatch in-flight và cost quan sát 7 pico-USD. Sau drain có 9 token, vượt phase 4 token. Billing tới muộn thay estimate của cùng ID, tổng 8 pico-USD gồm 2 billed và 6 estimated, còn 1 ID chưa đối soát. Mọi giá trị USD trong ca đều là fixture tổng hợp.
- Ca ngưỡng cost dừng tại 4 pico-USD. Bill tới muộn hạ tổng quan sát còn 1 pico-USD và lượt mới vẫn bị chặn. Ca local Ollama giữ 0 phí API khi đã xác minh loopback, rồi khóa khi nhận bill tổng hợp dương.
- Ca kill ghi được một admission, một completion và outcome `SUCCESS`. Attempt còn lại `NOT RUN`. Controller từ chối cấp lại campaign, worker mới báo `CLOSED` và gọi tiếp cổng cũ trả `ECONNREFUSED`. Số upstream giữ 1.
- Comparative C01 chạy E3/E4 với snapshot và normalized policy cùng hash, cùng fixture/model và giao thức loopback. Hai run thành công, mỗi run 6 HTTP, oracle `broken=[]`, vector `[60]`. E3 overlap 0 ns, đỉnh 1. E4 overlap 2.730.800 ns, đỉnh 2. Phase 2 kiểm thực thi tại 54.999/55.000/55.001 và 59.999/60.000/60.001 ms, gồm veto candidate lúc đủ 55 s, veto publish lúc đủ 60 s, timeout fallback và native rescue.
- Manifest giữ nguyên 15 ID và thứ tự Sol, tổng cap 252. Product giữ seed 19377 và 120 ID theo ledger, tổng cap 1.344, gồm C12 12 NFR + 3 experimental. Route/account và rate card thực chưa xác minh.

| Artifact | SHA-256 hoặc dữ liệu đối chiếu |
|---|---|
| `.tmp/evidence/w11/l02-c-resources-verified/tests.tap` | `e543e917426ce9eaf92f964dd045f378577d1d3cfebba03be909a4c03c09d496` |
| `.tmp/evidence/w11/l02-c-resources-verified/restart-audit.jsonl` | `3f11a747ce78b1d29b1d1cb849057483ceaeb07eece1f664d7c44c2ebb9d08b6` |
| `.tmp/evidence/w11/l02-c-isolation-final/isolation.log` | `22494815ecf11af65e6790e1bba3bc431527ff09d2845985423662bbf1223b95`, 1 ingress / 1 upstream, 2 bypass TCP bị từ chối. |
| `.tmp/evidence/w11/l02-c6-comparative/app_test/` | `xml/`, `comparative-parity.json`, `C01-E3/E4-{snapshot,policy,overlap,oracle}.json` theo từng cấu hình. |
| `.tmp/evidence/w11/l02-c6-phase2/app_test/` | `xml/`, fixture `E13-timeout/` và `E29-native/`. |

### Baseline C-T01/C-T02

Hai bộ quan sát HTTP đếm request tại ingress và upstream loopback độc lập với counter của guard.

| Probe | Ingress | Upstream | Kết quả |
|---|---:|---:|---|
| Slot cuối cấp attempt, phase, campaign | 4/ca | 2/ca | Mỗi ca gồm 1 lượt khởi tạo và đúng 1 child được gửi. Ca campaign chuyển phase, tổng 2 gồm 1 ở T06 và 1 ở T07. |
| Cap 0 từng cấp, gồm E0 | 2/ca | 0 | Counter ở cả ba cấp bằng 0. Harness thử trước và sau khi mở phase. |
| Hủy trước/sau debit | 1 / 2 | 0 / 1 | Hủy trước giữ counter 0. Hủy sau giữ 1 ở cả ba cấp và lượt kế bị chặn. |
| Hai child có đủ quota | 3 | 2 | Hai ID khác nhau cùng in-flight ở upstream, lượt kế bị chặn. |
| 503 E1/E2/E4, 429, 307, 401 | 1/ca | 1/ca | Mỗi ID được debit một lần. Đích redirect nhận 0 request. |
| Upstream disconnect | 2 | 1 | Lượt kế dùng ID mới sau lỗi bị cap chặn. |
| Repair và replay ID | 4 | 2 | Repair dùng ID mới. Replay khóa campaign, probe sau đó bị từ chối tại ingress. |
| Docker bridge cô lập, 503 + Retry-After: 0 | 1 | 1 | ID `ab2fb082-6cc1-43e6-9555-f49ac8d55cdd` ở cả hai hop. Caller có 0 default route. Gọi trực tiếp cổng upstream qua loopback của caller và địa chỉ bridge của proxy đều trả `ECONNREFUSED`. |

- `.tmp/evidence/w11/l02-c-final/guard.tap` có SHA-256 `b1927dd96e5f02330387f13eb77e606c266ffc349ad68dc29e0adddf1a8b38dc`.
- `.tmp/evidence/w11/l02-c-final-isolation/isolation.log` có SHA-256 `509ba1fa4137a42374793c1ff1170eb03bd71b6c507f6edd161db0a1d7675ba3`.

[Lệnh và phạm vi kiểm chứng](test-plan-report.md#amendment-w11-l02-c)

## Phase 5.3.1 · T00 offline preflight

### Route và hợp đồng tính phí

- Tệp `BE/EduMate/EduMate/.env` local khai báo provider `openai`, request model `cx/gpt-6.2-sol` và base URL hợp lệ theo kiểm tra tĩnh. SHA-256 của base đã lọc là `52626807554664341ac245ed80e335779e9763ecc39c7cd24f184e2144ee925c`. Đây là cấu hình trên đĩa. Spring có thể override bằng `edumate.planning.endpoint` và `edumate.planning.model`. Code chuẩn hóa và hash URL khi lập policy, sau đó so policy khi worker thực thi. Cần đối chiếu endpoint upstream và account của runner trước live. [Cấu hình provider][p531-provider] · [Chuẩn hóa URL][p531-config]
- Đọc lại capture W6.5 Sol local `.tmp/w65-multi-io/2026-12-22T06-31-19-169Z/provider-io.jsonl`, SHA-256 `c384cc4e56e0439971042080b951bd8d9a2736eb89a0fb670f32cd3d63eaa1f4`. Request model `cx/gpt-6.2-sol` ở 60/60 request, với `max_tokens=4096`, `n=1`, `parallel_tool_calls=false`, `tool_choice=auto`. Response trả `gpt-6.2-sol` và usage ở 60/60 HTTP 200. Capture qua loopback ghi body và status, thiếu định danh route/account upstream để đối chiếu với cấu hình hiện tại. [Evidence W6.5](../W6.5-initial-evaluation/evidence.md#chạy-lại-với-gpt-62-sol)
- Kiểm kê hồ sơ W6.5, ADR L02, cấu hình và adapter chưa có rate card được owner xác nhận cho route/account, biểu phí bắt buộc hay tài liệu xác nhận cận token. Giá 5/20 USD mỗi triệu token trong L02 là giả định dự toán. Native kiểm độ dài body theo byte và gửi `max_tokens=4096`. Cần cận input trên request đã serialize, gồm framing và tool/schema/history, cùng bảo đảm cận output tính phí bao gồm reasoning nếu áp dụng. WORKFLOW dùng options chung và không đặt `max_tokens` tại đường gọi này. M5 chi phí **UNAVAILABLE**. [L02](../../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-l02--trần-tài-nguyên-và-điều-kiện-dừng--approved-a) · [Native][p531-native] · [WORKFLOW][p531-config]

### HTTP dispatch và budget

| Kiểm kê | Cơ chế tại `f39a5e7` | Khoảng trống L02 |
|---|---|---|
| Atomic reservation | E0 chạy deterministic. E1 kiểm attempt trước model call, E2/E3/E4 lấy step grant trước model call. Native interceptor kiểm body/deadline, đăng ký call và gọi `chain.proceed`. WORKFLOW đăng ký call qua interceptor riêng. | Thiếu reservation calls/token/USD nguyên tử, dùng chung cấp attempt/phase/campaign tại từng HTTP dispatch. |
| Concurrent dispatch | E3/E4 dùng cùng budget từng run và quy tắc delegation. E4 quản lý permit và tối đa hai child theo policy đã kiểm. | Permit quản lý concurrency. Hai child chưa cạnh tranh trên cùng số dư campaign. |
| Cancel và timeout | Context hủy OkHttp call theo invocation và khi đóng context, từ chối đăng ký muộn. Loopback xác nhận peer nhận EOF sau deadline. | Không có reserve để giữ sau cancel/timeout. EOF chỉ quan sát được ở phía client. |
| Retry | Options dùng `maxRetries(0)`. Probe loopback mỗi đường WORKFLOW, SINGLE_AGENT và MULTI_AGENT ghi một dispatch cho 429, hai dispatch cho 503 khi response đầu trả `Retry-After: 0`. | Một lượt logic có thể phát nhiều HTTP request. Rào đặt ở application interceptor chỉ quanh `chain.proceed` sẽ bỏ lọt follow-up bên dưới. |
| Missing usage | Tracer cập nhật `PlanningTokenUsage` sau response. Bộ đếm đánh dấu thiếu metadata bằng usage không đầy đủ. | Thiếu ledger giữ reserve, ghép billing và hoàn phần dư sau đối soát. |
| Quota exhaustion | Unit tests kiểm cap theo strategy và từng run. E0/E1/E2/E3/E4 có cap mặc định 0/4/12/20/20. | Thiếu kiểm spent cộng reserved và stop trước HTTP cho từng chiều calls, token và USD trên toàn campaign. |

[Native transport][p531-native] · [WORKFLOW][p531-provider] · [Execution context][p531-context] · [Budget limits][p531-limits] · [Usage tracer][p531-tracer] · [Kết quả loopback](test-plan-report.md#phase-531--t00-offline-preflight)

### Manifest, parity và oracle

- [Manifest T06 Sol](t00/canary-manifest.json) khóa 15 attempt và fingerprint nguồn trên `f39a5e7`, SHA-256 `97ac369a1970575435878225546ba94179d511ece671e0534a4a9b01428c4f7b`. Route/account binding, effective prompt/tool/schema và policy hash của cấu hình sẽ chạy cần đối chiếu lại trong môi trường runner trước live.
- So byte các artifact C01 E3/E4 trên cùng snapshot, allocation shape và policy. SHA-256 chung lần lượt là `6255c149552a8925e36aeaad4b340e57d64ce103cd0b80faf2e30a6cbe98149a`, `bd9859d83e988f693bdbf353b05405fbcdddc6dc7e48dd28746ab5f98dc626ad` và `2024053110e6cf40c30bf322c6b909abc71768bd1b1949269d788c210115de04`. Mỗi cấu hình có một cặp eligible. Overlap HTTP E3 là 0 ns, E4 là 1.282.500 ns. Oracle C01 xác nhận vector `[60]` và suite oracle **PASS 18/18**. Provider loopback dùng `fixture-model`.
- Đối chiếu thứ tự 120 ô Product từ manifest gốc với manifest sinh lại, seed `19377`, 24 ô mỗi cấu hình. C12 có 12 ô PERF-01 và 3 ô E3 experimental. Kiểm cap Product `24 × (0+4+12+20+20) = 1.344`. T07 live cần manifest thực thi riêng sau gate L03 và quyền owner. [Manifest tham chiếu](t06-t07/comparative-manifest.json)

[p531-provider]: ../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningProvider.java
[p531-config]: ../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningProviderConfiguration.java
[p531-native]: ../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningNativeTransport.java
[p531-context]: ../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningExecutionContext.java
[p531-limits]: ../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningBudgetLimits.java
[p531-tracer]: ../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningModelTracer.java

## Phase 5.2 · Full Regression và Static Analysis offline

Nguồn chạy là `599c1a20ec8007c1a82bbfb9c09c976e11621ddf`, cây làm việc sạch lúc khởi chạy. Tree BE `63b99c4018ee735424484ad42258c3f7db7aff0f` và tree FE `fe7cb64b139d282800f69b9855377e6e50dd1283`. Ba manifest backend xác minh hash của 341 tệp mỗi lượt, gồm nguồn chính, Java test, Gradle config và runner tương ứng.

- Windows 11 Pro build 26300, Microsoft OpenJDK 21.0.12, Gradle 9.9.3, Node 22.22.2, npm 10.9.7, Vitest 3.2.7, Vite 6.4.6 và Python 3.14.8. JVM/MySQL chạy UTC. Gradle dùng cache hiện có tại `.tmp/p42-gradle` và cờ `--offline`. FE dùng dependencies đã cài.
- MySQL Community 8.4.13 portable 8.4.13.1. W11 Regression dùng `127.0.0.1:13527/app_test`, backend mặc định lượt đầu dùng `127.0.0.1:13528/edumate_test`, lượt chạy lại dùng `127.0.0.1:13529/edumate_test`. Mỗi instance khởi tạo datadir mới, xác minh lại `@@datadir` qua đúng cổng và cấp quyền đọc lock metadata cho user fixture. Test dùng khóa JWT và mật khẩu tạm qua environment.
- W11 Regression đặt WORKFLOW trong môi trường test. Backend mặc định dùng cấu hình WORKFLOW của ứng dụng, profile `test` và tắt opt-in W11. Cả hai dùng provider disabled hoặc fixture/mock theo từng test. [Cấu hình ứng dụng](../../../../BE/EduMate/EduMate/src/main/resources/application.yml) · [Profile test](../../../../BE/EduMate/EduMate/src/test/resources/application-test.yml) · [Runner W11](../../../../scripts/w11.ps1)

Artifact thô và file `*-timing.json` ghi thời điểm bắt đầu/kết thúc UTC, wall clock và exit code, nằm cục bộ dưới `.tmp/evidence/w11/`. Datadir, log server và bản runner backend mặc định nằm dưới `.tmp/`.

| Lượt | Artifact chính |
|---|---|
| `p52-599c1a2-reg` | `environment.json` + `environment.sha256`, `app_test/{gradle.log,results.csv,xml/}`. CSV đã đối soát từng invocation với XML. SHA-256 `C780242D81EE3B38D4AF80E3EC43FC13E5C694A9F81AA0D8D0E0E656F669B454` trùng CSV Phase 4.2. |
| `p52-599c1a2-full` · lượt đầu | `gradle.log`, 31 XML một phần trong `build/test-results/test/`, 4 static report và JAR. Bản tổng hợp giữ `full-first-thread-dump.log`, `full-first-worker-stop.json` và snapshot `full-retry-codecache.log`. |
| `p52-599c1a2-full-retry` · chạy lại | `environment.json` + `environment.sha256`, `gradle.log`, `build/test-results/test/`, `build/reports/{checkstyle,pmd,jacoco}/`, `build/libs/`. SHA-256 của `EduMate-0.0.1-SNAPSHOT.jar` là `09551ee7aff550634401120723af9c2a3336947d74ea1ef605d5e89a4ec01913`. |
| `p52-599c1a2-a` · tổng hợp | `toolchain.json`, `inventory-summary.json`, `*-inventory.csv`, `*-timing.json` và log đầy đủ của các lượt chạy. |
| `p52-599c1a2-a` · FE | `fe-test.log`, `fe-junit.xml`, `fe-build.log`, `fe-dist-sha256.txt` (36 tệp, SHA-256 manifest `B96F326C0C9BAAB390000CD306FA196A61CE653D7CA9A4FA6359CC476AABC7FE`), `fe-w11-metrics.tap` và `fe-coverage-setup.log`. |
| `p52-599c1a2-a` · E30 | `e30-python.log`, `e30-coverage.log` và `e30-line-coverage/`. |

[Test Report và kiểm kê skip](test-plan-report.md#phase-52--full-regression-và-static-analysis-offline)

## Phase 5.1 · T09 Final Integration offline

Các artifact nằm ở `.tmp/evidence/w11/<run>/` trong checkout. Đối soát `environment.json` với `environment.sha256`, so từng invocation trong `app_test/results.csv` với `app_test/xml/` và so manifest hash với checkout. Production backend và build config khớp byte ở cả hai lượt tái sử dụng. P2 chỉ khác runner do thêm suite mới. P42 còn khác `W11ComparativeTest.java`, lớp ngoài các filter Regression và ngoài ma trận T09. Các fixture và test được trích dẫn tại P2/P42 đều khớp.

| Run | Base | SHA-256 của `app_test/results.csv` |
|---|---|---|
| `p2rrb-phase2` | `43f1be8` | `0DA8F2022CC48824CD0142FBAE80A1668FA55F76F73E91621E04643DB608433B` |
| `p42-reg-offline-03` | `c463379` | `C780242D81EE3B38D4AF80E3EC43FC13E5C694A9F81AA0D8D0E0E656F669B454` |
| `p51-upgrade` | `b858f9d` | `F9EFD6757634F5C4CFB54C2873A2D7D005ACD4BA020986B3307F699CCB3EAD4E` |
| `p51-focused-final` · assertion fixture ban đầu | `b858f9d` + test | `D59272DCC1EEB1D6718ECE639F990097875095150FE9040CA34C6B26C9B399A8` |
| `p51-focused-b` | `b858f9d` + test | `F01B03A7AB9C81675B7F19C4B5AA7D60104910875E07E68358D07375EF7478A5` |

- Restart dùng child JVM bị kill sau khi ghi `p2rrb-phase2/app_test/claimed.txt`. XML xác nhận assertion expiry và retry của worker trên cùng MySQL.
- XML của `p51-upgrade` ghi Flyway tới V2, V10, V13 và V16. Artifact `T09-*-oracle-input.json`, `T09-*-candidate.json` và `T09-*-draft.json` cùng XML chứng minh allocation và đối soát DB trong lượt focused.
- Review kiến trúc theo [worker](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorker.java), [Apply transaction](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningCommandService.java) và [repository](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/repository/PlanningRunRepository.java).

## Phase 4.3 · Product Budget Benchmark

Owner **APPROVED** tại `b858f9d` ngày 28/12/2026. Backend CI run `52277107985` kết thúc `success` trên `b858f9dcb1955cb935540dfb7f368ae61c2076c5`. [Backend CI](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52277107985)

- [Ledger 120 ô](p43-product/run-ledger.jsonl) ghi run/revision, verdict và vector oracle, chỉ số chất lượng, timeline, cấu hình, outcome, resource counters và evidence C12. [Summary M1–M6](p43-product/summary.json) · [120 chênh lệch ghép cặp](p43-product/paired-deltas.jsonl) · [Môi trường](p43-product/environment.json) · [SHA-256](p43-product/SHA256SUMS)
- [Manifest gốc](t06-t07/comparative-manifest.json) có SHA-256 `a4b03d5ddbfac40b3dd76d58923df30a5b16d100e145c00a63a92bfcf15fae81`, khớp byte với manifest runner tạo trước benchmark. Manifest ghi nhận 240 ô kế hoạch, gồm 120 matched giữ **NOT RUN**. Kết quả product nằm trong ledger của lần chạy Phase 4.3.
- Cặp so sánh gồm 96 cặp E1–E4 với E0 và 24 cặp E4 với E3. Snapshot khóa theo deadline/importance/thứ tự task, phút cutoff, cap, busy và protected shape. Mỗi run kiểm logical ID protected thực trước khi chuẩn hóa ID giữa owner trong phép ghép cặp.
- Raw MySQL/API/oracle/trace, SHA từng snapshot, log Gradle và JUnit XML nằm tại `.tmp/evidence/w11/p43-product-final/`. Ledger chỉ lưu dữ liệu fixture đã lọc. SHA của hồ sơ commit tính trên LF. Mốc server persisted đo từ MySQL. Thời gian worker trả về cho cận trên commit trong harness. C12 dùng timestamp riêng từ Chromium.
- **F01.** Đối soát `correlation_id` giữa trace của cả 120 lượt và metadata đã lưu. 48 trace E3/E4 ghi Planner gọi `validate_plan` với trạng thái `started`. Verifier ở cuối trace kiểm draft, và raw bundle thiếu kết quả validation gắn với candidate đầu. Witness ghi `firstCandidateFromTrace` cho lượt mới. Reporter đánh dấu `UNAVAILABLE` cho giá trị Multi-Agent legacy thiếu trường này. Ledger và summary được tạo lại từ raw bundle gốc. `SHA256SUMS` dùng LF cho cả năm artifact, sửa cả hash của `environment.json` vốn được tính trên CRLF. Nội dung `environment.json` giữ provenance lần đo gốc. [Kết quả kiểm chứng F01](test-plan-report.md#test-report-f01)
- **F02.** Tái tổng hợp từ `p43-product-final/app_test`. Đối chiếu 120 trace với correlation đã lưu và 48 capture `*-overlap.json` với run ID. Mỗi capture E3/E4 có ba span HTTP con. E3 đạt đỉnh 1 và E4 đạt đỉnh 2 ở cả 24/24 lượt mỗi cấu hình. Phép đo vòng đời child invocation thiếu sự kiện kết thúc. Các timestamp persisted, worker return và browser được giữ theo đúng phạm vi quan sát. [Kết quả kiểm chứng F02](test-plan-report.md#test-report-f02)

## Phase 4.2 · Audit matched budget

Audit trên base `c463379`, theo [W11-02 A](../../dev-plan/W11-e2e-evaluation/minor-adr.md#quyết-định-w11-đã-duyệt).

| Ô | Đường dispatch và trần product |
|---|---|
| E1 · WORKFLOW | `PlanningProvider.request` gọi `tryStartModelAttempt` trước `PlanningModelTracer.call`. Mỗi lượt tạo hoặc repair tiêu một proposal và một model grant. Interceptor của `PlanningProviderConfiguration.chat` đăng ký HTTP call để hủy theo claim. Workflow chưa đặt output-token cap ở adapter này. [Provider](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningProvider.java) · [Cấu hình transport](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningProviderConfiguration.java) |
| E2 · SINGLE_AGENT | `SingleAgentPlanningStrategy` đi qua `PlanningNativeTransport`. `tryStartAgentStep` cấp model grant theo maxSteps trước SDK call. Native transport áp `maxOutputTokens` và giới hạn byte của body. Giới hạn byte không xác lập số input token provider tính. [Native transport](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningNativeTransport.java) |
| E3/E4 · MULTI_AGENT | Supervisor, Planner và Critic đều qua `MultiAgentDelegationParser` → `PlanningNativeTransport` → `tryStartMultiStep` trên cùng execution context. Counter model grant dùng chung trong một claim. E3 thay executor trong harness để chạy tuần tự. E4 dùng executor product, giới hạn hai child đồng thời. [Parser](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/MultiAgentDelegationParser.java) · [Planner ngân sách](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningBudgetPlanner.java) · [Executor E3](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/planning/provider/W11Executor.java) |

- `PlanningBudgetLimits` chọn trần model theo strategy. Grant hiện được cấp trước khi interceptor kiểm request và đăng ký HTTP call, nên tổng grant có thể lớn hơn số request nhận tại provider. SDK đặt `maxRetries(0)`. Khi triển khai matched cần kiểm thêm redirect và retry của HTTP client tại ranh giới dispatch. [Giới hạn product](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningBudgetLimits.java)
- `PlanningModelTracer` lấy input/output sau khi SDK trả response. `PlanningTokenUsage` cộng từng trường không âm và đánh dấu đầy đủ khi số báo cáo đủ hai trường bằng số model grants. Không có khóa theo invocation hoặc reservation. Context bỏ usage sau submit hoặc cutoff. Call hủy hoặc response thiếu usage có thể làm số liệu không đầy đủ. [Tracer](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningModelTracer.java) · [Usage](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningTokenUsage.java) · [Context](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningExecutionContext.java)
- Run khóa hạn compute ở acceptedAt + 55 giây và hạn thực thi ở acceptedAt + 60 giây. Worker đóng compute và hủy transport đã đăng ký, ưu tiên candidate đã submit, sau đó chọn candidate đã xác minh tốt nhất với kết quả PARTIAL. Nếu pool rỗng, worker có thể chạy fallback xác định trong phần thời gian còn lại và đi qua bước xác minh khi publish. [Run service](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningRunService.java) · [Worker](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorker.java)

- Smoke C01 xác nhận E3/E4 dùng cùng policy đã chuẩn hóa, với overlap Planner/Critic lần lượt **0 ns** và **1.947.300 ns**. Mỗi lượt E3/E4 có sáu HTTP request. Trace `transport_span` dùng chung một `invocation_id` cho các lượt Supervisor trong cùng nhánh. Ledger matched cần ID riêng cho mỗi dispatch và giữ ID nhánh để liên kết delegation. Artifacts của lượt này ở `.tmp/evidence/w11/p42-comparative-offline/app_test`. [Test Report](test-plan-report.md#phase-42--matched-budget-audit-và-c12).

Cả cap chung và reservation cho provider còn **NOT VERIFIED**. Xem [OPEN ADR](minor-adr.md#phase-42--matched-budget) và [thiết kế đề xuất](detail-design.md#phase-42--thiết-kế-đề-xuất-cho-matched-budget).

## Phase 4.1 · Comparative harness offline

- [Hồi quy CI của `d60b8f6`](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52257511867/job/161603095176) ghi `W11ComparativeTest > initializationError` với `NullPointerException` khi thiếu `W11_DIR`. Bản sửa áp dụng điều kiện môi trường cấp lớp giống `W11Phase2Test`. Xem [lệnh tái kiểm và kết quả](test-plan-report.md#w11-phase-41-ci-fix) và [các lượt chạy backend-ci](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/workflows/backend-ci.yml).
- [Fixture C01–C06, C12 và Replan25](t06-t07/comparative-fixtures.json) khóa deadline, importance, thứ tự task, capacity, khoảng bận, kỳ vọng oracle và trạng thái ban đầu. C05 giữ pin khi Replan. Replan25 giữ history đã check-in, pin và 60 phút reservation tuần khác. C12 Generate dùng 10 môn, 25 task và lịch bận định kỳ.
- [Manifest](t06-t07/comparative-manifest.json) đăng ký 240 ô duy nhất cho một nhóm provider/model sẽ chọn, theo seed 19377 và ba lượt mỗi block. C12 giữ 12 ô PERF-01 và 18 ô experimental theo R01. Toàn bộ ô benchmark có trạng thái **NOT RUN**.
- [Run ledger](t06-t07/run-ledger.json) gắn probe với run ID, draft revision ID và các run dựng baseline trong schema của từng lượt. Ledger giữ riêng requested strategy, actual strategy, requested/actual budget và execution outcome. C01–E3/E4 cùng ghi actual strategy MULTI_AGENT và outcome SUCCESS. E3/E4 là cấu hình thực thi của harness.
- [Oracle và snapshot](t06-t07/witnesses.json) lưu input chuẩn hóa, policy đã đóng băng và draft đối soát qua API/DB. Hai lượt smoke khớp 50 SHA-256, gồm fixture, manifest, snapshot, policy, oracle có run/revision ID và hình dạng allocation. Snapshot bỏ định danh tenant và ngày chạy tuyệt đối khi so sánh, giữ thứ tự task và thời gian tương đối trong tuần. Đối chiếu policy bỏ timestamp tuyệt đối và fingerprint cổng loopback cấp động. Worker kiểm policy đầy đủ khi thực thi. [Replay và mã nguồn](t06-t07/reproducibility.json) · [SHA-256](t06-t07/SHA256SUMS)
- [Transport spans](t06-t07/overlap.json) gắn với đúng run và cặp Planner repair/Critic của lượt Supervisor thứ hai. Cả E3 và E4 dùng điểm chờ scripted giống nhau để quan sát lịch thực thi. Kết quả mô tả overlap trong kịch bản này. [Danh sách kiểm tra](t06-t07/checks.csv)

## Phase 3.3 · T05 NFR measurement

- Lượt ghi nhận `t05-03`. [Môi trường và hash mã](t05/environment.json) · [Chrome và Flyway](t05/browser.json) · [Manifest](t05/manifest.json) · [Fixture](t05/fixture.json)
- Raw capture lưu browser timestamp của từng click và frame, receipt, ledger, queue, terminal, revision và oracle. [Check-in](t05/check-in-raw.json) · [Generate](t05/generate-raw.json) · [Tổng hợp](t05/summary.json)
- Bản local `.tmp/evidence/w11/t05-03/` có thêm hai screenshot và `SHA256SUMS`. Đã xác minh 9/9 digest tại nguồn và đối chiếu 7/7 bản JSON đưa vào repo. Quét JSON theo marker authorization, bearer, password, idempotency-key, JWT, cookie không có match.
- Lượt thiết lập lỗi được giữ tại `.tmp/evidence/w11/t05-01/`, `.tmp/evidence/w11/t05-02/` và log runner bên dưới `.tmp/w11-t05-build/`. Log unit tại `.tmp/evidence/w11/t05-unit-02/node-test.log`. Log FE tại `.tmp/evidence/w11/t05-fe-01/`. [Lệnh và kết quả](test-plan-report.md#phase-33--t05-nfr-measurement)

[Chỉ mục](../W11-e2e-evaluation.md) · [Roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) · [Artifact của Phase 1](test-plan-report.md)

Các SHA ghi rõ mốc tài liệu khi thiếu SHA chạy. Kiểm kê từ note trong Git, chưa chứng minh tương đương dữ liệu, môi trường và source ở W11. Không tìm thấy xác nhận owner cho toàn bộ từng gate trong các nguồn này.

| Gate | Bằng chứng lịch sử | Khoảng trống và kết luận |
|---|---|---|
| A | Auth sửa tại `5e73232`. Mốc index [W1](../W1-student-profile.md) `b288763`, [W2](../W2-availability.md) `2f76fef`, [W3](../W3-courses.md) `6f74a36`, [W4](../W4-tasks/test-plan-report.md) `74be5b2`. W4 từng kiểm task, browser f1c8e9a3 và MySQL 8.0.45, 142 backend gồm một upgrade skip đã chạy riêng. | W0 thiếu đối chiếu runtime hiện hành. W1/W2 chờ acceptance trong note, W4 có thay đổi sau gate và lượt thiếu MySQL. Chưa tái kiểm owner scoping xuyên W0–4. **NOT VERIFIED**. |
| B v2 | [W6](../W6-generation/acceptance-criteria.md) và [W6.5](../W6.5-initial-evaluation.md), preflight `5b9d8b4`, index `56e968f`. OpenAI-compatible trên một fixture, Single Agent 3/3, pilot Planner cap 6 và các cohort 10 lượt. | [F01](../W6.5-initial-evaluation/test-plan-report.md#f01) thiếu live matrix, topology Critic và browser. Chưa có tương đương policy, cả hai họ provider, full E2E và acceptance. **NOT VERIFIED**. |
| C | Mốc index [W7](../W7-manual-edit.md) và [W8](../W8-progress.md) `539bf8c` về sửa phiên, pin và actual. [W9](../W9-replan/test-plan-report.md) `dc684b1` có V14→15 trên MySQL 8.4.13, dữ liệu hai run cùng lane. [W10](../W10-explanation.md) `393a65a` có 781/794 backend, 219 lượt đọc chuẩn và 130 cặp lịch sử. | W9 chưa quan sát EMPTY_DRAFT qua luồng thường. E12 là Generate. W10 chờ review cuối, M10 NOT VERIFIED, T11 COMPLETED_WITH_LIMITATIONS với một người nội bộ, một độc lập, chưa chạy bộ B. **NOT VERIFIED**. |

[13 skip ở W10](../W10-explanation/test-plan-report.md) gồm 6 ca provider (MultiAgentNativeCanary 1, PlanningNativeToolCanary 3, PlanningProviderCorpus 1, PlanningProvider 1), 6 upgrade W4–9 cần schema trống và W9LegacyReplay cần opt-in riêng. Chúng nằm ngoài lượt chạy Phase 1, không cộng vào kết quả XML hiện tại.

## Phase 2

[Report và lệnh tái hiện](test-plan-report.md#phase-2). Trong `.tmp/evidence/w11/<run>/`, `environment.json` và `environment.sha256` khóa tree, hash nguồn, suite và môi trường. Mỗi schema có XML JUnit, CSV theo test và log Gradle. Dữ liệu cục bộ không đưa lên Git.

- `p2-run/app_test/*-candidate.json` ghi run, các phiên và verdict độc lập. `*-draft.json` thêm revision. Row dùng phút tính từ 00:00 thứ Hai của tuần được chọn và alias task 1. Oracle tính lại vector từ đầu vào, không dùng lịch production làm đáp án.
- `edge-*-terminal.json` ghi run, ms đăng ký, ms thử kết thúc, kết quả đăng ký, terminal. `E15-veto.json` giữ mutation overlap. `E13-*/`, `E14-*/`, `E15/`, `E16/`, `E29*/` có trace JSONL. `*-export.json` chỉ lưu kết quả đã lọc. Payload và tool history được kiểm trong bộ nhớ, không lưu prompt thô.
- `E23-progress.json`, `E24-progress.json` lần lượt có actual, số check-in, remaining. `E25-replan-*`, `E26-replan-*` đối chiếu phiên bắt buộc giữ, `D06-next-*` và `D06-current-*` đối chiếu hai tuần. Các assertion âm như E28 nằm trong mã test, kết quả trong XML và CSV.
- `p2-replay` là reproducer độc lập E11. `p2-upgrade/app_test/xml/` ghi migration riêng. Không dùng XML hồi quy cũ để tăng số draft đã đối chiếu bằng oracle W11.

## W11-F04

Đối chiếu bằng chứng offline đã lưu tại `.tmp/evidence/w11/p2-final/app_test/` và `.tmp/evidence/w11/f03-01/app_test/` với [W11Phase2FaultTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W11Phase2FaultTest.java). Trong cả hai lượt, `results.csv` và `xml/TEST-com.uit.se.doan2.edumate.W11Phase2FaultTest.xml` ghi kết quả của hai test riêng.

| Phạm vi | Kết quả | Bằng chứng |
|---|---|---|
| WORKFLOW candidate validation | **PASS** | Invocation `workflow("E15")` đưa hai phiên chồng giờ vào transport có kịch bản. Oracle độc lập phát hiện rule 007. Trace `E15/*.jsonl` ghi `BREAK_OR_OVERLAP` và `rejected_by_validator`. `E15-export.json` ghi `SUCCESS`, 2 calls, 1 repair, 1 verified candidate. |
| Final publication veto | **PASS** | `e15PublicationVeto()` đưa candidate lỗi trực tiếp vào `worker.publish`. `E15-veto.json` ghi mutation, rule 007 và `PLAN_INVALID`. Test kiểm thêm run `STALE` và 0 revision. |
| Integrated Review ACCEPT → invalid candidate → validator veto | **PARTIALLY VERIFIED** | Hai test xác nhận từng điểm veto. Đầu ra Review ACCEPT được mô phỏng bằng candidate lỗi đưa thẳng vào writer. Bước Review ACCEPT thực tế là **NOT RUN**. |

[Quyết định chấp nhận giới hạn](minor-adr.md) · [Test Report](test-plan-report.md#w11-f04)

## Phase 2 · Final verification

[Suite, lệnh và findings](test-plan-report.md#phase-2--final-verification-sau-f01f04). Root cục bộ `.tmp/evidence/w11/`. Prefix run `p2-finalverify-20261228-a`. Source `597fd22d982e80a30dc42aa80ad6ccd15e6f77e9`, policy tree `c387320f24ffa547b131aa7e60a17760af7f1378`.

| Vị trí theo hậu tố run | Bằng chứng đối soát |
|---|---|
| `-phase1/{app_test,edumate_test}/` | `results.csv` khớp từng dòng XML JUnit theo suite, tên test và kết quả. 35 cặp dữ liệu khớp SHA-256, kể cả sidecar. 11 draft khớp byte. SHA-256 `manifest.json` là `ed5c1e10aab76b9e274c093d70581f1eb85778674b975a10e439161f2ca381f5`. E3/E4 trong script quan sát overlap lần lượt 0 và 1.588.600 ns. |
| `-phase2/app_test/` | 30 bộ `*-candidate.json`, `*-draft.json` và `*-oracle-input.json`, gồm bộ `E28-caller` bổ sung từ F02. Candidate và draft cùng run, vector khớp input oracle, 0 rule bị vi phạm trong mẫu. E28 dựa vào assertion trong code và invocation `e28()` ở XML/CSV. |
| `-phase2/app_test/edge-*-terminal.json` | Sáu artifact deadline khớp thời điểm đăng ký, publish và termination. XML/CSV ghi đủ sáu invocation PASS, bao gồm assertion API và kiểm publish lại. |
| `-phase2/app_test/E15*` | JSONL có `BREAK_OR_OVERLAP` và `rejected_by_validator`. Export ghi 2 calls, 1 repair, 1 candidate hợp lệ. Veto artifact ghi oracle 007 và `PLAN_INVALID`. Hai test PASS trong XML/CSV, Review ACCEPT thực tế cùng luồng **NOT RUN**. Quét marker ở XML, log, JSONL và export không có match. |
| `-regression/app_test/` | 34 XML khớp CSV theo từng invocation. XML của `ArchivePreparationIntegrationTest` ghi `Status expected:<409> but was:<404>` và response `RESOURCE_NOT_FOUND`. Oracle 18/18. |
| `-static/` | `static.log`, `build/reports/{checkstyle,pmd}/{main,test}.xml`, log và exit code của hai lệnh diff. |

Ba file `environment.json` đều khớp sidecar SHA-256 và cùng 334 hash source trên đĩa. `-static/reconcile.ps1` đối chiếu XML/CSV, hash nguồn và artifact. Kết quả lưu ở `-static/reconcile.log`. Manifest `-static/artifact-hashes.sha256` có 439 file, kiểm lại toàn bộ digest **PASS**, SHA-256 `48c6f8d4ec2928a84908bce17183f7d0585258b6a4f9c2cb9a78ed1cfeef3928`. Ba log MySQL trong `.tmp/w11-<run>/server.log` đều ghi `Shutdown complete`. Artifact thô nằm trong thư mục evidence cục bộ.

## Phase 2 · Re-review R01–R04

Base `43f1be8`. [Lệnh và kết quả](test-plan-report.md#phase-2--re-review-r01r04) · [AC](acceptance-criteria.md#phase-2--re-review-r01r04). Các mục ở trên lưu bằng chứng trước sửa.

| Finding | Thay đổi |
|---|---|
| R01 | [ArchivePreparationIntegrationTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/ArchivePreparationIntegrationTest.java#L723) kiểm HTTP 404 `RESOURCE_NOT_FOUND` cho Apply khi caller không sở hữu cặp plan/revision, theo [W11-P2-02 B](minor-adr.md). Các assertion tiếp theo vẫn kiểm archive-impact, chuẩn bị draft, lỗi precondition và archive-and-apply thành công với `archivedAt`. |
| R02 | [PlanningWorkerRaceIntegrationTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java) xuống dòng tại cả 10 lời gọi constructor trong report cũ, giữ nguyên đối số. |
| R03 | [Ca đối chiếu định danh sau Replan](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java#L785) dùng cùng một phép kiểm thành viên cho `SHIFT` và `RETASK`. Giữ nguyên bốn giá trị tham số và mọi assertion. |
| R04 | [W11Phase2Test](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W11Phase2Test.java#L33) dùng `ESTIMATED_MINUTES` cho cả bốn payload và tham số test E19. |

Đối chiếu diff với `43f1be8` xác nhận mã production, cấu hình static, build và runner không đổi. Số lời gọi assertion trong ba lớp tương ứng giữ nguyên 69, 286 và 77. Checkstyle và PMD trên main/test đạt với 0 vi phạm trong bốn XML ở `.tmp/evidence/w11/p2rrb-static/build/reports/`.

- `.tmp/evidence/w11/p2rrb-phase2/app_test/` lưu XML, CSV, log và 30 bộ candidate/draft/oracle input. XML ghi E28, sáu invocation deadline và hai phép thử veto E15 đều PASS.
- `.tmp/evidence/w11/p2rrb-reg/app_test/xml/TEST-com.uit.se.doan2.edumate.ArchivePreparationIntegrationTest.xml` ghi 5 test, 0 failure, 0 error và 0 skip, gồm `httpArchiveWorkflowRequiresAuthenticationAndUsesWireContract()`. Có 429 lượt trong `results.csv`, tất cả PASS.
- `.tmp/evidence/w11/p2rrb-static/reconcile.log` ghi kết quả đối soát 334 hash nguồn mỗi suite, toàn bộ invocation trong XML/CSV, hash ba lớp test của lượt static và bốn XML static. Hai file `environment.json` khớp sidecar SHA-256. Cả hai MySQL test có `Shutdown complete` trong log riêng dưới `.tmp/w11-p2rrb-{phase2,reg}/`.

## Phase 3.1 · T04 Browser E2E

[Kịch bản và kết quả](test-plan-report.md#phase-31--t04-browser-e2e). Thư mục evidence cục bộ `.tmp/evidence/w11/t04-19/` giữ các tệp sau.

| Tệp | Đối chiếu |
|---|---|
| `environment.json`, `browser.json`, `SHA256SUMS` | Base, hash harness và JAR, Chrome, viewport, múi giờ, migration/checksum và toàn vẹn artifact. |
| `01-profile.png` đến `14-discarded.png` | Màn hình theo hành trình, gồm modal tiến trình, lý do xếp lịch, xác nhận Apply, diff, lịch tải lại, pin xung đột và kết quả bỏ draft. |
| `api.json`, `browser-writes.json` | Đường dẫn, HTTP status, input version, payload nghiệp vụ tổng hợp đã chọn và thứ tự lệnh ghi. Hai POST Apply đều có xác nhận. |
| `mysql.json`, `oracle.json` | Mười sáu checkpoint. Hàng revision, hai pointer, allocation, progress, catalog và facts lưu. Oracle tính lại demand, protected và các mệnh đề factual E30 từ fixture, snapshot và giờ phiên. |
| `report.json` | Trạng thái 15 bước chức năng và giải thích theo revision. |

Evidence loại khỏi capture body xác thực, header xác thực, cookie, mật khẩu và metadata định danh request. Các ID plan, revision và session là ID do MySQL cô lập cấp cho fixture. File DB, log server và môi trường bí mật thuộc scratch runtime, không dùng trong handoff. Artifacts đã lọc lưu local theo quy ước của repo.

## Phase 3.1 · Evidence re-review UI

Lượt `t04-p31-01` lưu tại `.tmp/evidence/w11/t04-p31-01/`. `environment.json` ghi base `3e595bc`, hash file FE thay đổi, harness và JAR. JAR cùng SHA-256 với T04 trước đó. Cây BE tại `52f822c` và `3e595bc` giống nhau.

| Finding | Capture và assertion |
|---|---|
| P3-F01 | `02-week-grid-no-active.png`, `02-week-grid-next.png`, `12-reloaded-calendar.png`, `15-other-owner-calendar.png`. `oracle.json` ghi tên và giờ các khối đã qua assertion visible sau khi cuộn vào vùng lưới. `api.json` có GET lịch bận trả 200 và danh sách rỗng cho owner thứ hai. `mysql.json` ghi hai khung lặp và một khung ngày 31/12 đã lưu qua Availability. |
| P3-F02, P3-F03 | `10-diff.png`, `10-replan.png`, `12-reloaded-planner.png`. `oracle.json` ghi 230 phút tổng phiên, 170 phút nhu cầu còn lại và 25 phút thực tế. `mysql.json` và `api.json` đối chiếu phiên được giữ, revision và ledger. |
| P3-F05 | `06-generate-apply-confirm.png`, `12-replan-apply-confirm.png`, `12-reloaded-planner.png`. `browser-writes.json` và các mốc trước xác nhận trong `mysql.json` đối chiếu đúng hai POST Apply sau xác nhận. |

`report.json` lưu kết quả từng bước. `SHA256SUMS` kiểm toàn vẹn capture. FE logs nằm tại `.tmp/evidence/w11/p31-fe-02/`. [Test Report re-review](test-plan-report.md#phase-31--re-review-ui)

## Phase 3.2 · E30 Explanation Verification

[Lệnh và kết quả](test-plan-report.md#phase-32--e30-explanation-verification) · [AC07](acceptance-criteria.md#phase-32--e30-explanation-verification).

**Nguồn tái sử dụng.** Giữ danh sách 4 mẫu và 5 lượt đọc đã khai báo trong `environment.json` của T04. Đối chiếu 36/36 digest của `t04-19` và 39/39 của `t04-p31-01` dưới `.tmp/evidence/w11/`. Lượt sau ghi HEAD `3e595bc` kèm các thay đổi lúc chạy. Cả 9 đường dẫn được ghi hash trong `harness` và `changedFe` khớp file tại checkout và blob `aeda131`. Danh sách bao phủ toàn bộ diff FE và scripts giữa HEAD lúc chạy và base yêu cầu. Cây BE giống nhau tại `52f822c`, `3e595bc` và `aeda131`. Hai lượt dùng cùng JAR, SHA-256 `09551ee7aff550634401120723af9c2a3336947d74ea1ef605d5e89a4ec01913`. Payload E30 đầy đủ và các hàng allocation/facts liên quan giống nhau ở hai lượt. Version request khác một đơn vị vì fixture sau có thêm lịch bận. Tương đương được xác nhận cho 4 mẫu E30, 5 phản hồi và ngữ nghĩa sau đổi đơn vị.

**Nguồn kiểm độc lập.** Chỉ số `api[n]` dưới đây bắt đầu từ 0 trong `t04-p31-01/api.json`. Dùng POST task `api[7]` để lấy hạn của task 1 là **30/12 18:00** giờ địa phương. Dùng GET profile `api[1]`, PATCH profile `api[34]` và checkpoint MySQL để đối chứng buổi ưu tiên tại quyết định gốc. Dùng GET revision, allocation MySQL và PATCH phiên `api[22]`, `api[26]` để kiểm định danh, nguồn, khoảng giờ và pin. Đây là các trường đầu vào liên quan của snapshot được đối chiếu từ capture. T04 thiếu bản dump nguyên trạng của `PlanningEngine.Snapshot`. Đường ghi facts của Generate, manual và Replan lần lượt dùng các trường tại thời điểm công bố. [Generate](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorkerTransactions.java#L390) · [Manual](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ManualRevisionPublisher.java#L129) · [Replan](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanIdentity.java#L151)

| Mẫu · plan 1, task 1 | Allocation và căn cứ lưu | Mệnh đề kiểm độc lập | Capture UI |
|---|---|---|---|
| G1 · R1/S1 · `api[15]` | A1, gốc R1, `GENERATE/RULE_BASED`, `05-generate` | Lịch ghi 28/12 07:00–08:00, dài 60 phút. Hạn trừ 08:00 là 3480 phút. 07:00 thuộc buổi sáng theo profile MORNING khi sinh. | `06-generated-explanation-0.png` · 2 ngày 10 giờ |
| G2 · R1/S2 · `api[16,42]` | A2, gốc R1, `GENERATE/RULE_BASED`, `05-generate` và `06-generate-apply` | Lịch ghi 28/12 08:15–09:15, dài 60 phút. Hạn trừ 09:15 là 3405 phút. 08:15 thuộc buổi sáng theo profile MORNING khi sinh. Hai payload giống nhau sau chỉnh tay và sau khi hồ sơ chuyển AFTERNOON. | `06-generated-explanation-1.png` · 2 ngày 8 giờ 45 phút. Lượt lịch sử là GET trực tiếp. |
| M · R3/S2 · `api[43]` | A12, gốc R2/A8, `MANUAL_RESCHEDULE/MANUAL`, `07-manual-active` → `08-pinned` → `10-replan` | Cùng S2 chuyển sang 29/12 08:15–09:15, muộn hơn 1440 phút, cùng task. Pin tạo R3 và giữ facts của R2. Hạn trừ giờ kết thúc mới là 1965 phút. 08:15 khớp MORNING tại lần chỉnh giờ. Kiểm được facts trước và sau đổi preference, văn bản R3 được đọc sau đổi preference. | `11-manual-explanation.png` · 1 ngày 8 giờ 45 phút |
| R · R4/S5 · `api[44]` | A14, gốc R4, `REPLAN/RULE_BASED`, `10-replan` | Phiên mới có trong `diff.added`, ngày 28/12 12:00–13:00, dài 60 phút. Hạn trừ 13:00 là 3180 phút. 12:00 thuộc buổi chiều theo profile AFTERNOON khi Replan. | `11-replan-explanation.png` · 2 ngày 5 giờ |

Mọi giờ ở bảng dùng `Asia/Ho_Chi_Minh`. Mỗi response có đúng hai factor `DEADLINE_DISTANCE` và `PREFERRED_START`. So khớp giá trị, thứ tự, nguồn và revision với facts schema 1. Response không có trường phiên bản template riêng. Dùng blob `c6987b2144124966f2844304b686304794deb473` để định danh câu mặc định cho G1/G2/R và nhánh `MANUAL_RESCHEDULE` cho M. [ExplanationRenderer](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ExplanationRenderer.java#L74)

| Mẫu | Nguyên văn API | Nguyên văn hiển thị sau formatting |
|---|---|---|
| G1 | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 3480 phút. Giờ bắt đầu nằm trong buổi sáng bạn ưu tiên. | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 2 ngày 10 giờ. Giờ bắt đầu nằm trong buổi sáng bạn ưu tiên. |
| G2 | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 3405 phút. Giờ bắt đầu nằm trong buổi sáng bạn ưu tiên. | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 2 ngày 8 giờ 45 phút. Giờ bắt đầu nằm trong buổi sáng bạn ưu tiên. |
| M | Bạn đã đổi giờ học của phiên này. Theo thông tin được ghi trong lịch đã lưu, phiên học kết thúc trước hạn nộp 1965 phút, giờ bắt đầu nằm trong buổi sáng bạn ưu tiên. | Bạn đã đổi giờ học của phiên này. Theo thông tin được ghi trong lịch đã lưu, phiên học kết thúc trước hạn nộp 1 ngày 8 giờ 45 phút, giờ bắt đầu nằm trong buổi sáng bạn ưu tiên. |
| R | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 3180 phút. Giờ bắt đầu nằm trong buổi chiều bạn ưu tiên. | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 2 ngày 5 giờ. Giờ bắt đầu nằm trong buổi chiều bạn ưu tiên. |

Đã chép trực tiếp từ bốn ảnh modal. Lượt T04 cũng kiểm `innerText` quy ngược về API ngay trước khi chụp. Đối chiếu lần này quy ngược các đơn vị từ bản chép và so nguyên văn. Tệp `verification.json` tại `.tmp/evidence/w11/p32-e30-01/` lưu từng response index, allocation, facts, văn bản và phép đếm. SHA-256 `2fcff8a64fd42b8a0259a7d6db829fd59f54aee0672f8b7808559aab7f1a91e4`. [Luồng hiển thị](../../../../FE/src/components/domain/AiExplanationPanel.vue) · [Phép kiểm DOM của T04](../../../../FE/scripts/w11-browser.cjs#L308)

### Đối chiếu W10 T11

- G1, G2 và R gần nhóm 01/03/05–07 ở cấu trúc thời lượng và khoảng tới hạn. W10 có 14265 hoặc 14340 phút và không có câu buổi ưu tiên. M gần 02 ở cấu trúc hai câu, nhưng W10 là đổi nhiệm vụ, 9810 phút và buổi tối. Mẫu legacy 04 có 120 phút. Mẫu 08–10 thuộc tóm tắt tuần. So nguyên văn của phiếu A và mapping cho thấy **0/4 API**, **0/4 UI** tương đương. Các facts, định danh revision và ngữ cảnh hiển thị cũng khác. [Phiếu A](../W10-explanation/t11/phieu-doc-mu.md) · [Mapping](../W10-explanation/t11/mapping-rieng.md)
- Nội bộ và độc lập đều ghi nhận khó đọc số phút lớn ở mẫu W10 01–02. Có điểm rõ 5/5 đi cùng diễn giải chưa nêu được deadline ở mẫu 01 của người nội bộ. Người độc lập chấm rõ 2/5 ở mẫu 01 và hỏi thời lượng ở mẫu 02. Ở W11, ảnh xác nhận đã đổi đơn vị. Ảnh không cho biết người đọc hiểu đúng deadline hay hiểu rằng buổi ưu tiên thuộc revision đã lưu. Dùng nhận xét W10 để nhận diện điều cần kiểm, giữ số điểm tại nguồn. [Phiếu gốc và kết quả đã tổng hợp](../W10-explanation/t11/ket-qua.md#phiếu-gốc-và-bản-chép) · [Rubric M11](../../dev-plan/W10-explanation/test-plan-report.md)
- Với từng tiêu chí EXPL-01, bằng chứng người đọc **tương đương / thiếu / mâu thuẫn trên mẫu tương đương** là **0 / 4 / 0** cho API và **0 / 4 / 0** cho UI, ở mỗi nhóm nội bộ và độc lập. Hai nhóm không gộp thành hai đánh giá độc lập. W10 ở nhóm phiên có điểm đủ 3/7 mỗi người. Không điền điểm thiếu, không suy từ hữu ích sang tự nhiên hoặc từ điểm rõ sang diễn giải đúng. M10 vẫn **NOT VERIFIED** theo chế độ chỉ báo cáo. T11 vẫn **COMPLETED_WITH_LIMITATIONS**, một nội bộ, một độc lập và bộ B chưa chạy. [Giới hạn W10](../W10-explanation/t11/ket-qua.md#giới-hạn)

## Phase 3.4 · T08 Offline Fallback Demo

Lượt đăng ký `t08-06`, base `e0c02ed`, route `/planner?week=2026-12-28`, Chrome headless 1366×1000, múi giờ Asia/Ho_Chi_Minh. Mã ứng dụng từ base được duyệt, backend JAR build offline có cùng SHA-256 với JAR T05. Vite, Spring Boot, MySQL 8.4 và HTTP stub chạy trên loopback. Schema mới chạy Flyway. Fixture chỉ dùng dữ liệu mô phỏng. [Môi trường](t08/environment.json) · [Browser và migration](t08/browser.json) · [Fixture](t08/fixture.json)

| Mốc | Quan sát | Capture |
|---|---|---|
| Generate R1 | Run 1 nhận 429, 0 verified candidate. Terminal `SUCCEEDED / FALLBACK / PROVIDER_FAILED`. Summary và các phiên ghi `RULE_BASED`. UI mở Draft R1 cùng cảnh báo dự phòng. | [Tiến trình](t08/01-fallback-draft-progress.png) · [Draft](t08/01-fallback-draft.png) · [Cảnh báo](t08/02-fallback-warning.png) · [429](t08/provider.jsonl) |
| Oracle W5 | 4 phiên, 195 phút, 0 phút thiếu cho task mô phỏng. Các phiên đạt ràng buộc thời gian, nghỉ, ngủ, lịch bận, trần ngày và deadline. Oracle dùng fixture và response, còn checkpoint đọc trực tiếp MySQL. | [Oracle](t08/oracle.json) · [MySQL](t08/mysql.json) · [API](t08/api.json) |
| Xác nhận và reload | Trước click xác nhận, Active rỗng, Draft R1. Một POST Apply, sau đó Active R1, Draft rỗng. Revision và lịch hiển thị khớp sau reload. | [Hộp thoại](t08/03-applied-confirm.png) · [Sau Apply](t08/03-applied.png) · [Reload](t08/04-reload.png) · [Browser writes](t08/browser-writes.json) |
| Replan lỗi | Run 2 nhận 429 với 0 verified candidate. W5 trả 0 allocation và các violation `DEADLINE`, `DURATION_OR_ALIGNMENT`, `DAY_OR_WEEK`. Terminal `FAILED / PLAN_INVALID`, revision ID rỗng. Sau reload, DB giữ nguyên một revision, bốn allocation và Active R1. | [Lỗi UI](t08/05-invalid-fallback.png) · [Active sau reload](t08/06-after-invalid-reload.png) · [Engine](t08/invalid-engine.json) · [Terminal API và DB](t08/terminal.json) |
| Kết thúc | 4/4 nhóm đạt, runner exit 0. Fixture có 0 tiến trình và cổng còn mở. | [Report](t08/report.json) · [Terminal outcome](t08/terminal-outcome.txt) · [Cleanup](t08/cleanup.json) |

Giữ capture gốc và digest của runner trong `.tmp/evidence/w11/t08-06/`. [Digest của bản đăng ký trong Git](t08/SHA256SUMS) · [Lệnh và lịch sử các lượt](test-plan-report.md#phase-34--t08-offline-fallback-demo)
