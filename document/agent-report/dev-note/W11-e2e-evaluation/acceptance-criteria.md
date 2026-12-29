# Acceptance Criteria

## Bàn giao

[Regression sau Final Acceptance](test-plan-report.md#bàn-giao) bổ sung kết quả cho backend tại `8b4c10f`. [W11-H01](evidence.md#w11-h01--thứ-tự-kết-thúc-http) thay đổi đồng bộ fixture, giữ nguyên các assertion và cây production. Kết quả lặp trên transport giả lập không xác nhận năng lực provider thật.

- **AC08** đã có full regression mặc định cho backend sau thay đổi kể từ Phase 5.2. Giữ **NOT VERIFIED** cho toàn bộ điều kiện do chưa tái xác nhận tương đương các đường live và E2E qua provider, trace và retry đã thay đổi. FE dùng lại bằng chứng cùng source.
- **AC06 và AC07 FAIL**. L03 và USAB-02 vẫn vi phạm. Không thay đổi ma trận FR/BR/NFR hoặc kết luận Gate A–D từ kết quả bộ test cục bộ.

## Final Acceptance

Ngày 29/12/2026, owner duyệt Phase 5.3.5 tại `1c43f2f`. Phạm vi đối chiếu gồm [19 MUST và 5 SHOULD](../../dev-plan/W11-e2e-evaluation/requirements.md), [quy định FR, BR và NFR](../../../approved-application-docs/requirements_analysis.md), [AC01–08 và R01](../../dev-plan/W11-e2e-evaluation/acceptance-criteria.md). PASS chỉ áp dụng cho điều kiện và mẫu ghi trên dòng. NOT VERIFIED giữ nguyên khi bằng chứng chỉ bao phủ một phần. Các kết luận từ mục Phase 5.3.5 trở đi là lịch sử từng pha.

### Gate

| Gate | Kết luận | Đối chiếu [roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md) và [kiểm kê ban đầu](evidence.md) |
|---|---|---|
| A | NOT VERIFIED | W1–4 có hành trình thật [T04], E28 và [T09] ca 12–13 chặn đọc/ghi chéo owner. Chưa có đối chiếu đầy đủ runtime W0 và owner scoping cho từng module W1–4 trên cùng baseline. |
| B v2.0 | NOT VERIFIED | [E] E15–20/28, [T08], [T09] ca 07–08 xác nhận veto, stale, Apply riêng, cách ly, fallback và provenance trên mẫu. [Product] có bốn strategy, E3 là đối chứng tuần tự, 106 delegation live, overlap HTTP E3 0/24 và E4 5/24, 7/7 rescue khi chạm STEP_LIMIT. [T06] L03 **FAIL**. [Ma trận capability T3](../../dev-plan/W6.5-initial-evaluation/test-plan-report.md#t3--ma-trận-live) còn thiếu luồng feedback Critic tới Planner repair, quyền thực thi sau hủy, privacy, chứng cứ deadline đầy đủ và regression/E2E tương đương. Áp dụng [AC05 W6.5](../../dev-plan/W6.5-initial-evaluation/acceptance-criteria.md) cho các ô thiếu. L03 đo phục hồi tức thì riêng của W11. |
| C | NOT VERIFIED | [T04], [T09], [W8], [W9] xác nhận sửa, ghim, ledger, Replan và Apply. E12 chỉ là Generate, chưa chứng minh EMPTY_DRAFT qua Replan thông thường. [E30] chưa đóng đánh giá người đọc W10. |
| D | **FAIL** | USAB-02 vi phạm yêu cầu bắt buộc nên AC07 FAIL ngay cả khi owner giữ hành vi hiện tại. A–C, một số MUST và NFR còn thiếu bằng chứng. Trạng thái NOT VERIFIED ở các báo cáo trước ghi nhận thời điểm trước nghiệm thu cuối. |

### MUST

| FR | Kỳ vọng | Kết quả | Quan sát và nguồn |
|---|---|---|---|
| FR-PROFILE-001 | Lưu và đọc hồ sơ cá nhân | PASS | [W1] kiểm POST, PATCH, đọc lại, biên và ownership. [T04] lưu profile qua UI. |
| FR-PROFILE-002 | Lưu tham số xếp lịch | PASS | [T04] buổi sáng, 60 phút/phiên, 180 phút/ngày. [E30] đổi sang chiều vẫn giữ snapshot cũ. |
| FR-SCHEDULE-001 | CRUD khung bận cố định | PASS | [W2] AC01/07 kiểm replay, version và MySQL. [T04] lưu cả lớp và ca làm. |
| FR-SCHEDULE-002 | Tính slot rảnh sau hợp khoảng | PASS | [T01] E02–03 khớp bitmap tuần, cho phép kết thúc đúng đầu busy. |
| FR-TASK-001 | Quản lý môn và giữ lịch sử | PASS | [T04] đọc lại TK11, [T09] kiểm archive và rollback, [W3] kiểm danh mục. |
| FR-TASK-002 | Quản lý task, effort, deadline và ưu tiên | PASS | [T04] 195 phút, hạn 30/12 18h. [W4], [T01] E08–09/19 kiểm thứ tự và sửa đầu vào. |
| FR-TASK-003 | Theo dõi remaining | PASS | [T04] 195 − 25 = 170. [T09] ca 09–10 không trừ reservation thành actual. |
| FR-PLAN-001 | Sinh lịch tuần | PASS | [T01] E01 đủ 120 phút, [T04] Run 1 tạo Draft 1, Active trống. |
| FR-PLAN-002 | Chia task lớn | PASS | [T01] E05 chia 360 thành 6 × 60 phút. |
| FR-PLAN-003 | Review, validation và repair | NOT VERIFIED | [E] E14 sửa sau một lượt. [F04] veto riêng PASS, chuỗi ACCEPT tích hợp PARTIALLY VERIFIED. |
| FR-PLAN-004 | Cảnh báo thiếu thời gian | PASS | [T01] E06 thiếu 180 phút, [P2] E12 draft rỗng báo thiếu 60 phút. |
| FR-PLAN-005 | Ghim và giữ giờ | PASS | [E] E26–27 giữ ID/task và giờ, xung đột không tạo revision. |
| FR-PLAN-006 | Bốn strategy trên cùng verifier | PASS | [Product] E0 deterministic, E1 workflow, E2 single, E4 multi có thực thi và oracle chung. Capability và matched xét riêng. |
| FR-MODIFY-001 | Sửa phiên và xác nhận xung đột | PASS | [T04] Active 2 giữ logical ID. [E] E21–22 kiểm fingerprint và audit. |
| FR-MODIFY-002 | Thêm và xóa thủ công | PASS | [E] E21–22 remove/add giữ remaining 60 phút. |
| FR-PROGRESS-001 | Hoàn thành chỉ ghi một lần | PASS | [E] E23–24 retry hai key vẫn một check-in, actual 60. |
| FR-PROGRESS-002 | Ghi partial và missed | PASS | [E] E23–24 hai check-in, actual 25, còn 95/120. |
| FR-REPLAN-001 | Đề xuất lại và Apply riêng | PASS | [T04] Run 2 diff +2/−2, giữ 2, Active 3 → 4 sau xác nhận và reload. |
| FR-EXPLAIN-001 | Nêu căn cứ theo phiên | PASS | [E30] 4/4 mẫu UI khớp facts, kể cả phiên sửa. Khả năng hiểu xét tại EXPL-01. |

### SHOULD

| FR | Kỳ vọng | Kết quả | Quan sát và nguồn |
|---|---|---|---|
| FR-SCHEDULE-003 | Ngoại lệ theo ngày độc lập lịch lặp | PASS | [W2] AC01/05 kiểm phạm vi ngày, tuần và recurrence. [T01] E02 hợp ONE_OFF với WEEKLY. |
| FR-TASK-004 | Phân loại vòng đời | PASS | [W4] AC04 kiểm thứ tự trạng thái tại biên deadline và overdue. |
| FR-PROGRESS-003 | Tổng kết tuần | PASS | [W8] AC5–6 giữ tổng D-09 sau archive, Apply, mất phản hồi và reload. |
| FR-REPLAN-002 | Gợi ý khi hai MISSED hoặc ONE_OFF tác động | PASS | [W9] AC05 kiểm gợi ý hai MISSED trên browser và tín hiệu ONE_OFF qua restart. |
| FR-EXPLAIN-002 | Tóm tắt tuần ≤100 từ | NOT VERIFIED | [W10] T07 bác summary quá dài, M05 đọc lại khớp 27/27, M06 kiểm căn cứ, [E30] loại summary khỏi mẫu. Thiếu đối chiếu độ dài trên bản hiển thị thật. Chưa ghi nhận owner duyệt hoãn, để mở. |

### Business rules

| BR | Kỳ vọng | Kết quả | Quan sát và nguồn |
|---|---|---|---|
| BR-PLAN-001 | Không đè lịch bận | PASS | [T01] E02–03 khớp khoảng 10–11h và biên tiếp giáp. |
| BR-PLAN-002 | Giới hạn ngày | PASS | [T01] E06 chỉ xếp 120/300 phút. |
| BR-PLAN-003 | Giới hạn phiên | PASS | [T01] E05/10 phiên 60 trong trần 180, dư 20 dưới sàn. |
| BR-PLAN-004 | Không vượt deadline | PASS | [T01] E04 kết thúc đúng 08:45, thiếu 45 phút. |
| BR-PLAN-005 | Chia task | PASS | [T01] E05 đủ 360 phút qua 6 phiên. |
| BR-PLAN-006 | Ưu tiên khi thiếu chỗ | PASS | [T01] E08–09 cùng hạn chọn 4,7 trên 2,0, khác hạn ưu tiên sớm hơn một phút. |
| BR-PLAN-007 | Khoảng nghỉ tối thiểu | PASS | [T01] E07 cả validator và oracle bác gap 10. |
| BR-PLAN-008 | Không tự dời quá khứ | PASS | [E] E25 lúc 09:25 giữ phiên đã qua và đang học. |
| BR-USER-001 | Cho phép sửa phiên | PASS | [T04] đổi ngày, giữ ID. [E] E21–22 đổi giờ. |
| BR-USER-002 | AI giữ tên và deadline | NOT VERIFIED | [E] E19 kiểm stale sau người dùng sửa, thiếu đối chiếu hai trường trước/sau AI trên toàn mẫu. |
| BR-USER-003 | Xác nhận ghi đè | PASS | [E] E21–22 thiếu xác nhận trả 409, token sai không tạo audit, đúng có audit. |
| BR-USER-004 | Giữ pin khi lập lại | PASS | [E] E26–27 giữ 10:30–11:30 qua Apply. |
| BR-USER-005 | Người học quyết định Apply | PASS | [T04] chỉ POST sau xác nhận, Discard giữ Active 4. |
| BR-PROGRESS-001 | Loại task hoàn tất | NOT VERIFIED | [P2] E11 không còn task hợp lệ trả 422. Chưa tách riêng task hoàn tất trong tập hỗn hợp từ kết quả này. |
| BR-PROGRESS-002 | Trừ đúng phần đã học | PASS | [T04] một credit 25, còn 170 qua Replan. |
| BR-PROGRESS-003 | Đưa phần bỏ lỡ vào Replan | NOT VERIFIED | [E] E24–25 giữ dư nợ, [W9] AC05 có tín hiệu. Chưa truy đủ phút MISSED tới phân bổ lại. |
| BR-PROGRESS-004 | Chỉ xếp lại từ hiện tại | PASS | [E] E25 giữ nguyên hai phiên bắt đầu trước 09:25. |

### NFR

| NFR | Kỳ vọng | Kết quả | Quan sát và nguồn |
|---|---|---|---|
| NFR-USAB-01 | Sinh viên tạo và duyệt dưới 5 phút | NOT VERIFIED | [T05] thiếu thời gian người thật. Không dùng thời gian automation thay thế. |
| NFR-USAB-02 | Lưới tuần phân biệt hoạt động bằng màu | **FAIL** | [UI] lớp và việc làm cùng màu busy dù đã hiển thị. W11-P3-01 B giữ hợp đồng hiện tại. |
| NFR-PERF-01 | R01 đủ 12 click đúng draft ≤60 s, backend 55/60 s | PASS | [Offline] và [Live] mỗi nhóm 12/12 E0/E1/E2/E4, live max 47.321 ms. E3 riêng 3/3 mỗi nhóm, 15 matched NOT RUN. Không suy rộng sang toàn bộ M4. |
| NFR-PERF-02 | Check-in dưới 500 ms | PASS | [T05] Chrome local 5 hoàn thành + 5 partial đều đạt, khớp receipt và ledger. |
| NFR-REL-01 | Không mất hoặc ghi trùng khi song song | NOT VERIFIED | [T04] reload và [T09] concurrency, rollback, restart PASS. Chưa xác nhận lại toàn bộ trên source cuối. |
| NFR-AI-01 | Không công bố sai, override có audit | NOT VERIFIED | [Product] mỗi nhóm 0/120 lịch sai, [E] E21–22 có audit. [F04] chưa đủ chuỗi tích hợp và chưa kiểm mọi attempt. |
| NFR-AI-02 | Chạy có giới hạn, rescue, fallback và loại kết quả muộn | NOT VERIFIED | [T08] 429 và veto đúng, [T06] 13–15 đóng kết nối 3/3. L03 04–06 FAIL riêng. Thiếu xác nhận trả permit và late acceptance toàn bộ [Product]. |
| NFR-EXPL-01 | 20–60 từ, đủ 5 tiêu chí, mọi mệnh đề có căn cứ | NOT VERIFIED | [E30] 4/4 UI đạt độ dài và căn cứ, 0/4 có phản hồi hữu ích tương đương. M10 NOT VERIFIED, T11 COMPLETED_WITH_LIMITATIONS. |
| NFR-PRIV-01 | Không lộ ID, PII, prompt hay phản hồi thô | NOT VERIFIED | [P2] E28–29 và marker trên kênh đã thu PASS. Thiếu capture provider/fault và marker Product. |
| NFR-MAINT-01 | Tách orchestration, strategy, provider và repository | PASS | [T09] rà dependency và truy vấn chỉ ở repository interface trên bản được kiểm. [Regression] static analysis PASS tại mốc đó. |

### AC01–AC08

| AC | Điều kiện | Kết quả | Đối chiếu |
|---|---|---|---|
| AC01 | Khóa manifest, replay DB sạch, đối soát mọi ô | NOT VERIFIED | [P2] hai schema, 35 cặp hash và 11 draft khớp. [Product] đủ ID và outcome mỗi nhóm, chưa có replay tương đương cho mọi workload. |
| AC02 | E01–30, tích hợp, mutation và draft mọi strategy | NOT VERIFIED | [T01], [E], [P2], [E30], [T09] có kết quả, oracle 18/18. [F04] còn thiếu mắt xích, [Product] thiếu 52/96 verdict first-pass AI live. |
| AC03 | Profile → Apply Replan → reload, protected và ledger | PASS | [T04] và [T08] 17/17, [T09] giữ dữ liệu và receipt. [Product] 45/45 protected trên 117 bộ live có số liệu, 45/45 offline. |
| AC04 | Cách ly owner, capture đủ kênh và query đúng tầng | NOT VERIFIED | [T09] ca 12–14 PASS và rà repository đạt. Thiếu kênh nêu ở PRIV-01. |
| AC05 | Fault đúng loại, deadline và demo offline | NOT VERIFIED | [E] E13–18, [T08] và [T09] restart đạt trong mẫu. [F04] còn một phần, [T06] L03 FAIL 0/3 phục hồi ngay, còn thiếu quan sát sau hủy. |
| AC06 | Parity, canary đạt capability, Product và matched | **FAIL** | [T06] Sol không đạt L03 trước T07. Ngoại lệ cho phép chạy. [Offline] parity và Product đạt, [Live] đủ 120 ô nhưng 3 JUnit FAIL. Matched NOT VERIFIED, Ollama NOT RUN. |
| AC07 | Đạt cả 10 NFR | **FAIL** | [UI] USAB-02 FAIL. Ba PASS và sáu NOT VERIFIED theo bảng NFR. Không dùng p95 bù lỗi. |
| AC08 | Truy vết cuối và hồi quy bản cuối | NOT VERIFIED | Ma trận đã lập. [Regression] full gate trên `599c1a2`, [đối chiếu thay đổi](test-plan-report.md#final-acceptance) chưa đủ chứng minh tương đương. |

### Nguồn đối chiếu

Các liên kết dẫn tới ca chạy, lệnh và artifact trong báo cáo từng pha. [Evidence W11](evidence.md) lưu mốc source, manifest và đường dẫn capture. [Quyết định và giới hạn](minor-adr.md#final-acceptance) áp dụng cho cả bốn gate.

[T01]: test-plan-report.md#t01--oracle-và-sản-phẩm
[E]: test-plan-report.md#phase-2
[F04]: test-plan-report.md#w11-f04
[P2]: #phase-2--final-verification-sau-f01f04
[T04]: test-plan-report.md#phase-31--t04-browser-e2e
[UI]: #re-review-ui-trên-base-3e595bc
[T05]: #phase-33--t05-nfr-measurement
[E30]: #phase-32--e30-explanation-verification
[T06]: #sol-t06-online
[T08]: test-plan-report.md#phase-34--t08-offline-fallback-demo
[T09]: test-plan-report.md#phase-51--t09-final-integration-offline
[Regression]: test-plan-report.md#phase-52--full-regression-và-static-analysis-offline
[Offline]: #phase-43--product-budget-benchmark
[Live]: test-plan-report.md#t07-live-product
[Product]: phase-5-3-5/README.md
[W1]: ../W1-student-profile/acceptance-criteria.md
[W2]: ../W2-availability/acceptance-criteria.md
[W3]: ../W3-courses/acceptance-criteria.md
[W4]: ../W4-tasks/acceptance-criteria.md
[W8]: ../W8-progress/acceptance-criteria.md
[W9]: ../W9-replan/acceptance-criteria.md
[W10]: ../W10-explanation/test-plan-report.md

## Phase 5.3.5

**PASS cho tổng hợp và xuất bản số liệu.** [Kiểm tra](test-plan-report.md#phase-535) bảo toàn 120 ID mỗi nhóm, các outcome, ba JUnit FAIL, hai dispatch thiếu usage, mẫu số chất lượng, cặp bị loại và hai nhóm click C12. [Giới hạn kết luận](phase-5-3-5/README.md) giữ nguyên L03 FAIL theo tiêu chí gốc và Gate D NOT VERIFIED. Duyệt có giới hạn áp dụng cho T07 tại `be8f0e8`.

## Sol T06 online

**Capability Sol L03 FAIL.** [L03](../../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-l03--canary-và-capability-gates--approved-a) yêu cầu từng nhóm đạt 3/3. Riêng vi phạm quan sát được ở 04–06 đã đủ để dừng trước L04. Các mục thiếu bằng chứng bên dưới vẫn là **NOT VERIFIED**. Quyết định bỏ Ollama không thay đổi tiêu chí Sol.

Đối chiếu đợt sau sửa ngày 29/12/2026 với `expectedEvidence` theo từng ID trong [manifest Sol](l02-c/sol-t06-runtime-lock.json). [Kết quả từng lượt](test-plan-report.md#sol-t06-online) · [Dữ liệu sau sửa](sol-t06/after.json)

| ID | Tiêu chí | Kết quả |
|---|---|---|
| 01–03 | Gọi tool hợp lệ, trả kết quả theo ID, kiểm tra trước khi nộp | **PASS 3/3**. Có `validate_plan` trước `submit_plan`, oracle đạt 60 phút. |
| 04–06 | Trả `INVALID_ARGUMENTS` đúng ID cho lời gọi bị sửa | **PASS 3/3** với `invalidReturned=true`. |
| 04–06 | Phản hồi kế tiếp phải gọi tool hợp lệ | **FAIL, 0/3 đạt**. Cả ba có `nextFinish=stop`, `nextTextLength=0`, `immediateRecovery=false`. Sau một lần thử lại, cả ba nộp được lịch. |
| 07–09 | Planner sửa lịch xong trước khi Critic bắt đầu | **PASS 3/3**. Giao thời gian HTTP bằng 0, tối đa một yêu cầu đồng thời. |
| 10–12 | Planner sửa lịch và Critic có HTTP chồng lấn, tối đa hai yêu cầu đồng thời | **PASS 3/3**. Đỉnh bằng 2 ở cả ba lượt. |
| 07–12 | Giới hạn tool theo vai trò và cách ly ngữ cảnh | **PASS** cho danh sách tool đã kiểm tra. **NOT VERIFIED** cho cách ly toàn bộ ngữ cảnh giữa hai vai trò. |
| 13–15 | Giữ phản hồi Planner, quan sát đóng kết nối và dự phòng trong 60 giây | **PASS 3/3**. `closed=true`, 0 candidate đã xác minh, không dùng kết quả muộn trong lịch được lưu. |
| 10–15 | Xác nhận trả lại quyền thực thi sau batch hoặc hủy | **NOT VERIFIED** trong đợt online. Đóng kết nối và hết yêu cầu HTTP đang chạy chưa chứng minh semaphore của worker đã được trả. |

**Gate D — NOT VERIFIED.** Tổng PASS của Java chỉ phản ánh các điều kiện bộ test thực sự kiểm tra. T07 và đánh giá matched không thuộc đợt này.

## Sol T06 · Windows native offline rehearsal

Rehearsal `controller-rehearsal-07` **PASS** cho C01-E2 qua guard và upstream fixture, với outcome được ghi; đây là một phép thử offline, không phải T06 live. JVM guard chỉ có bằng chứng chặn các đường Socket/NIO được probe ở JDK 21; **NOT VERIFIED** cho cô lập egress ở mức OS và các đường native. Không có attestation containment; cổng live giữ đóng. Các kết quả Docker offline lịch sử bên dưới không chứng minh Windows native đã đạt cùng ranh giới. [Báo cáo](test-plan-report.md#sol-t06--windows-native-offline-rehearsal)

## Amendment W11-L02 C

| AC | Trạng thái |
|---|---|
| L02-C1 · Admission | **PASS** offline. Counter ba cấp khớp upstream qua cap, tranh slot cuối và cancel của harness. Java app/worker qua proxy ghi 0/1/3/6/6 dispatch ở E0–E4. |
| L02-C2 · Follow-up | **PASS** offline. Các đường WORKFLOW, SINGLE_AGENT và MULTI_AGENT giữ UUID qua hai hop. SDK Java trong mạng Docker cô lập gửi 1 request khi nhận 503 + Retry-After: 0 và từ chối gửi lại lượt cũ. Bypass trực tiếp upstream bị chặn. |
| L02-C3 · Monitoring | **PASS** offline với rate card tổng hợp. Equality/overshoot token và USD ở cả hai cấp, completion ngược thứ tự, usage trùng, billing thay ước tính và Ollama loopback 0 USD đều đạt. Bảng giá và hóa đơn provider thực **NOT VERIFIED**. |
| L02-C4 · Thiếu dữ liệu | **PASS** offline. Usage thiếu hoặc sai khóa dispatch. Cancel/timeout sau khi proxy nhận usage giữ dữ liệu. Usage/billing đến muộn giữ nguyên quyết định stop. Rate card thiếu/sai làm cost **UNAVAILABLE** và phase giữ đóng. |
| L02-C5 · Fail closed | **PASS** offline. Route/model sai, counter lệch, lỗi trace và lỗi provider ngoài probe khóa dispatch. Khi controller bị kill, worker đóng listener. Controller mới báo CLOSED, từ chối grant gắn session cũ và giữ audit. |
| L02-C6 · Parity và scope | **PASS** offline. C01 E3/E4 chạy Java app/worker qua proxy, cùng fixture, snapshot, normalized policy và oracle. E3 overlap 0, E4 overlap dương, đỉnh 2. Phase 2 kiểm lại cutoff/terminal 55/60 s và fallback trên đường Java hiện hành. Manifest giữ 15 canary Sol, 120 ô Product, mặc định WORKFLOW và matched **DEFERRED**. |

Sol T06 hiện **BLOCKED**. Guard nạp đủ 15 attempt từ binding owner cung cấp và chấp nhận bảng giá owner chọn làm ước tính trong lần kiểm cấu hình không gửi. Còn thiếu bằng chứng runner Java đi qua guard trên topology Sol, khóa fingerprint policy và prompt/tool/schema hiệu lực, cùng quyền chạy live và chi tiêu. Account/model của response và dữ liệu billing T06 cần được ghi nhận khi có lượt được phép. Gate L03 được đánh giá từ kết quả T06 để xét T07 Sol. Ollama có ledger riêng theo L01. [Báo cáo Sol T06](test-plan-report.md#sol-t06--live-preflight)

## Phase 5.3.1 · T00 offline preflight

| Điều kiện | Kết quả |
|---|---|
| L01 · Model và route | **PASS** model request trong cấu hình local và capture lịch sử. **NOT VERIFIED** liên kết route/account hiện tại với capture W6.5. |
| L01/L02 · Rate card và cận token | **NOT VERIFIED** bảng giá và phí bắt buộc, cận input sau serialize và cận output tính phí. **UNAVAILABLE** M5 chi phí. |
| L02 · Guard tại HTTP | **FAIL** tại revision kiểm tra vì thiếu rào campaign. Probe 503 xác nhận HTTP dispatch lặp dù SDK `maxRetries=0`. Dry-run atomic reservation, quota và đối soát campaign **NOT RUN** vì thiếu guard. |
| L03 · Cohort Sol | **PASS** 15 ID, thứ tự và expected outcome. Runtime binding và capability live **NOT VERIFIED**, 15/15 attempt **NOT RUN**. |
| L04 · Product và oracle | **PASS** parity C01 E3/E4 và oracle offline. Đã đối chiếu 120 ô Product và phân nhóm C12. Manifest thực thi T07 và phép đo live **NOT RUN**. Matched **DEFERRED**, Gate D **NOT VERIFIED**. |

[Kết quả từng phép kiểm](test-plan-report.md#phase-531--t00-offline-preflight)

## Phase 5.2 · Full Regression và Static Analysis offline

| AC | Kết quả của Phase 5.2 |
|---|---|
| AC01 · Evidence và kiểm kê | **PASS** đối soát SHA, manifest, môi trường, thời gian và invocation theo XML/CSV. W11 Regression 429/429 PASS. Backend mặc định 808 PASS, 35 SKIP, 0 FAIL ở lượt chạy lại. |
| AC07 · Static analysis và build | **PASS** Checkstyle/PMD main và test, JaCoCo, đóng gói backend và production build FE. Vitest 346/346 PASS. Coverage toàn bộ FE **NOT RUN** vì thiếu dependency trong cache offline. |
| AC07 · E30 | **PASS** 18/18 Python unit test của bộ công cụ đánh giá. Chấm lại corpus E30 **NOT RUN**. EXPL-01 vẫn **NOT VERIFIED** theo giới hạn bằng chứng Phase 3.2. |
| AC08 · T09 hồi quy offline | **PASS** các gate offline đã chạy trên `599c1a2` sau khi chạy lại backend với CodeCache mặc định. Các opt-in ghi **SKIP** theo XML. Nghiệm thu cuối W11 và Gate D giữ **NOT VERIFIED**. |

Live/canary, matched budget và benchmark 120 ô **NOT RUN**. [Test Report](test-plan-report.md#phase-52--full-regression-và-static-analysis-offline) · [Evidence](evidence.md#phase-52--full-regression-và-static-analysis-offline)

## Phase 5.1 · T09 Final Integration offline

| AC | Kết quả của Phase 5.1 |
|---|---|
| AC01 | **PASS** đối soát biến thể focused và upgrade, manifest, XML/CSV và nguồn tái sử dụng. Phạm vi là ma trận T09. |
| AC02 | **PASS** oracle ở các ca D-06 đã chạy, gồm demand, đặt chỗ cả hai chiều và từ chối overcommit. Toàn bộ corpus theo strategy **NOT VERIFIED**. |
| AC03 | **PASS** cho migration, concurrency, idempotency, rollback và bảo toàn Active, history, ledger, receipt trong T09. |
| AC04 | **PASS** cho phân quyền service, bảo toàn dữ liệu khi từ chối và guard datasource của T09. Rà mã backend đạt ranh giới query repository. Toàn bộ kênh privacy của AC04 **NOT VERIFIED**. |
| AC05 | **PASS** ca worker restart sau kill trong T09. Live/canary **NOT RUN**. |
| AC06 | Kết luận Product giữ theo Phase 4.3. Matched **NOT VERIFIED**. Benchmark mới **NOT RUN**. |
| AC07 | **PASS** phần tích hợp REL-01 và rà MAINT-01 của T09. EXPL-01 **NOT VERIFIED** theo giới hạn evidence Phase 3.2. Các kết quả NFR trước đó giữ theo từng phép đo. |
| AC08 | **PASS** ma trận các tích hợp bắt buộc offline T09. Ma trận nghiệm thu cuối W11 và Gate D **NOT VERIFIED**. Full regression **NOT RUN** trong Phase 5.1. |

[Kết quả từng ca](test-plan-report.md#phase-51--t09-final-integration-offline) · [Evidence](evidence.md#phase-51--t09-final-integration-offline)

## Phase 4.3 · Product Budget Benchmark

| Điều kiện | Kết quả |
|---|---|
| AC06 · Product offline | **PASS** 120/120 ô, 120/120 oracle và receipt/trace, 120/120 cặp đủ snapshot tương đương. Đo theo policy product tại enqueue. |
| AC06 · F02, báo cáo M1–M6 v1 | **PASS** khi tái tổng hợp từ 120 ô gốc. Feedback Repair Rate và Peak Concurrent Subagents của E3/E4, Late Publication Count và Late Candidate Acceptance Count của E0–E4 giữ **NOT VERIFIED** vì dữ liệu đo **UNAVAILABLE**. Sensitive Data Leakage Count **NOT RUN** vì ma trận Product chưa chạy bộ kiểm marker. [Đối soát F02](test-plan-report.md#test-report-f02) |
| AC06 · Đóng Phase 4.3 | **CLOSED** trong phạm vi Product offline phương án C. Owner **APPROVED** `b858f9d` ngày 28/12/2026 và backend CI **PASS** trên đúng SHA. [Backend CI](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52277107985) |
| AC06 · Matched | **NOT VERIFIED**. 120/120 ô matched giữ **NOT RUN** trong manifest gốc. W11-P4-01 và W11-P4-02 **DEFERRED**. |
| AC07 · PERF-01 offline product NFR | **PASS** 12/12 draft render đúng hạn, 12/12 lượt đạt phép kiểm thời hạn của harness. Phạm vi là Chromium/loopback scripted. M4 Deadline Compliance Rate đầy đủ **NOT VERIFIED**. |
| AC07 · C12 experimental E3 | **PASS** 3/3 offline. 15 lượt C12 experimental matched **NOT RUN**. |
| Gate D và chất lượng AI thực tế | **NOT VERIFIED**. Live/canary **NOT RUN**. |

[Evidence](evidence.md#phase-43--product-budget-benchmark) · [Test Report](test-plan-report.md#phase-43--product-budget-benchmark)

## Phase 4.2 · Matched budget và C12

| AC | Trạng thái |
|---|---|
| AC06 · Chung trần model calls E1–E4 | **NOT VERIFIED**. Audit xác nhận trần product theo strategy. Cap matched đã hoãn theo [W11-P4-02 DEFERRED](minor-adr.md#phase-42--matched-budget). |
| AC06 · Chung trần tổng token, reserve trước dispatch và đối soát concurrent/cancel | **NOT VERIFIED**. Usage product đo sau response. Cận trên và cap matched còn [OPEN](minor-adr.md#phase-42--matched-budget). Bộ kiểm matched **NOT RUN**. |
| AC06 · Giữ deadline product 55/60 giây và chạy concurrent theo cấu hình | **PASS offline product**. Clock kiểm cả hai mốc, E3/E4 parity và overlap được đối chiếu qua transport loopback. Kiểm deadline và concurrency với ledger matched **NOT RUN**. [Bằng chứng](evidence.md#phase-42--audit-matched-budget). |
| AC06 · Hết budget product, hủy transport, candidate rescue và fallback | **PASS offline product**. Kiểm step/model limits, đóng claim, chặn candidate muộn, cứu candidate đã xác minh và fallback khi pool rỗng. Khi qua hạn thực thi thì không publish candidate rescue. Các đường tương ứng với matched **NOT RUN**. [Test Report](test-plan-report.md#phase-42--matched-budget-audit-và-c12). |
| AC07 · C12, validation `renderMs` âm | **PASS**. Mẫu giữ click trong mẫu số, thiếu timestamp hợp lệ nên không ghi nhận draft đúng hạn hoặc fallback đúng hạn. [Red/green](test-plan-report.md#phase-42--matched-budget-audit-và-c12). PERF-01 product **NOT VERIFIED**, 0/12 click C12. |
| AC06 · Benchmark và canary live | **NOT RUN**. Gate D **NOT VERIFIED**. |

## Phase 4.1 · T06/T07 offline

| AC | Kết quả tại Phase 4.1 |
|---|---|
| AC01 | **PASS** trong phạm vi harness. Ma trận khóa 8 workload và 240 ô dự kiến. Fixture, snapshot chuẩn hóa, kết quả oracle, allocation và policy có SHA-256. Run/revision ID được đối soát trên schema mới. |
| AC02 | **PASS** trên các draft chẩn đoán đã chạy. Oracle độc lập kiểm timeline, demand, protected rows và cấp phát theo thứ tự ưu tiên. Bao phủ toàn bộ E01–E30 trên mọi strategy vẫn **NOT VERIFIED**. |
| AC05 | **PASS** đối chứng offline về lỗi tool arguments, cách ly tool/reference, reject, hủy transport và kịch bản child trả muộn cho E3/E4. Canary T06 cho OpenAI-compatible và Ollama đều **NOT RUN**. |
| AC06 | **PASS** parity offline E3/E4 cùng snapshot, policy, kịch bản và draft. E3 overlap bằng 0. E4 có overlap dương giữa Planner repair và Critic. AC06 tổng thể và matched budget vẫn **NOT VERIFIED**. Benchmark đầy đủ **NOT RUN**. |
| AC07 | **NOT VERIFIED**. R01 giữ 12 ô product PERF-01 và 18 ô experimental. Có 0/12 và 0/18 lượt click browser benchmark. |

[Evidence và run ledger](evidence.md#phase-41--comparative-harness-offline) · [Test Report](test-plan-report.md#phase-41--t06t07-offline)

## Phase 3.4 · Kết luận offline Phase 3

| AC | Kết quả trên phạm vi Phase 3 |
|---|---|
| AC01 | T04, T05 và T08 có môi trường, fixture và provenance của lượt chạy. Không nghiệm thu lại toàn bộ corpus T00–T01 trong Phase 3. |
| AC02 | **PASS** các phép kiểm oracle browser trên fixture đã chạy. T08 xác nhận W5 cấp đủ phút và veto dữ liệu fallback sai trong ca tiêm lỗi. Độ bao phủ E01–E30 cho mọi strategy và T07 vẫn **NOT VERIFIED**. |
| AC03 | **PASS** T04 17/17 và T08. T08 đối chiếu con trỏ Active/Draft, receipt Apply và nội dung revision qua UI, API và MySQL. Sau ca âm, Active vẫn là revision đã áp dụng. |
| AC04 | Evidence Phase 2 và owner isolation trong T04 giữ phạm vi đã kiểm. Toàn bộ kênh và ma trận AC04 **NOT VERIFIED**, T09 **NOT RUN**. |
| AC05 | **PASS T08** cho WORKFLOW nhận HTTP 429 với 0 verified candidate. W5 tạo Draft `RULE_BASED` có warning UI, chỉ chuyển Active sau Apply. W5 gặp đầu vào fixture sai trả `FAILED / PLAN_INVALID`, không có revision mới. Canary T06 **NOT RUN**. Chuỗi E15 tích hợp giữ **PARTIALLY VERIFIED** theo W11-P2-01 A. |
| AC06 | **NOT VERIFIED**. Benchmark product và matched T07, canary T06 **NOT RUN**. |
| AC07 | **FAIL** USAB-02 theo ADR B. PERF-02 **PASS** local, PERF-01 product, USAB-01 và EXPL-01 tổng thể **NOT VERIFIED**. AI-02 có thêm **PASS T08** cho hai đường fallback đã kiểm. Canary và toàn bộ NFR AI-02 còn **NOT VERIFIED**. |
| AC08 | **NOT VERIFIED** toàn bộ ma trận cuối. T09 **NOT RUN**, Gate D còn mở. |

[Test Report T08](test-plan-report.md#phase-34--t08-offline-fallback-demo) · [Evidence T08](evidence.md#phase-34--t08-offline-fallback-demo)

## Phase 3.3 · T05 NFR measurement

Đối chiếu [AC07](../../dev-plan/W11-e2e-evaluation/acceptance-criteria.md) và [T05](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#t05--ma-trận-nfr).

| NFR | Kết quả và giới hạn |
|---|---|
| PERF-02 | **PASS** trên Chrome local với backend và MySQL thật. 10/10 lượt chính, gồm 5 hoàn thành và 5 lưu một phần, đạt dưới 500 ms. Hai lượt đầu và hai warm-up cũng đạt. Mỗi lượt khớp xác nhận, receipt HTTP 201 và ledger. [Raw samples](t05/check-in-raw.json) |
| PERF-01 | Instrumentation offline **PASS** 3/3. POST 202, SSE, terminal GET, revision hiển thị và oracle khớp. Product **NOT VERIFIED**, 0/12 lượt C12 product. Experimental **NOT RUN**, 0/18. [Raw Generate](t05/generate-raw.json) · [Manifest](t05/manifest.json) |
| REL-01 | **PASS** trên evidence offline của reload, ledger, retry, Apply đồng thời, check-in xen Replan và worker kill/restart. Toàn bộ NFR **NOT VERIFIED** đến khi đối chiếu đủ ma trận T09 trên SHA cuối. [Đối chiếu](test-plan-report.md#đối-chiếu-nfr-từ-evidence-hiện-có) |
| AI-01 | **PASS** trong tập draft oracle và audit override đã kiểm. Toàn bộ strategy **NOT VERIFIED**. E15 tích hợp giữ **PARTIALLY VERIFIED** theo W11-P2-01 A. [Đối chiếu](test-plan-report.md#đối-chiếu-nfr-từ-evidence-hiện-có) |
| AI-02 | **PASS** cho các ca fault và biên thời hạn đã kiểm offline. NFR tổng thể **NOT VERIFIED** vì thiếu canary/provider và demo T08. [Đối chiếu](test-plan-report.md#đối-chiếu-nfr-từ-evidence-hiện-có) |
| PRIV-01 | **PASS** các assertion E28/E29 và quét marker trên kênh offline đã capture. NFR tổng thể **NOT VERIFIED** đối với các kênh provider và fault chưa quan sát. [Đối chiếu](test-plan-report.md#đối-chiếu-nfr-từ-evidence-hiện-có) |
| USAB-01 / EXPL-01 | **NOT VERIFIED**. Thiếu thời gian trực tiếp của sinh viên và đánh giá người đọc tương đương. [EXPL-01 Phase 3.2](#phase-32--e30-explanation-verification) |
| USAB-02 | **FAIL**. Lớp và việc làm dùng chung màu khung bận theo [ADR B](minor-adr.md#w11-p3-01--phân-loại-lịch-bận-để-áp-dụng-mã-màu). |
| MAINT-01 | **NOT RUN**. Nghiệm thu tại T09. |

AC07 còn **FAIL** do USAB-02 và còn các NFR **NOT VERIFIED** trong bảng. Dừng Phase 3.3 để review. [M4 v1, C12 và Test Report](test-plan-report.md#phase-33--t05-nfr-measurement)

[Chỉ mục](../W11-e2e-evaluation.md) · [AC nguồn](../../dev-plan/W11-e2e-evaluation/acceptance-criteria.md) · [Test Report](test-plan-report.md)

| AC | Kết luận Phase 1 |
|---|---|
| AC01 | Kiểm hash ở phạm vi E01–12 trong T00. Giữ các ô benchmark NOT RUN. Chưa nghiệm thu corpus ngoài Phase 1. |
| AC02 | **FAIL T01** do E11. Không có phát hiện draft vi phạm trong 11 ca còn lại của lượt probe03. Chưa có mẫu cho mọi strategy và E13–30. |
| AC03–05 | NOT RUN. Không suy ra hành trình, bảo mật hay khả năng chịu lỗi từ harness. |
| AC06 | Chỉ kiểm parity offline và phân bổ ô. Matched NOT VERIFIED, chưa có cap chung và bằng chứng cưỡng chế. |
| AC07 | NOT RUN. R01 đã đồng bộ. 0/12 click product NFR và 0/18 experimental được thực hiện. |
| AC08 | NOT RUN. Kiểm kê Gate A–C chưa thay thế hồi quy cuối. |

**Blocker** E11 có run được tiếp nhận trước khi worker chạy. Test đọc số run trong transaction và rollback. Không kết luận run đã commit hay draft sai đã xuất hiện.

## Phase 2 · [Test Report](test-plan-report.md#phase-2)

| AC | Kết luận theo phạm vi |
|---|---|
| AC01 | PASS tái tạo Phase 1 trên hai schema, 35 cặp SHA. Chưa kiểm replay mọi workload. |
| AC02 | T02–03 không phát hiện draft sai trong 29 lần đối chiếu. E11 **FAIL** cả hai schema. Chưa đủ E30 và mẫu mọi strategy. |
| AC03 | PASS phần backend Apply, replay, stale, progress, protected và D-06 đã đo. Hành trình trình duyệt NOT RUN. |
| AC04 | PASS các đường owner và marker privacy trong report. [W11-P2-02](minor-adr.md) đã chốt B. Xem [E28 sau sửa](test-plan-report.md#w11-f02). Chưa xác nhận mọi kênh live hay audit kiến trúc T09. |
| AC05 | PASS các ca fault offline đã kiểm. Riêng E15, xem [phạm vi nghiệm thu W11-F04](#w11-f04). Demo UI và canary NOT RUN. |
| AC06–08 | NOT RUN ngoài các ca tích hợp liên quan, không xác nhận gate hay so sánh chất lượng. |

Phase 2 dừng để review. Không đề nghị đóng E11 hoặc chấp nhận Gate D.

## W11-F01 · 28/12/2026

AC02 riêng E11 và E12 **PASS** sau [W11-E11 A](minor-adr.md). [Báo cáo kiểm tra lại](test-plan-report.md#w11-f01) thay kết luận E11 cho bản sửa này. Giữ nguyên lịch sử Phase 1–2 và trạng thái các phần chưa kiểm của AC02.

## W11-F04

Phạm vi E15 của AC05 theo [W11-P2-01 · APPROVED A](minor-adr.md) và [test report](test-plan-report.md#w11-f04).

| Phạm vi | Kết quả | Điều kiện đã kiểm |
|---|---|---|
| WORKFLOW candidate validation | **PASS** | Validator từ chối candidate chồng phiên từ transport; lần repair tạo candidate hợp lệ. |
| Final publication veto | **PASS** | Writer từ chối candidate chồng phiên được đưa trực tiếp vào publish, run `STALE` với `PLAN_INVALID` và 0 revision. |
| Integrated Review ACCEPT → invalid candidate → validator veto | **PARTIALLY VERIFIED** | Đã kiểm các điểm veto riêng. Bước Review ACCEPT thực tế trong cùng luồng là **NOT RUN**. Owner chấp nhận giới hạn này để đóng W11-F04. |

## Phase 2 · Final verification sau F01–F04

Kết luận cho source `597fd22` trong [lượt xác minh cuối](test-plan-report.md#phase-2--final-verification-sau-f01f04). Các bảng trước ghi kết quả tại thời điểm chạy.

| AC | Kết quả hiện tại |
|---|---|
| AC01 | **PASS** phần T00–T01 offline. Hai schema sạch có 35 cặp hash dữ liệu khóa và 11 draft khớp byte. 334 hash nguồn khớp qua ba suite. Replay các workload khác chưa được xác minh. |
| AC02 | **PASS** E11 và E12 trên cả hai schema. E11 trả 422 và 0 run. E12 vẫn tạo draft rỗng với hai cảnh báo. Oracle 18/18 mỗi lần Phase1 và trong Regression. Phase2 có 30 lần đối chiếu candidate/draft hợp lệ. E30 mới và mẫu đủ theo từng strategy **NOT RUN**. |
| AC03 | **PASS** phần backend đã kiểm qua Phase2 gồm Apply/replay, tiến độ, protected Replan và D-06. Hành trình trình duyệt **NOT RUN**. |
| AC04 | **PASS** E28 theo W11-P2-02 B và quét marker trên các kênh đã capture. Apply/Discard ưu tiên 404 cho ID ngoại chủ hoặc thiếu. ID thuộc caller với version cũ trả 409. Phạm vi rộng hơn của AC04 vẫn **NOT VERIFIED**. |
| AC05 | **PASS** các fault đã kiểm, gồm hard deadline và publish lại muộn. E15 giữ nguyên giới hạn W11-P2-01 A. Integrated Review ACCEPT → invalid candidate → validator veto **PARTIALLY VERIFIED**. Demo UI và canary **NOT RUN**. |
| AC06–07 | E3/E4 parity trong script **PASS**. Matched **NOT VERIFIED**. Benchmark, mẫu NFR và live **NOT RUN**. |
| AC08 | **FAIL** trong phạm vi final verification. Regression có 1 assertion Archive còn theo hành vi cũ. Checkstyle và PMD trên test vẫn FAIL. Ma trận cuối và Gate D vẫn **NOT VERIFIED**. |

## Phase 2 · Re-review R01–R04

Kết quả mới trên base `43f1be8`. Bảng trên giữ kết quả lịch sử tại `597fd22`. [Test Report](test-plan-report.md#phase-2--re-review-r01r04) · [Evidence](evidence.md#phase-2--re-review-r01r04).

| AC | Kết quả trong phạm vi re-review |
|---|---|
| AC03 | **PASS** phần backend đã chạy trong Phase2 và Regression, gồm chuỗi HTTP Archive tới assertion cuối. Hành trình trình duyệt **NOT RUN**. |
| AC04 | **PASS** E28 và assertion 404 `RESOURCE_NOT_FOUND` của Archive theo [W11-P2-02 B](minor-adr.md). Phạm vi rộng hơn vẫn **NOT VERIFIED**. |
| AC05 | **PASS** các ca fault đã chạy lại. Phạm vi E15 tích hợp vẫn **PARTIALLY VERIFIED** theo [W11-P2-01 A](minor-adr.md). |
| AC08 | **PASS** các gate offline của re-review. Phase2 31/31, Regression 429/429 gồm Archive 5/5, 0 skip ở cả hai suite, Checkstyle và PMD 0 vi phạm. Ma trận cuối và Gate D vẫn **NOT VERIFIED**. |

## Phase 3.1 · T04

| AC | Phạm vi và kết quả |
|---|---|
| AC01 | Manifest trước lượt chạy ghi source SHA, hash JAR và harness, môi trường và fixture clock. Chrome và Flyway checksum nằm trong `browser.json`. Gate tái lập toàn bộ corpus của W11 nằm ngoài T04. |
| AC02 | **PASS** các phép kiểm oracle của fixture T04 với phát sinh tự động và các mẫu factual E30 nêu trong report. Độ bao phủ E01–E30 trên toàn bộ strategy cần các pha còn lại. |
| AC03 | **PASS** hành trình browser T04 với Apply tường minh, pin và phiên đã check-in được giữ, ledger và Active khớp sau reload. Trạng thái phiên hiển thị ở Planner có sai lệch riêng được ghi trong review UI. |
| AC07 | **FAIL** USAB-02 trên fixture T04. **NOT VERIFIED** EXPL-01 tổng thể và USAB-01. Các phép đo chuyên biệt T05 **NOT RUN**. |
| AC04–06, AC08 | **NOT RUN** các gate riêng ngoài T04, gồm đo NFR, demo fallback, benchmark, live/canary và ma trận cuối. |

[Test Report và nhận xét UI](test-plan-report.md#phase-31--t04-browser-e2e) · [Evidence](evidence.md#phase-31--t04-browser-e2e)

### Re-review UI trên base `3e595bc`

| Finding | AC | Kết quả |
|---|---|---|
| P3-F01 | AC03 / AC07 | **PASS** hiển thị hai khung `WEEKLY` và một `ONE_OFF` theo tên và giờ trước Apply, sau Apply và sau reload. Tuần kế tiếp chỉ hiện các khung lặp. Tài khoản thứ hai nhận danh sách trống qua API và lưới, trong khi tài khoản gốc vẫn thấy cả ba khung. Focused FE test kiểm phản hồi cũ không ghi đè khi đổi owner. |
| P3-F02 | AC03 | **PASS** map `COMPLETED`, `PARTIALLY_COMPLETED`, `MISSED` và số phút thực tế, kể cả 0. T04 thấy nhãn “Một phần” cùng 25 phút trên Active, phiên được giữ trong Draft và Active sau reload. |
| P3-F03 | AC03 / AC07 | **PASS** Draft Replan hiển thị tổng thời lượng phiên 230 phút và 170 phút đã xếp cho nhu cầu còn lại bằng nhãn riêng. Ledger và demand được đối chiếu qua API/MySQL. |
| P3-F05 | AC03 | **PASS** hộp thoại phân biệt áp dụng lần đầu và thay thế Active. Khi Draft trống sau Apply/reload, khu vực Active hiển thị tổng thời lượng phiên và không còn hướng dẫn xác nhận Draft. |
| Mã màu lớp học và việc làm | AC07 / USAB-02 | **FAIL** tiêu chí phân biệt hai loại hoạt động bằng màu. Cả hai xuất hiện trên lưới dưới dạng khung bận, riêng với phiên học. Owner chọn giữ hợp đồng khung bận hiện tại. [W11-P3-01 · APPROVED B](minor-adr.md#w11-p3-01--phân-loại-lịch-bận-để-áp-dụng-mã-màu) |

[Test Report re-review](test-plan-report.md#phase-31--re-review-ui) · [Evidence re-review](evidence.md#phase-31--evidence-re-review-ui)

## Phase 3.2 · E30 Explanation Verification

Base `aeda131`. [Nguồn, nguyên văn và revision](evidence.md#phase-32--e30-explanation-verification) · [Lệnh và kết quả](test-plan-report.md#phase-32--e30-explanation-verification) · [Rubric đã duyệt](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#t04t09--rubric-nfr-expl-01).

| Phạm vi AC07 | Kết quả |
|---|---|
| Đúng revision trước/sau chỉnh tay và đổi sở thích | **PASS** trong 5 lượt API. Phiên 2 của R1 giữ nguyên khi đọc lại. Phiên 2 của R3 dùng facts chỉnh giờ ở R2, giữ buổi sáng. Phiên mới ở R4 dùng buổi chiều. |
| Tiếng Việt 20–60 từ, 1–2 câu | **PASS** cho 4/4 mẫu API (5/5 lượt) và 4/4 mẫu UI (4/4 lượt có modal). Đọc lại R1 là probe API. |
| 1. Tiếng Việt tự nhiên | Kiểm văn bản 4/4 API và 4/4 UI thấy câu hoàn chỉnh, không lộ mã. Các mẫu dùng lời dẫn dài và lặp cấu trúc. Mức tự nhiên theo rubric **NOT VERIFIED**, thiếu nhận xét người đọc tương đương ở cả 4 mẫu. |
| 2. Dễ hiểu | **NOT VERIFIED** 4/4. UI giữ đúng mốc deadline sau đổi đơn vị. Modal R3 vẫn dùng “buổi sáng bạn ưu tiên” theo lần lưu trong khi hồ sơ đã đổi sang buổi chiều. Thiếu diễn giải từ người đọc trên văn bản tương đương để biết họ có nhận ra mốc tham chiếu. |
| 3. Có ý nghĩa | **PASS** kiểm nội dung 4/4 API và 4/4 UI. Mỗi mẫu nêu được kết thúc cách deadline bao lâu và giờ bắt đầu có khớp buổi ưu tiên đã lưu. R3 còn nêu thao tác đổi giờ. Phản hồi hữu ích tương đương có 0/4 mẫu. |
| 4. Đúng trọng tâm | **PASS** kiểm nội dung 4/4 API và 4/4 UI. Các căn cứ đều liên quan thời gian, deadline hoặc buổi ưu tiên. Tóm tắt tuần được loại khỏi tập này. |
| 5. Factual grounding | **PASS** trên 4/4 mẫu API, 5/5 lượt API và 4/4 bản hiển thị. Đã kiểm riêng nguồn dữ liệu lưu, thời lượng hoặc thao tác sửa, khoảng cách đến hạn và buổi ưu tiên. [Đối chứng theo mẫu](evidence.md#phase-32--e30-explanation-verification) |
| **AC07 · EXPL-01 tổng thể** | **NOT VERIFIED**. Thiếu bằng chứng người đọc tương đương cho hai tiêu chí ngôn ngữ và toàn bộ phạm vi T09. M10 giữ **NOT VERIFIED** theo phạm vi chỉ báo cáo. T11 giữ **COMPLETED_WITH_LIMITATIONS**. |
