# Evidence · W10

[Index](../W10-explanation.md) · [Plan baseline](../../dev-plan/W10-explanation/evidence.md) · [Test report](test-plan-report.md)

<a id="final-393a65a"></a>
> **Vị trí evidence sau khi chuyển ngày 27/12/2026.** Các lệnh bên dưới giữ đường dẫn tại thời điểm chạy. Tra bản cục bộ theo đường dẫn gốc trong `.tmp/evidence/W10/inventory.json` ở gốc repo. Ví dụ, `D:/w10-final-393a65a/` chuyển thành `.tmp/evidence/W10/w10-final-393a65a/`. Ảnh và log từ `%TEMP%` nằm trong thư mục con `temp/`. Các script đã đổi đường dẫn có bản gốc trong `_originals/`. Git bỏ qua thư mục này. Khi dọn `.tmp/`, cần giữ hoặc sao lưu riêng `evidence/`. [Kiểm tra sau khi chuyển](test-plan-report.md#archive-w10).

## Nghiệm thu sau R03 và R04 · 27/12/2026

[Gate và lệnh đã chạy](test-plan-report.md#final-393a65a) · [AC01–AC08](acceptance-criteria.md). SHA kiểm thử `393a65a4ca8b12c751cd22920b52a11c6b935be1`. Bản production cuối là `0aa86f21d6a537753731a8afa1eddf82b7b03418`. Cả hai có cùng cây `src/main` (`e6f3c6df3f966f41f1c16fa5f482a77fec8f3b10`). R04 chỉ sửa test. Các mục [R03](#f07-r03) và [T12](#phase3-gates) tại `bba7c1c` bên dưới là lịch sử trước sửa.

### F07 và watchdog

| Finding | Hồi quy tại `393a65a` | Bằng chứng |
| --- | --- | --- |
| R01 · `bba7c1c` | CLOSED · PASS | NEW_RAW, NEW_DIRECT, NEW_INVALID_AUDIT và NEW_SELF đều bị bác. [Kiểm tra rollback](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W10OverrideRejection.java) so trạng thái DB và planning_run trước và sau lệnh. |
| R02 · `bba7c1c` | CLOSED · PASS | [Ca mất origin](#f07-phase2) trả CHANGED. Chỉ đổi cách biểu diễn origin vẫn là NO_CHANGE khi publish và Apply. |
| R03 · `0aa86f2` | CLOSED · PASS | [ReplanIdentity.matchesPersisted](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanIdentity.java) đối chiếu ghép một lần trên Instant đã lưu. Hai ca thay ID và xóa origin, có và không còn BUSY, đều trả 409 STALE_PLAN tại service. ID tạm của provider vẫn hợp lệ sau ghép đúng. |
| R04 · `393a65a` | CLOSED · PASS | [PlanningWorkerRaceIntegrationTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java) thiết lập mock trước test và đọc Instant qua biến volatile. `watchdogExpiresAnotherRunWhileWorkerIsBlocked` đạt 3/3 ở lớp gốc, ReplanRunApiIntegrationTest và ReplanApplyIntegrationTest. |

**Đối chiếu NEW_ID với [lần FAIL](#f07-r03).** Cùng hai probe ngoài repo. SHA-256 của F07ClosureProbe giữ nguyên. Tra `F07_RESULT NEW_ID` trong `f07/check.log` và owner 12 trong `f07/db.tsv`. Cùng task 11, 10:01–11:01 UTC ngày 16/12/2026. Allocation 70 ở Active có logical ID 30 và audit 15. Allocation 71 ở Draft bị đổi sang ID 33 và xóa origin. Apply trả STALE_PLAN. Trước và sau đều có Active 43, Draft 44, version 5, 0 receipt closure, 0 ack và 2 audit. Cả sáu ca bị bác đều giữ nguyên trạng thái theo dõi. VALID đổi Active từ 19 sang 20, xóa Draft và ghi một receipt cùng một ack.

### Dữ liệu kiểm thử

Thư mục cục bộ `D:/w10-final-393a65a/`. Mỗi lượt dùng một MySQL 8.4.13 riêng trên loopback, UTC, schema `app_test`, performance_schema bật, general log tắt và trống khi bắt đầu. Xem `run.log` và `server.log` trong từng thư mục.

| Lượt | Cổng | UUID |
| --- | ---: | --- |
| f07 | 62459 | `2329436c-01df-11f2-a325-00155d22f7a7` |
| t10 | 63392 | `71f322af-01df-11f2-8ce6-00155d22f7a7` |
| final | 51716 | `d8bb82cc-01df-11f2-a9e4-00155d22f7a7` |

- **T10.** Lock tạo trước Gradle có SHA-256 `F1ABEBD7463C18D3191158EDE8726FD36922C44C175B065EDE4ED516A3E6492B`, khớp byte với capture cũ và khớp [lock repo](e30/corpus-lock.json) sau chuẩn hóa xuống dòng. Cây `src/test/e30` giữ SHA `56bcc977a5d6e4e4d5fc9dd7ead176c6fa338894`. `t10/report.json` khớp [report trong repo](e30/report.json) sau parse, gồm từng case và nhóm.
- **T10.** `t10/verify.log` đối chiếu 416 GET trong XML theo endpoint, mẫu và HTTP với `t10/final/side-effects.jsonl` (SHA-256 `78ED507900B7CA7ABADC8026DFF3BB40FAD46E6D225875B9541DF91FFC2DE003`). File có 413 GET chính, 3 GET đối chứng và 22 bản ghi cặp so sánh. Hai manifest trước và sau chấm khớp 182/182 file.
- **T12.** `final/verification.log` đối chiếu XML với bộ 790 lượt tại `bba7c1c`, gồm cả các ca SKIPPED. JAR trong `final/build/libs/` có SHA-256 `7F77361200052EBB65C8A547A632B029A8F8323E9F6F70AFB13BB85B9CB1E08A`. Báo cáo XML và HTML tại `final/build/reports/{tests,checkstyle,pmd,jacoco}/`.

<a id="f07-r03"></a>
## Phase 3/3 · R03 · FAIL tại Apply REPLAN · 27/12/2026

**Blocker [AC02–AC03](acceptance-criteria.md#f07) tại `bba7c1c`.** [D2.1](../../dev-plan/W10-explanation/detail-design.md) yêu cầu kiểm đúng ID sau khi server ghép phiên và đối chiếu origin trước khi đổi Active. Khi đổi logical ID trên nháp và đồng thời xóa origin, Apply vẫn dùng miễn trừ BUSY của ID cũ. Các ca [R01–R02](#f07-phase2) tiếp tục đạt.

**Tái hiện với dữ liệu mô phỏng.** [Lệnh và XML](test-plan-report.md#phase3) nằm ở `D:/w10-p3-bba7c1c/f07/`. Probe ngoài repo kế thừa [PlanningWorkerRaceIntegrationTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java). Chạy MySQL riêng, UTC. Đây là kiểm thử nháp bị sửa trực tiếp trong DB. Không có bằng chứng người dùng có thể thực hiện sửa đổi này qua API.

1. Tạo và Apply lịch RULE_BASED. Thêm ONE_OFF trùng phiên đầu. Ghim rồi bỏ ghim qua MockMvc, mỗi lần nhận 409, xác nhận bằng fingerprint vừa trả về và nhận 200. Lấy phiên chưa ghim còn ở tương lai. Hai lần xác nhận tạo hai audit khác nhau.
2. Tăng nhu cầu từ 120 lên 180 phút, tăng input version, capture REPLAN. Candidate giữ hai phiên cũ với ID provider giả và thêm 60 phút ngày kế tiếp. Verifier hợp lệ. Worker publish ghép đúng ID 21, raw 60 trên allocation 61, nháp 28. Danh sách exactBusyOverrides trong snapshot live chỉ chứa ID 21 cho khung giờ này.
3. Ngoài giao dịch Apply, tạo study_session 24 cùng owner và plan. Trên allocation 61, chỉ đổi logical_session_id thành 24 và override_origin_allocation_id thành null. Giữ task 7, ngày 16/12/2026, 10:01–11:01 UTC, pinned false. Block 7 vẫn phủ phút 601–661. ID 24 không có audit trực tiếp hoặc origin.
4. Gọi `commands.apply(7, 7, 28, "\"input-5\"", "closure")`. Kỳ vọng từ chối và giữ nguyên trạng thái. Thực tế lệnh thành công. Assertion tại `src/F07ClosureProbe.java:86` thất bại vì không nhận ngoại lệ. Đọc lại sau giao dịch và đối chiếu `db.tsv` thấy receipt lưu response_status 200. Đây là giá trị trong DB, không phải HTTP đo tại controller Apply.

| Giá trị | Trước Apply | Sau Apply |
| --- | ---: | ---: |
| Active / Draft | 27 / 28 | 28 / null |
| input_version | 5 | 6 |
| Receipt có khóa closure / dòng weekly_replan_signal_ack | 0 / 0 | 1 / 1 |
| Số audit của owner / audit trực tiếp trên 61 | 2 / 0 | 2 / 0 |

**Đối chứng trên các owner độc lập.** VALID giữ đúng ID và raw, Apply thành công. CLEAR chỉ xóa raw và NEW_ID_KEEP_RAW chỉ đổi ID đều trả STALE_PLAN. OTHER_BLOCK đổi block trong audit, OTHER_INTERVAL đổi đầu khoảng bận, SHIFT giống NEW_ID nhưng dời đầu phiên thêm một phút, đều trả PLAN_INVALID. Năm ca bị bác giữ nguyên các giá trị theo dõi. Các ID trong bảng chỉ thuộc NEW_ID.

**Đối chiếu mã.** [ReplanApplyValidation](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanApplyValidation.java#L76) kiểm sameProvenance khi còn cùng ID. Phiên editable cũ được phép biến mất. ID mới qua [semantic](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanApplyValidation.java#L116) khi raw và origin hiệu lực đều null. [PlanningCommandService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningCommandService.java#L167) đưa các ID đã lưu qua verifier. Nhánh exactBusyOverrides của [PlanningSnapshot](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningSnapshot.java#L45) so task, giờ và cờ, thiếu đối chiếu ID. Vì vậy [PlanningEngine](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/engine/PlanningEngine.java#L135) bỏ kiểm tra unavailable cho phiên thay thế. Ở bước publish, ID tạm của provider được [ReplanIdentity.match](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanIdentity.java#L54) ghép lại. R03 nằm ở bước Apply nháp đã lưu.

**Phạm vi bằng chứng.** `src/TupleF07ClosureProbe.java` kiểm resolver bằng repository mock. `src/F07ClosureProbe.java` kiểm 7 giao dịch, SHA-256 `972A9578D363F41F284E07319B6671CA1930EB07A89DD3B7F2D3EBC9D19E1EC6`. Tra `F07_RESULT NEW_ID` trong `build/test-results/test/TEST-com.uit.se.doan2.edumate.F07ClosureProbe.xml` và dòng owner 7, allocation 61 của `db.tsv`. Không thêm ca vào E30 hay sửa mã ứng dụng.

<a id="phase3-gates"></a>
## Phase 3 · Đối chiếu T10 và T12

**T10 cần chạy lại.** So với `5a5c761`, Phase 2 sửa sáu file production ở đường capture → kiểm base → ghép ID → phân loại → ghi nháp → Apply. Matrix REPLAN và lịch sử T04 đi qua các bước này. [Capture trước](#t10-final) có giá trị cho phiên bản trước. [Lượt mới](test-plan-report.md#phase3) tại `bba7c1c` không ghép artifact từ lượt trước.

- **PASS.** `D:/w10-p3-bba7c1c/t10/`, MySQL 8.4.13 cổng 64431, UUID `56a6d51d-01cc-11f2-bd27-00155da5f7b7`. General log tắt và trống lúc bắt đầu. `final/corpus-lock.json` tạo trước Gradle khớp từng byte với lock cục bộ cũ, SHA-256 `F1ABEBD7463C18D3191158EDE8726FD36922C44C175B065EDE4ED516A3E6492B`. Khớp [lock repo](e30/corpus-lock.json) sau chuẩn hóa xuống dòng.
- **PASS.** `report.json` mới bằng toàn bộ [JSON trong repo](e30/report.json) sau parse, kể cả từng case, nhóm, mẫu số và trạng thái. Giữ file hiện có. `verify.log` đối chiếu XML với 438 dòng `final/side-effects.jsonl` mới, SHA-256 `AD25F1ADDC116FD9BADA31C2111A7EBCB48798ED17F7FC9F1D383A3D4D1CB557`. Hai danh sách `before.sha256` và `after.sha256` khớp đủ 182 file. R03 là ca âm ngoài corpus.

**T12 FAIL.** Cả hai lượt đầy đủ có cùng ngoại lệ Mockito `WrongTypeOfReturnValue`, thông báo `FixedClock cannot be returned by instant()`. Stack trace đi từ [test watchdog dòng 306](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java#L306) khi tạo owner thứ hai tới [owner dòng 178](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java#L178). Test thiết lập lại clock dùng chung sau khi worker đã vào strategy. Lớp gặp lỗi thay đổi giữa hai lượt. Lỗi xảy ra trước assertion về hết hạn. Chưa xác nhận có lỗi watchdog ở production hoặc xác định nguyên nhân cạnh tranh cụ thể.

Tra `D:/w10-p3-bba7c1c/{final,recheck}/build/test-results/test/` và [bảng kết quả](test-plan-report.md#phase3). JAR hai lượt có cùng SHA-256 `49C40930F0E20EE0A50A3C0A7F48B8C4DEC7F353C38962D77021B6D28EB2E537`. Không dùng JAR hoặc báo cáo JaCoCo của mốc cũ để kết luận gate hiện tại đạt.

<a id="f07-phase2"></a>
## F07 · Phase 2/3 · 27/12/2026

Đối chiếu [D2.1 đã duyệt](../../dev-plan/W10-explanation/detail-design.md), [implementation](detail-design.md) và [AC02–AC03](acceptance-criteria.md#f07). Baseline dùng production tại `0097a96` cùng test âm mới. [Báo cáo](test-plan-report.md#f07-negative) ghi các lượt thất bại và lượt cuối.

| Finding | Trạng thái Phase 2 | Bằng chứng |
| --- | --- | --- |
| R01 · Override trên allocation ngoài base | **FIXED · PASS tích hợp** | [W10OverrideRejection.apply](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W10OverrideRejection.java) tái hiện Apply chấp nhận NEW_RAW và NEW_DIRECT. Sau sửa, cả hai trả 409 STALE_PLAN. NEW_SELF và NEW_INVALID_AUDIT cũng bị bác. |
| R02 · Thiếu origin trong so sánh publish | **FIXED · PASS hộp trắng và hồi quy NO_CHANGE** | [unmatchedSlotCannotInheritAnAuditFromTheSameTime](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/planning/service/ReplanPublishDecisionTest.java) trước trả NO_CHANGE, sau trả CHANGED. [f07NegativeNoChange](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/ReplanApplyIntegrationTest.java) xác nhận đổi biểu diễn vẫn là NO_CHANGE tại publish và Apply. |
| F07 · Liên kết sai và rollback | **PASS 18/18** | 6 kiểu lỗi × 3 giao dịch. Publish sửa base sau capture. Apply và Archive and Apply sửa nháp đã tạo. Lỗi đọc dùng spy ở repository audit theo đúng owner và allocation. |

**Giới hạn R02.** Ca hộp trắng đặt start đúng cutoff nhưng để danh sách protected rỗng, nên dòng cũ không thể ghép editable. [PlanningSnapshotService.classifySessions](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningSnapshotService.java) đưa dòng trong tuần có start ≤ now vào protected. Verifier giữ protected và [ReplanIdentity](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/ReplanIdentity.java) ghép lại dòng đó. Không tái hiện phân loại sai bằng snapshot production hợp lệ. Test hộp trắng dùng origin tường minh đã cho, đường worker dùng resolver trên base live.

**Đối chứng DB.** MySQL riêng từng lượt, ID không so ngang giữa hai DB. Tại baseline, owner giả lập 14 và 15 có Active lần lượt 38 và 41, Draft null, mỗi owner thêm một receipt `f07-reject` và một ack. Dưới đây là dữ liệu lượt cuối từ `green2-r01-state.tsv`, đối chiếu `green2.tsv` và assertion trước/sau của helper.

| Case | Owner | Allocation và dữ liệu giả mạo | Base = Active | Nháp đã publish = Draft | Receipt mới / ack |
| --- | ---: | --- | ---: | ---: | ---: |
| NEW_RAW | 34 | 670 → 672 có audit đúng tuple ở revision cũ | 190 | 191 | 0 / 0 |
| NEW_DIRECT | 35 | 680 có audit trực tiếp 46 | 193 | 194 | 0 / 0 |
| NEW_INVALID_AUDIT | 36 | 689 có audit 48, fingerprint dài 3 | 196 | 197 | 0 / 0 |
| NEW_SELF | 37 | 698 → 698 | 199 | 200 | 0 / 0 |

Mỗi nháp REPLAN có một tín hiệu ONE_OFF chưa xử lý. Helper chụp DB sau khi gieo dữ liệu sai, trước lệnh được thử. Sau từ chối, đọc lại plan, revision, logical session, allocation, audit, receipt, watermark, tín hiệu, input version, course, task và run. Guard queue của test kế tiếp có thể chuyển run đang chạy thành STALE. So sánh rollback dùng dữ liệu ngay sau lệnh. SQL giả mạo chỉ ở test. Các thay đổi runtime dùng repository interface hiện có.

## F07 · Phase 1/3 · 27/12/2026

Từ baseline `a7f705b`, [F07NormalConfirmation](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java) giữ hai ca RULE_BASED đi thẳng vào REPLAN. [ReplanApplyIntegrationTest.f07OverrideHistory](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/ReplanApplyIntegrationTest.java) chỉ thêm 16 tổ hợp còn thiếu. Xem [lệnh, kết quả và giới hạn](test-plan-report.md#f07-positive).

[W10OverrideHistory](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W10OverrideHistory.java) đối chiếu từng revision với phiên ban đầu và audit của lần xác nhận B hoặc C. Truy vấn test ghép theo owner và allocation được tham chiếu trực tiếp. Khi raw null, chỉ audit trên chính allocation mới cho origin hiệu lực. Kiểm riêng khóa chính audit, toàn bộ hàng audit theo owner, source, JSON, logical ID, task, thời gian, pinned và lịch sử giải thích. [Helper Archive](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W10ArchiveContinuityAssertions.java) dùng chung bước tạo môn và thêm phiên bằng thao tác tay.

## T12 · Đối chiếu tại b94c32b ngày 27/12/2026

[Gate cuối](test-plan-report.md#t12-final) thay thế trạng thái kiểm tra tĩnh và hồi quy tại các mốc cũ. [AC02–AC03](acceptance-criteria.md#f07) phân biệt kiểm chứng ở từng lớp với kết quả tích hợp. Các điểm đối chiếu nằm dưới [thư mục test Java](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/).

| Bằng chứng | Phạm vi |
| --- | --- |
| E30ManualHistoryIntegrationTest.sourceAndOverride, PlanningWorkerRaceIntegrationTest.F07NormalConfirmation | Ba nguồn qua sửa tay, ghim, bỏ ghim, xác nhận lại và Apply. Nhánh bỏ ghim ở F07 đi qua hai vòng REPLAN/Apply và Archive. Nhánh protected kiểm ghim sau khi đồng hồ qua giờ bắt đầu. |
| planning/service/OverrideOriginTest, E30OverrideNegativeTest, ReplanApplyOriginNoChangeTest | Kiểm resolver, audit thiếu hoặc thừa, tuple sai, fingerprint, liên kết tự trỏ và validateChange. Dùng mock. |
| ReplanApplyIntegrationTest.changedProtectedMetadataRejectsApplyWithoutSideEffects, ArchivePreparationIntegrationTest.failureDuringTaskArchiveRollsBackBothWeeksAndReceipt | Thay reason_facts và lỗi khi archive task. Không thay riêng override_origin_allocation_id trên nháp hợp lệ. |
| PlanningQueryIntegrationTest, W10ReadSideEffectIntegrationTest, [OpenAPI](../../../../BE/EduMate/EduMate/src/main/resources/openapi/w10.json), [client](../../../../FE/src/services/planningApi.ts) | Kiểm API sinh thực tế, truy cập hai GET và đọc hai ví dụ hợp đồng qua parser. |

**Tái sử dụng tại b94c32b.** Khi đó mã ứng dụng không đổi từ `086c6b0`, FE không đổi từ `b1ae7e0`. So với `3f0802f`, thay đổi backend runtime duy nhất là từ chối ID plan/revision không dương, đã kiểm tại T06. Dùng T08 cho thao tác trên ID hợp lệ và đối chiếu view với DTO. [Phase 3](#phase3-gates) đánh giá lại T10 sau thay đổi production.

<a id="t10-final"></a>
## T10 · Capture trước Phase 2 ngày 27/12/2026

**PASS M01–M09.** [Báo cáo và lệnh](test-plan-report.md#t10-final) · [Lock 48 mục](e30/corpus-lock.json) · [JSON evaluator](e30/report.json). Bản JSON trong repo giữ nguyên dữ liệu, dùng UTF-8 không BOM và LF. Nhãn M10 do evaluator gán cố định. Số liệu 85 lượt legacy đã được đối chiếu với manifest và kết quả từng slot.

- Mã nguồn nền `086c6b0` cùng [thay đổi đo GET T04/F07](detail-design.md) trong commit kết quả. Thư mục cục bộ `D:/e30t10-086c6b0/`. Hai server MySQL 8.4.9 độc lập đã dừng. Lượt đầu dùng cổng 57941, các file `capture/`, `baseline.json`, `baseline-xml/`, `run.log` chỉ để đối chiếu.
- Lượt tính điểm dùng `127.0.0.1:50780/app_test`, UUID `4497dee8-0182-11f2-b0f6-5af9243492c6`. General log tắt và trống trước đo. Xem `final.log`, `build/test-results/test/`, `final/`, `report.json` và `verify.log`. SHA-256 của lock cục bộ (CRLF) tạo trước capture là `F1ABEBD7463C18D3191158EDE8726FD36922C44C175B065EDE4ED516A3E6492B`. Git chuẩn hóa sang LF, SHA-256 của bản trong commit là `DA931ED23FB24266B09143E6AA800EC658E9CBF3710FCD344DB0128769807353`. Đã so khớp từng byte sau chuẩn hóa.
- [Bộ chấm](../../../../BE/EduMate/EduMate/src/test/e30/evaluate.py) kiểm manifest, khóa đọc, cặp và bằng chứng theo case. [Phép đo GET](../../../../BE/EduMate/EduMate/src/test/e30/side_effects.py) đọc `final/side-effects.jsonl`, SHA-256 `40CFA3770F38A17D247BB8836D99442CA2FD638C28210366D6F17A6519599AF1`. Danh sách hash của 182 file trong `before.sha256` và `after.sha256` giống nhau.
- Log test và đối chứng gồm `python.log`, `history.log`, `summaries.log`, `controls.log`. Kiểm tra tĩnh **FAIL**, xem `static.log`. Full regression gate **NOT RUN**. Runner, log, XML và capture thô nằm cục bộ.

## Bằng chứng các lượt trước

- **Capture T09 trước T10 · 27/12/2026.** [Kết quả và lệnh](test-plan-report.md#e30-t09) dùng một lock mới tại `D:/e30t09/capture/corpus-lock.json`. [Oracle D6](../../../../BE/EduMate/EduMate/src/test/e30/summary_evidence.py) so từng giá trị, khóa revision và số truy vấn. [Replay](../../../../BE/EduMate/EduMate/src/test/e30/check_history.py) xóa hoặc sửa từng quan sát trên bản sao tạm. [Phiếu đọc bộ B](t11/phieu-doc-mu-b.md) và [mapping riêng cho owner](t11/mapping-rieng-b.md) tách khỏi [điểm bộ cũ](t11/ket-qua.md).
- **E30 lịch sử · 26/12/2026.** [Báo cáo F08, T03, T04](test-plan-report.md#e30-history) ghi các lượt tập trung trên MySQL cô lập. [Manifest Java](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/E30CorpusManifest.java) và [bộ chấm](../../../../BE/EduMate/EduMate/src/test/e30/evaluate.py) khóa case và slot trước khi đọc. Ba gap chỉ được bỏ khỏi báo cáo của capture có đủ bằng chứng tương ứng. [Đối chứng](../../../../BE/EduMate/EduMate/src/test/e30/check_history.py) dùng bản sao tạm để kiểm trường hợp thiếu và sai dữ liệu.
- **Đã quan sát:** Chrome headless với dữ liệu sinh viên và công việc mô phỏng trên API thật. Backend snapshot W10 tại loopback `18281`, Vite tại `15181`, MySQL container `edumate-w10-browser-db` tại `13341/edumate_w10_browser`; không dùng container W9.
- **Artifact cục bộ:** `%TEMP%/w10-browser.cjs`, `%TEMP%/w10-browser-evidence/result.json` và ảnh cùng thư mục. Không lưu token hoặc mật khẩu trong artifact kết quả. Đây là file tạm cục bộ, không phải artifact đã phát hành.
- **Giới hạn:** Browser Network ghi nhận request từ trang; phép đo này không chứng minh không ghi DB hay không gọi provider. Hai tuần trong fixture có hai plan/revision; không suy ra đã kiểm mọi dạng lịch sử hoặc cả hai đầu tuần.
- **Bằng chứng kiểm thử:** Gate backend ngày 25/12 PASS trên MySQL portable cô lập sau lượt Docker bị chặn; T06/T09, T08 và migration có lệnh, trạng thái và giới hạn tại [Test Report](test-plan-report.md). Kết quả portable không xác nhận Docker đã hồi phục. Artifact browser cuối `%TEMP%/w10-browser-extra-evidence/result.json`, Vite `15182`.
- **Review độc lập, phạm vi hẹp:** Không phát hiện blocker cụ thể trong phần code được rà về D2.1 manual/archive, zone gốc, DST, legacy và điều kiện bằng chứng. Các truy vấn trong planning được rà đi qua repository interface. Đây là review tĩnh, không chạy Gradle hoặc browser và không xác nhận toàn bộ E30 hay AC.
- **Kết luận sau T12** tại [trạng thái AC](acceptance-criteria.md).

## Lịch sử các mẫu E30 · 25/12/2026

Đây là chỉ mục các lát cắt đã chạy, **không phải** danh sách corpus thống nhất được khóa trước khi chạy. Đơn vị và kết quả chi tiết theo [Test Report](test-plan-report.md) và [định nghĩa T10/T11](../../dev-plan/W10-explanation/test-plan-report.md); không cộng các mẫu ở các hàng thành một mẫu chung. Các ID owner/plan/revision/logical được test tạo động theo từng lần chạy; chưa có bảng khóa D1 và manifest ID cố định cho toàn corpus, nên **UNKNOWN** khi cần ghép liên lượt hoặc đếm quyết định gốc duy nhất toàn cục.

| Nhóm fixture và nguồn | Mẫu riêng, artifact và giới hạn |
| --- | --- |
| Matrix strategy/mode/outcome: [test](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/E30StrategyMatrixIntegrationTest.java) | 20 tổ hợp `DETERMINISTIC/WORKFLOW/SINGLE_AGENT/MULTI_AGENT`, GENERATE/REPLAN và SUCCESS/FALLBACK/PARTIAL theo `CsvSource`; 50 lượt đọc allocation gồm 30 mới và 20 bản sao, thêm 20 lượt đọc gốc tạo 20 cặp, 20 summary. Ledger M06: 180 mệnh đề, 0 thiếu căn cứ trong mẫu một task/một ngày UTC; artifact `%TEMP%/w10-m06-ledger-20261225`, [XML matrix](D:/w10-m06-build/test-results/test/TEST-com.uit.se.doan2.edumate.E30StrategyMatrixIntegrationTest.xml). AI dùng strategy double; không suy toàn bộ writer hay corpus. |
| Native GENERATE và REPLAN: [test worker](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningWorkerRaceIntegrationTest.java) | GENERATE có ba strategy WORKFLOW/SINGLE_AGENT/MULTI_AGENT, mỗi ca hai allocation và GET oracle; REPLAN có workflow success/fallback, SINGLE/MULTI success và SINGLE partial trong lát cắt đã báo cáo. Provider scripted/loopback; số allocation và khóa D1 tách riêng cho mọi ca REPLAN là **UNKNOWN**. [XML focused GENERATE](C:/Users/Admin/AppData/Local/Temp/w10-combined-focused-xml/TEST-com.uit.se.doan2.edumate.PlanningWorkerRaceIntegrationTest.xml); kết quả và giới hạn REPLAN tại [report](test-plan-report.md). |
| Manual: [test manual](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/E30ManualHistoryIntegrationTest.java) | Một chuỗi ADD → PATCH cùng slot sau đổi đầu vào → REPLACE task; fixture đơn, không đại diện toàn bộ T03. [XML focused](C:/Users/Admin/AppData/Local/Temp/w10-combined-focused-xml/TEST-com.uit.se.doan2.edumate.E30ManualHistoryIntegrationTest.xml). |
| [Legacy và bản sao](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/E30CopyHistoryIntegrationTest.java) | Bốn loại `NULL/INCOMPLETE/MISMATCH/VALID`, mỗi loại gốc và một bản sao. Có 8 GET, trong đó 6 insufficient và 2 grounded. Lượt đó chưa bao phủ mọi vòng copy, Archive hoặc DST. XML cũ dưới `D:/w10-portable-8413/build/` không còn tại đường dẫn đã ghi. [XML Phase 3](D:/w10-p3-bba7c1c/recheck/build/test-results/test/TEST-com.uit.se.doan2.edumate.E30CopyHistoryIntegrationTest.xml) ghi riêng 10/10 đạt ở lần chạy mới. |
| Summary đồng hạng: [test GET](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/E30CopyHistoryIntegrationTest.java) | Một fixture hai task/hai ngày đồng hạng, một GET revision với oracle chính xác; không cộng vào 180 mệnh đề matrix. XML cùng full gate ở hàng legacy; không chứng minh toàn T09. |
| Bảo mật và side effect: [test T06](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W10ReadSideEffectIntegrationTest.java) | 8 request âm M07; Q có 11 GET explanation, M08/M09 quan sát 0/11; 10 GET revision đo riêng 0/10. [XML](D:/w10-t06-build/test-results/test/TEST-com.uit.se.doan2.edumate.W10ReadSideEffectIntegrationTest.xml). Đây là mẫu request, không phải mẫu S hay G của matrix. |
| Đối chứng âm: [test đối chứng](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/E30CopyHistoryIntegrationTest.java), [rubric](../../dev-plan/W10-explanation/test-plan-report.md) | M02 0/1, M05 0/1 và M10 thiếu 1/1 là ba fixture cố ý làm hỏng, báo riêng, **không** tính vào corpus chính; N được xác định từ đường GENERATE độc lập với facts. |
| T11 · [Phiếu đọc mù](t11/phieu-doc-mu.md) và [mapping riêng cho owner](t11/mapping-rieng.md) | **COMPLETED_WITH_LIMITATIONS** · [Bản chép, SHA-256 nguồn và M11](t11/ket-qua.md). Hai phiếu, một người độc lập. Chưa đủ bằng chứng về native fallback/rescue và các dạng tóm tắt trong bộ đọc. |

Các lượt kế thừa, retry và chạy lại không tạo fixture độc lập mới. Ngày 25/12 chưa có manifest đầy đủ để gộp các hàng trên. [Capture cuối T10](test-plan-report.md#t10-final) dùng lock riêng.

### T02 · Native fallback và worker rescue · 26/12/2026

Hai fixture native fallback và PARTIAL rescue đi qua persistence và GET giải thích. Xem [báo cáo T02](test-plan-report.md#t02-native) để tra lệnh, phạm vi và đường dẫn capture.
