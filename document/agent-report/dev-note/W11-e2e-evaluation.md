# W11 · Đánh giá E2E Sol T06 và T07

## Bàn giao

**Đề xuất W11 COMPLETED WITH LIMITATIONS** cho phạm vi đánh giá và hồ sơ bàn giao, với điều kiện CI đạt trên đầu nhánh và owner chấp nhận các giới hạn còn lại. Owner chưa duyệt trạng thái này. Gate D **FAIL**. Gate A, B v2.0 và C **NOT VERIFIED**. Giữ mặc định WORKFLOW theo W11-535-01.

[README và demo](../../../README.md) · [Đối chiếu revision và W11-H01](W11-e2e-evaluation/evidence.md#bàn-giao) · [Regression](W11-e2e-evaluation/test-plan-report.md#bàn-giao) · [Ảnh hưởng đến AC](W11-e2e-evaluation/acceptance-criteria.md#bàn-giao) · [Quyết định](W11-e2e-evaluation/minor-adr.md#bàn-giao) · [PR #17](https://github.com/PhDuy2005/NoteRepo-DoAn2/pull/17)

Mốc nghiệm thu bên dưới giữ nguyên kết quả trước khi sửa đồng bộ fixture. Chưa merge, tạo tag hoặc chạy lại đánh giá live.

## Final Acceptance

**Gate D FAIL** vì USAB-02 vẫn vi phạm yêu cầu phân biệt lớp học và việc làm bằng màu. Gate A, B v2.0 và C **NOT VERIFIED**. Owner duyệt Phase 5.3.5 tại `1c43f2f` ngày 29/12/2026. Kết luận này áp dụng cho nghiệm thu cuối, các pha trước giữ nguyên kết quả tại thời điểm chạy.

| Nhóm | PASS | FAIL | NOT VERIFIED |
|---|---:|---:|---:|
| MUST | 18 | 0 | 1 |
| SHOULD | 4 | 0 | 1 |
| BR | 14 | 0 | 3 |
| NFR | 3 | 1 | 6 |
| AC01–08 | 1 | 2 | 5 |

[Gate](W11-e2e-evaluation/acceptance-criteria.md#gate) · [MUST](W11-e2e-evaluation/acceptance-criteria.md#must) · [SHOULD](W11-e2e-evaluation/acceptance-criteria.md#should) · [BR](W11-e2e-evaluation/acceptance-criteria.md#business-rules) · [NFR](W11-e2e-evaluation/acceptance-criteria.md#nfr) · [AC01–08](W11-e2e-evaluation/acceptance-criteria.md#ac01ac08) · [Phạm vi kiểm chứng](W11-e2e-evaluation/test-plan-report.md#final-acceptance) · [Ngoại lệ](W11-e2e-evaluation/minor-adr.md#final-acceptance)

**W11-535-01 — Khuyến nghị giữ mặc định WORKFLOW.** E1 đạt 24/24 SUCCESS, p50 backend 4,746 giây và dùng ít token quan sát nhất trong nhóm AI. E0 đạt 24/24 với p50 0,616 giây và không gọi model. Trên 117 bộ chất lượng live, 117 vector ưu tiên bằng W5. Chưa thấy lợi ích về phút phân bổ khi chuyển sang E2–E4 trên các cặp đo được. Giữ E1 vẫn phát sinh phí provider. [So sánh ghép cặp](W11-e2e-evaluation/phase-5-3-5/paired.csv) · [ADR](W11-e2e-evaluation/minor-adr.md#w11-535-01--mặc-định-sau-t07)

### Known Issues

- **USAB-02 FAIL** dù hai khung bận đã hiện đúng trên lưới. W11-P3-01 B giữ màu chung. Đây là lý do độc lập khiến AC07 và Gate D FAIL.
- **Sol L03 FAIL** ở 04–06, phục hồi ngay 0/3. Cả ba cần thêm một lượt. Java PASS 15/15 không kiểm đủ tiêu chí này. [Canary](W11-e2e-evaluation/acceptance-criteria.md#sol-t06-online)
- **T07 có 3 JUnit FAIL** ở E2 C01 lượt 1 và 3, C02 lượt 2 do gián đoạn, lỗi xác thực/gateway và PROTOCOL_ERROR. Cả ba fallback, thiếu quality. Tổng 109 SUCCESS, 7 PARTIAL, 4 FALLBACK, oracle đạt 120/120. Hai dispatch thiếu usage. Ước tính 2,981585 USD từ 643/645 lượt có usage, billing và số request vật lý upstream NOT VERIFIED. [Phân nhóm tài khoản và giới hạn M1–M6](W11-e2e-evaluation/phase-5-3-5/README.md)

### Future Work

1. Khi owner mở lại phạm vi giao diện, tách loại khung bận và kiểm lại màu. Bổ sung thời gian sinh viên, đánh giá người đọc độc lập và kiểm summary tuần trên UI.
2. Đối soát W0–4 theo owner, EMPTY_DRAFT của Replan, BR còn thiếu, E15 tích hợp, privacy và deadline trên các kênh chưa đo. Xác minh hồi quy và E2E trên cùng bản cuối, ghi riêng opt-in và coverage FE.
3. Nếu được duyệt riêng, kiểm lại L03, Critic feedback, permit sau hủy, usage và hóa đơn. Hoàn thiện cap chung trước matched. Ollama và matched chưa có kết quả để so sánh. Không có lệnh chạy mới trong khuyến nghị này.

## Phase 5.3.5 · Evaluation Summary

**Đã tổng hợp 120 ô live và 120 ô offline riêng biệt.** Ngày 29/12/2026, owner duyệt T07 tại `be8f0e8` với trạng thái **APPROVED WITH LIMITATIONS**. Đề xuất giữ mặc định WORKFLOW. E1 đạt 24/24 SUCCESS trên live, trung vị backend 4,746 giây. Chưa có bằng chứng tăng phút phân bổ so với E0 trên các cặp đo được.

[Bản tổng hợp M1–M6 và hình Chương 6](W11-e2e-evaluation/phase-5-3-5/README.md) · [Bảng theo cấu hình](W11-e2e-evaluation/phase-5-3-5/metrics.csv) · [Chênh lệch ghép cặp](W11-e2e-evaluation/phase-5-3-5/paired.csv) · [Kiểm chứng](W11-e2e-evaluation/test-plan-report.md#phase-535)

## T07 Live Product · 29/12/2026

**Đã chạy đủ 120/120 ô Sol.** 109 SUCCESS, 7 PARTIAL và 4 FALLBACK. Oracle không phát hiện vi phạm ở 120 lịch. JUnit PASS 117, FAIL 3. PERF-01 đạt 12/12 click. [Kết quả từng ô](W11-e2e-evaluation/sol-t07-120.json) · [Phân tích và giới hạn](W11-e2e-evaluation/test-plan-report.md#t07-live-product)

Owner chấp nhận ngoại lệ L03 để chạy 120 ô Sol theo [W11-T07-01](../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-t07-01--quyết-định-mở-t07-sol). [Báo cáo live](W11-e2e-evaluation/test-plan-report.md#t07-live-product). Các mốc trước quyết định này ghi lại trạng thái tại thời điểm đánh giá T06.

## W11 T06 online với GPT-6.2 Sol · 29/12/2026

**Sol L03 FAIL theo tiêu chí ban đầu.** Theo [amendment W11-03/L03](../dev-plan/W11-e2e-evaluation/minor-adr.md#amendment-w11-03l03--approved-skip), owner bỏ canary Ollama do deadline. Ollama **NOT RUN**, capability **NOT VERIFIED**, quota giữ riêng. [Kết luận gate và đối chiếu offline](W11-e2e-evaluation/test-plan-report.md#đối-chiếu-l03-và-l04)

**12/12 lượt tạo lịch thành công và 3/3 lượt hết hạn chuyển sang dự phòng đúng dự kiến.** Java và bộ chạy đều báo PASS 15/15. Tuy nhiên ở 04–06, cả ba lần agent chỉ phục hồi sau một yêu cầu bổ sung. Tiêu chí phục hồi ngay phản hồi kế tiếp **FAIL, 0/3 đạt**. Gate D **NOT VERIFIED**.

[Báo cáo trước và sau sửa](W11-e2e-evaluation/test-plan-report.md#sol-t06-online) · [Đối chiếu tiêu chí](W11-e2e-evaluation/acceptance-criteria.md#sol-t06-online) · [Bằng chứng và lệnh chạy](W11-e2e-evaluation/evidence.md#sol-t06-online) · [PR #17](https://github.com/PhDuy2005/NoteRepo-DoAn2/pull/17)

Các trạng thái BLOCKED và NOT RUN bên dưới mô tả từng mốc chuẩn bị trước đợt chạy này. Kết quả online chỉ áp dụng cho T06 Sol trên C01.

## Sol T06 · Live preflight

**BLOCKED.** Owner duyệt offline preflight tại `719bf25` và đóng F01–F04. Backend CI **SUCCESS** trên đúng revision. Đã khóa phần xác định được của 15 attempt Sol. Còn thiếu binding qua campaign guard của runner, định danh route upstream/account/model hiệu lực, rate card áp dụng, kiểm chứng egress trên topology sẽ chạy và quyền chạy/chi tiêu T06 của owner. T06 live **NOT RUN**, 0/15 attempt. [CI](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52323292541) · [Manifest Sol](W11-e2e-evaluation/l02-c/sol-t06-runtime-lock.json) · [Test Report](W11-e2e-evaluation/test-plan-report.md#sol-t06--live-preflight)

Ngày 29/12/2026, owner duyệt hard cap tại guard → gateway cho riêng Sol T06. Manifest ghi riêng phép đếm tại guard và trạng thái upstream **NOT VERIFIED**. [Quyết định owner](../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-l02-c--đề-xuất-ranh-giới-đếm-dispatch-cho-sol-t06)

## Amendment W11-L02 C

Review `54d8b92` ghi **CONDITIONAL PASS** và yêu cầu F01–F03. Suite Campaign nối đường Java E1–E4 với proxy loopback. F02 kiểm kill/restart controller và replay grant cũ. F03 kiểm lỗi provider có usage hợp lệ. [Báo cáo F01–F03](W11-e2e-evaluation/test-plan-report.md#f01f03--targeted-integration) · [Runtime manifest offline](W11-e2e-evaluation/l02-c/runtime-manifest.json) giữ nguyên 15 canary Sol và 120 ô Product. T06/T07 live **NOT RUN**, matched **DEFERRED**, Gate D **NOT VERIFIED**.

[Root Requirements](../dev-plan/W11-e2e-evaluation/requirements.md#amendment-w11-l02-c) · [Detail Design](W11-e2e-evaluation/detail-design.md#amendment-w11-l02-c) · [Evidence](W11-e2e-evaluation/evidence.md#amendment-w11-l02-c) · [AC](W11-e2e-evaluation/acceptance-criteria.md#amendment-w11-l02-c) · [Test Plan/Report](W11-e2e-evaluation/test-plan-report.md#amendment-w11-l02-c) · [Minor ADR](../dev-plan/W11-e2e-evaluation/minor-adr.md#amendment-w11-l02-c)

## Phase 5.3.1 · T00 offline preflight

**BLOCKED tại `f39a5e7`.** Đã khóa ID, thứ tự và expected outcome của 15 attempt Sol. Parity E3/E4 và oracle **PASS** trên loopback. T00 chặn live vì thiếu guard campaign tại HTTP dispatch, rate card và hợp đồng cận token. Probe còn quan sát HTTP follow-up dù SDK đặt `maxRetries(0)`. T06/T07 live **NOT RUN**, matched **DEFERRED**, Gate D **NOT VERIFIED**.

[Root Requirements](W11-e2e-evaluation/requirements.md#phase-531--t00-offline-preflight) · [Detail Design](W11-e2e-evaluation/detail-design.md#phase-531--t00-offline-preflight) · [Evidence](W11-e2e-evaluation/evidence.md#phase-531--t00-offline-preflight) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-531--t00-offline-preflight) · [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-531--t00-offline-preflight) · [Minor ADR](W11-e2e-evaluation/minor-adr.md#w11-t00-01--guard-campaign-tại-http-dispatch) · [Plan](../dev-plan/W11-e2e-evaluation.md)

## Phase 5.2 · Full Regression và Static Analysis offline

**PASS** các suite offline trong phạm vi Phase 5.2 tại `599c1a2`. W11 Regression có 429 PASS, 0 FAIL, 0 SKIP. Backend `clean check bootJar` không filter có 808 PASS, 0 FAIL, 35 SKIP ở lượt chạy lại, sau lỗi CodeCache ở lượt đầu. Checkstyle/PMD main và test đều 0 vi phạm. Vitest 346/346, build FE, Node W11 metrics 6/6, E30 Python 18/18 đều PASS. Coverage toàn bộ FE **NOT RUN** vì thiếu dependency trong cache offline. Gate D **NOT VERIFIED**.

[Evidence](W11-e2e-evaluation/evidence.md#phase-52--full-regression-và-static-analysis-offline) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-52--full-regression-và-static-analysis-offline) · [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-52--full-regression-và-static-analysis-offline) · [Plan](../dev-plan/W11-e2e-evaluation.md)

## Phase 5.1 · T09 Final Integration offline

Owner **APPROVED** tại `599c1a2` và xác nhận Backend CI **PASS** ngày 28/12/2026.

**PASS** toàn bộ 15 dòng tích hợp bắt buộc trong ma trận. Chạy mới migration MySQL 1/1 và focused 3/3, 0 skip. Các ca còn lại dùng evidence đã đối soát tính tương đương. MAINT-01 đạt trong phạm vi T09. AC08 và Gate D còn **NOT VERIFIED** ở phạm vi nghiệm thu cuối W11.

[Root Requirements](W11-e2e-evaluation/requirements.md#phase-51--t09-final-integration-offline) · [Detail Design](W11-e2e-evaluation/detail-design.md#phase-51--t09-final-integration-offline) · [Evidence](W11-e2e-evaluation/evidence.md#phase-51--t09-final-integration-offline) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-51--t09-final-integration-offline) · [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-51--t09-final-integration-offline) · [Minor ADR](W11-e2e-evaluation/minor-adr.md#phase-51--t09-final-integration-offline) · [Plan](../dev-plan/W11-e2e-evaluation.md)

## Phase 4.3 · Product Budget Benchmark

Owner duyệt phương án C trên base `3c83c59`. Product offline **PASS 120/120**. C12 ghi nhận 12/12 và 3/3 lượt hiển thị draft đúng hạn theo hai cohort R01. Oracle **PASS 120/120**. Matched **NOT VERIFIED**, 120 ô matched và live **NOT RUN**. Kết quả chất lượng chỉ mô tả fixture scripted.

F01 của `06ac844` đã được sửa và tái tổng hợp từ raw trace. M1 v1 first-pass validity của E3 và E4 đều **NOT VERIFIED** (0/0, thiếu verdict đầu ở 24/24 lượt mỗi cấu hình). [Kết quả kiểm chứng F01](W11-e2e-evaluation/test-plan-report.md#test-report-f01)

F02 đã bổ sung các chỉ số M1–M6 v1 còn thiếu vào báo cáo Product. Tái tổng hợp 120 ô gốc và đối soát SHA-256 **PASS**. Owner **APPROVED** tại `b858f9d` ngày 28/12/2026. Phase 4.3 **CLOSED** trong phạm vi Product offline sau khi backend CI trên đúng SHA **PASS**. Các chỉ số thiếu capture giữ **NOT VERIFIED** và phép kiểm leak marker giữ **NOT RUN**. [Kết quả kiểm chứng F02](W11-e2e-evaluation/test-plan-report.md#test-report-f02) · [Backend CI](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52277107985)

[Root Requirements](W11-e2e-evaluation/requirements.md#phase-43--product-budget-benchmark) · [Detail Design](W11-e2e-evaluation/detail-design.md#phase-43--product-budget-benchmark) · [Evidence](W11-e2e-evaluation/evidence.md#phase-43--product-budget-benchmark) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-43--product-budget-benchmark) · [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-43--product-budget-benchmark) · [Minor ADR](W11-e2e-evaluation/minor-adr.md#phase-43--product-budget-benchmark) · [Plan](../dev-plan/W11-e2e-evaluation.md)

## Phase 4.2 · Matched budget audit và C12 · Chờ review

Đã audit các đường dispatch E1–E4 và ghi thiết kế cho ledger experimental. Trần model calls, trần tổng token và reservation trước dispatch còn **NOT VERIFIED**. Phase 4.2 ghi cận token theo adapter và giá trị cap. Hai ADR liên quan đã được hoãn tại Phase 4.3. Sửa `accountC12` để loại render âm khỏi số draft đúng hạn và giữ click trong mẫu số. Offline **PASS** C12 unit 6/6, Comparative product 41/41, budget product 17/17 và Regression 429/429. Live **NOT RUN**, Gate D **NOT VERIFIED**.

[Root Requirements](W11-e2e-evaluation/requirements.md#phase-42--matched-budget) · [Detail Design](W11-e2e-evaluation/detail-design.md#phase-42--thiết-kế-đề-xuất-cho-matched-budget) · [Evidence](W11-e2e-evaluation/evidence.md#phase-42--audit-matched-budget) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-42--matched-budget-và-c12) · [Test Plan/Report](W11-e2e-evaluation/test-plan-report.md#phase-42--matched-budget-audit-và-c12) · [Minor ADR](W11-e2e-evaluation/minor-adr.md#phase-42--matched-budget)

## Phase 4.1 · T06/T07 · Chờ review

Owner duyệt triển khai trên base `e27cc87` theo W11-01 A, W11-02 A, W11-03 A và R01. Hai lượt smoke **PASS 41/41** mỗi lượt, trùng 50 SHA-256. Probe Replan25–E4 và các kiểm tra đi kèm **PASS 30/30**. E3 overlap 0 ns cả hai lượt. E4 overlap 2.139.400 ns và 1.360.100 ns trên C01. Benchmark đầy đủ và canary live **NOT RUN**. Matched budget, PERF-01 và Gate D còn **NOT VERIFIED**. [Evidence](W11-e2e-evaluation/evidence.md#phase-41--comparative-harness-offline) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-41--t06t07-offline) · [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-41--t06t07-offline)

## Tổng hợp Phase 3 · Chờ final review

| Bước | Kết quả |
|---|---|
| 3.1 · T04 | **PASS 17/17** hành trình browser sau sửa UI. USAB-02 vẫn **FAIL** ở tiêu chí mã màu lớp học và việc làm theo quyết định W11-P3-01 B. [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-31--re-review-ui) |
| 3.2 · E30 | **PASS** factual grounding ở 4 mẫu. **NOT VERIFIED** EXPL-01 tổng thể vì thiếu bằng chứng người đọc tương đương. M10 chỉ báo cáo. T11 **COMPLETED_WITH_LIMITATIONS**. [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-32--e30-explanation-verification) |
| 3.3 · T05 | **PASS** PERF-02 local, 10/10 lượt chính dưới 500 ms, tối đa 55 ms. **PASS** instrumentation PERF-01 3/3 lượt offline. PERF-01 product **NOT VERIFIED**, 0/12 lượt C12. [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-33--t05-nfr-measurement) |
| 3.4 · T08 | **PASS** demo offline trên base `e0c02ed` đã được owner duyệt. WORKFLOW gặp HTTP 429 trên loopback trước candidate xác minh. W5 tạo Draft hợp lệ, UI hiển thị cảnh báo dự phòng, Apply tường minh, reload giữ Active. W5 từ chối đầu vào được tiêm lỗi và không publish revision. [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-34--t08-offline-fallback-demo) · [Evidence](W11-e2e-evaluation/evidence.md#phase-34--t08-offline-fallback-demo) |

Tại mốc Phase 3.4, T06, T07, T09 và live là **NOT RUN**. USAB-01 **NOT VERIFIED**. Gate D còn mở. [AC tổng hợp Phase 3](W11-e2e-evaluation/acceptance-criteria.md#phase-34--kết-luận-offline-phase-3)

## Lịch sử Phase 3

**Phase 3.3 · T05 NFR measurement · chờ review.** Base `aa98a38` được owner duyệt. PERF-02 **PASS** trên môi trường local, 10/10 lượt chính dưới 500 ms, max 55 ms. Instrumentation PERF-01 **PASS** 3/3 lượt offline. PERF-01 product **NOT VERIFIED**, 0/12 lượt C12 bắt buộc. USAB-02 **FAIL** theo ADR B. USAB-01 và EXPL-01 **NOT VERIFIED**. Live **NOT RUN**, Gate D còn mở. [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-33--t05-nfr-measurement) · [Evidence](W11-e2e-evaluation/evidence.md#phase-33--t05-nfr-measurement) · [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-33--t05-nfr-measurement)

**Phase 3.2 · E30 Explanation Verification · chờ review.** Trên base `aeda131`, đối chứng offline xác nhận 4 mẫu factual, 5 lượt đọc API và 4 bản hiển thị từ T04 sau UI fixes. **EXPL-01 tổng thể NOT VERIFIED** vì thiếu bằng chứng người đọc tương đương. Giữ M10 chỉ báo cáo và T11 **COMPLETED_WITH_LIMITATIONS**. Live **NOT RUN**, Gate D còn mở. [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-32--e30-explanation-verification) · [Evidence](W11-e2e-evaluation/evidence.md#phase-32--e30-explanation-verification) · [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-32--e30-explanation-verification)

**Phase 3.1 · T04 Browser E2E · chờ review.** Re-review UI từ `3e595bc` xử lý P3-F01, P3-F02, P3-F03 và P3-F05. T04 offline đạt **17/17**, FE đạt **346/346** và build PASS. Lưới tuần đã hiện khung bận thật. Owner chọn B cho W11-P3-01. Tiêu chí mã màu lớp/việc làm trong USAB-02 vẫn **FAIL** và Gate D còn mở. T05 trở đi và live **NOT RUN**. [ADR](W11-e2e-evaluation/minor-adr.md#w11-p3-01--phân-loại-lịch-bận-để-áp-dụng-mã-màu) · [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-31--re-review-ui) · [AC](W11-e2e-evaluation/acceptance-criteria.md#re-review-ui-trên-base-3e595bc) · [Evidence](W11-e2e-evaluation/evidence.md#phase-31--evidence-re-review-ui)

## Lịch sử Phase 2

**Phase 2 · Re-review R01–R04 · PASS · chờ final review.** Trên base `43f1be8`, Phase2 đạt 31/31 và Regression đạt 429/429, 0 skip ở cả hai suite. Archive đạt 5/5, gồm toàn bộ ca HTTP. Checkstyle và PMD đạt trên main và test. Gate D vẫn **NOT VERIFIED**. Live **NOT RUN**, Phase 3 chưa bắt đầu. [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-2--re-review-r01r04) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-2--re-review-r01r04) · [Evidence](W11-e2e-evaluation/evidence.md#phase-2--re-review-r01r04)

### Các lượt trước re-review

**Final verification sau F01–F04 · FAIL tại `597fd22`.** Phase1 đạt 66/66 và 30/30 trên hai schema, Phase2 đạt 31/31, Regression đạt 428/429. Cả ba suite có 0 skip. E11, E12, E28 và sáu ca deadline **PASS**. Regression còn một assertion Archive theo hợp đồng cũ. Checkstyle và PMD đạt trên mã chính, còn lỗi ở mã test. [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-2--final-verification-sau-f01f04) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-2--final-verification-sau-f01f04) · [Evidence](W11-e2e-evaluation/evidence.md#phase-2--final-verification)

[Kế hoạch đã duyệt](../dev-plan/W11-e2e-evaluation.md) · **Phase 2 chờ review**. Owner duyệt HEAD Phase 1 `ce97f8a` làm nền cho T02–T03 ngày 28/12/2026. [Kết quả và reproducer](W11-e2e-evaluation/test-plan-report.md#phase-2). E11 FAIL ở baseline Phase 2. [W11-F01 sau quyết định A](W11-e2e-evaluation/test-plan-report.md#w11-f01) đã sửa Generate, E11 và E12 PASS, 120/120 test offline đạt. [W11-F02 theo quyết định B](W11-e2e-evaluation/test-plan-report.md#w11-f02) đã sửa Apply và Discard, E28 PASS trong 65/65 lượt regression offline. Chưa kết luận Gate D. Browser, live và benchmark NOT RUN.

[W11-F04](W11-e2e-evaluation/test-plan-report.md#w11-f04) đã đóng theo **W11-P2-01 · APPROVED A**. WORKFLOW candidate validation và Final publication veto đều **PASS**. Integrated Review ACCEPT → invalid candidate → validator veto **PARTIALLY VERIFIED**.

## Tài liệu

1. [Root Requirements](W11-e2e-evaluation/requirements.md)
2. [Detail Design](W11-e2e-evaluation/detail-design.md)
3. [Evidence và kiểm kê Gate A–C](W11-e2e-evaluation/evidence.md)
4. [AC](W11-e2e-evaluation/acceptance-criteria.md)
5. [Test Plan / Report](W11-e2e-evaluation/test-plan-report.md)
6. [Minor ADR](W11-e2e-evaluation/minor-adr.md)
