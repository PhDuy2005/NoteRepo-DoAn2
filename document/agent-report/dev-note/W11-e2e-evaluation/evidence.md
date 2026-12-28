# Evidence · Kiểm kê tại 19377bd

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
