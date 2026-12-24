# Test Plan / Report · W10

[Index](../W10-explanation.md) · [AC](acceptance-criteria.md) · [E30 gốc](../../../approved-application-docs/system-design/07-evaluation-strategy.md) · [D1–D6](detail-design.md)

## Test Plan

Chỉ thực hiện sau khi đủ hai điều kiện tại [chỉ mục](../W10-explanation.md). T01–T12 và M01–M11 **NOT RUN**.

MySQL test riêng, JVM UTC, clock cố định, hai sinh viên A/B và tài khoản thiếu quyền. FE dùng API thật ở T08. Dùng dữ liệu giả lập, không lưu token, prompt hoặc nội dung cá nhân. Lưu seed, build, zone, mode, chiến lược yêu cầu, provenance và outcome thực tế, ảnh chụp đầu vào, dòng trước/sau và mapping theo D1. Tạo expected độc lập từ fixture và phép tính thời gian, không dùng chính renderer làm đáp án.

| ID | Kịch bản và kết quả phải đối chiếu |
| --- | --- |
| T01 | Unit D3. Phiên 19:00–20:00 hạn 22:00 cùng ngày có 60 phút và còn 120 phút. Thử hạn bằng cuối phiên, sau hạn, lệch ±30 giây, qua ngày, offset và DST, 04:59/05:00, 11:59/12:00, 17:59/18:00, ANY, null, false. Dùng snapshot gốc sau đổi zone. Kiểm JSON v1 round-trip DB, thiếu từng khóa, sai int, overflow, version không hỗ trợ, null, legacy có và thiếu căn cứ, mã lạ, sai owner gốc, task, ID, interval, phút, zone, matched, mã lặp và text giả. Không hỏng phiên kế bên. |
| T02 | GENERATE tuần đủ điều kiện chưa có Active Plan → đọc nháp, kiểm ID thật và v1 đúng nguồn → Apply. Dùng khóa mới gọi GENERATE cùng tuần → 409 REPLAN_REQUIRED, không sinh run hay revision. Kiểm riêng race Active xuất hiện trước publish. REPLAN tuần hiện tại giữ phiên ghim, đang diễn ra, đã check-in, legacy null và override. Khớp editable một lần, task hoặc giờ khác nhận ID mới, phiên bù không chiếm ID lịch sử. Đổi JSON hoặc tráo origin phải trượt Apply. Kiểm no-op, rỗng, partial-capacity và destructive zero theo W9. |
| T03 | Trên draft hợp lệ và active, thêm tay, dời cùng task, đổi độ dài, đổi task cùng giờ, sửa quá khứ đủ điều kiện và dời lịch sử sang tương lai. Đối chiếu W7-01, D-09 và D2. Với nguồn AI, RULE_BASED và MANUAL, đổi sở thích tối → sáng, đổi hạn rồi ghim, bỏ ghim, PATCH cùng giờ và sửa dòng khác. So ID, source, JSON, câu, origin trước/sau. Dòng đổi giờ có quyết định và dữ kiện mới. Thử trùng lịch bận, từ chối, xác nhận, đổi ghim, fingerprint cũ bị từ chối, xác nhận lại, copy rồi Apply. Kiểm audit mới đúng pinned, không chuyển quyền sang phiên khác. |
| T04 | Gieo lịch trước W10 gồm legacy null, MANUAL_EDIT, PRESERVED_PIN, JSON sai, bộ cũ hợp lệ, protected, editable, audit và course khác sẽ archive. Đổi hạn, buổi và zone hợp lệ. Hai lần Replan thay đổi dòng khác → Apply, sau đó chuẩn bị nháp Archive → Archive and Apply có xác nhận và đọc mọi bản. Kiểm từng tuple và JSON lưu kể cả null theo D2.1. Dòng bị loại trả 404 ở bản mới và vẫn đọc được ở bản gốc. Bản giữ R1 không đổi câu. Lặp Archive trên course khác, thử replay và tuần trống hợp lệ. Lặp với v1 và bản trộn mới/cũ. |
| T05 | Kiểm mẫu tự động gồm 19/20/60/61 từ, 0/1/2/3 câu, dấu cách Unicode, giờ, số và dấu chấm. Đối chứng câu thủ công, đúng hạn, khớp buổi, khác hạn, bằng hạn khác importance và bằng cả hai. Đảo thứ tự, thêm task có nhiều phút hơn và chèn lý do so sánh từ provider. D3 không xuất phát biểu so sánh từ các tín hiệu đó. |
| T06 | MockMvc, MySQL và OpenAPI sinh thực tế. Kiểm mọi hàng D4, cả PROFILE_REQUIRED, path chứa allocationId khác logical ID, cùng ID ở hai revision, draft stale, historical, sai tuần, ghép chéo plan/revision/session, B đọc A và tài khoản thiếu role. So header owner với version snapshot khác nhau. Đọc lặp cả hai dạng 200, cả hai GET, kiểm schema và ví dụ, không rò dữ liệu. Thu SQL trace cả transaction, so DB trước/sau và spy provider. |
| T07 | Vitest cho planningApi, panel, Planner và Calendar. Giả envelope thô, thiếu header, statusCode lệch, sai ID, enum, trường thừa, text HTML, text null, factors rỗng hoặc trùng, sai thời điểm và null sai nhánh. Tiêm raw text, rationale và reasonFacts có chuỗi đánh dấu. Xác nhận chỉ hiện text API hợp lệ. Kiểm loading, thiếu bằng chứng, offline, retry, 400/401/403/404/500, A về sau B, đóng rồi mở cùng ID, đổi tuần, Apply, logout. Thử revision thiếu/null/sai kiểu/trên 100 từ và parser cũ đọc DTO mới. |
| T08 | Trình duyệt desktop và mobile qua API thật. Từ /planner mở nháp → “Tại sao?” → đóng → Apply có xác nhận → /calendar mở phiên. Kiểm cả hai đầu tuần bằng cùng revision và hai revision khác nhau, điều hướng bàn phím, Escape, focus, form chưa lưu, tràn chữ, thiếu chứng cứ và retry. Kiểm Network không tải hàng loạt hay ghi khi xem. Lưu ảnh che dữ liệu, ID và request tương ứng. |
| T09 | Test D6 trên nháp, active và lịch sử. Tạo 5 phiên 240 phút, ba ngày 60/120/60, task A 150 phút qua ba phiên, B 90 qua hai, hai phiên sát hạn. Kiểm mẫu D6, bằng 0 và 24h, quá 24h một giây, sau hạn, ngày và task đồng hạng, một phiên, tuần rỗng, qua nửa đêm, thiếu zone, thiếu hạn, null facts, task archive, bản archive bỏ hết, trùng ID, 100/101 từ. Đảo thứ tự, cập nhật task, check-in, đổi profile và đọc lại cùng revision phải giống từng ký tự. Theo dõi số query không tăng theo số phiên. |
| T10 | E30 chạy toàn bộ corpus, so câu và từng factor với oracle, tính bảng M01–M11. Đọc lại bản R sau mỗi thay đổi T03–T04 và so R′. Cố tình bỏ facts mới, làm hỏng một bản sao và một fixture legacy để kiểm bộ chấm phát hiện đúng lỗi, lịch vẫn theo quy tắc công bố cũ. Thử tập trống và thiếu một chiến lược. |
| T11 | Đọc mù tiếng Việt theo rubric bên dưới. Lưu điểm, câu trả lời, nhận xét và ID fixture tách khỏi kết quả máy. |
| T12 | Chạy gate hồi quy dưới đây và rà diff kiến trúc. Kiểm W6 verifier và fallback, W7 ghim và override, W8 tiến độ, W9 Apply, Archive, route và DTO cũ. Báo số test bị skip cùng lý do. |

### Hồi quy bắt buộc trong T01–T10

- **T03–T04 · F07, [W10-04 · APPROVED A](minor-adr.md).** Theo từng hàng D2.1 với AI, RULE_BASED và MANUAL legacy. Tạo phiên A, Apply, thêm busy hợp lệ rồi xác nhận ghim B. Tách nhánh giữ protected (đưa clock qua startAt trước capture nếu W5 chặn future pin, không vượt biên trong run) và nhánh xác nhận bỏ ghim C. Với C yêu cầu candidate hợp lệ khớp exact qua provider fixture và verifier thật. Thay đổi thêm phiên editable khác ở mỗi vòng để đủ điều kiện tạo draft. Lưu raw, effective, khóa audit, source, JSON, kết quả verifier ở capture, publish, hai lần Apply và Archive course khác còn giữ phiên. Đọc lại audit đúng B hoặc C qua lần sửa phiên khác sau Archive. Thử cả Archive và sao tay trước REPLAN, origin explicit, null thiếu audit và no-op chỉ đổi biểu diễn. Đối chiếu lịch sử và số audit trước/sau.
- **T02–T04, T12 · W9 §4.** Đối chiếu [W9 T03, T04, T07, T08](../W9-replan/test-plan-report.md) với bảng D2.1. Với B.id = 41, raw null và audit trực tiếp hợp lệ, bản sao 52 phải lưu 41, bản 63 vẫn lưu 41. Lặp với explicit 41 và null không audit. Kiểm riêng NO_CHANGE tại publish và validateChange khi chỉ khác biểu diễn. Để thử Apply qua API, tạo thay đổi hợp lệ ở phiên khác. Giữ nguyên ledger, audit, source và facts kể cả null.
- **T03–T04 âm.** Thay riêng owner, plan, logical ID, task, từng Instant, pinned, busy ID hoặc khoảng giao, audit thiếu/sai thao tác, fingerprint cũ, raw bị xóa hay thay bằng ID cùng tuple, JSON giả và ID model giả. Không cấp quyền. Kiểm stale khi đổi input giữa các bước, từ chối draft giả ở Apply và Archive, rollback không sửa lịch. Khi hết trùng vẫn giữ provenance trên bản sao nguyên. Trùng khác phải qua W7. Test giả mạo DB tách khỏi E2E. Thử thêm audit trên bản sao, tham chiếu vòng, origin trỏ qua hàng trung gian, lỗi đọc repository và nháp cũ mất liên kết dù base còn audit. Bác bản sao sai trước khi đổi pointer, kiểm cả receipt và watermark.
- **T01, T02, T03, T09, T10 · F08.** Fixture độc lập America/New_York, input task `2026-11-01T06:30:00Z` → local `2026-11-01T01:30:00` → đảo mặc định `2026-11-01T05:30:00Z`. Dùng phiên kiểm thử writer kết thúc 04:30Z, kỳ vọng 120 phút trước hạn theo input cố định, giá trị sai 60 phút phải trượt. Kiểm map capture, v1, deadlineAt trong factor, text, ngưỡng 24h D6 và bản sao sau đổi hạn/zone. Thử cả hai offset và legacy thiếu chứng cứ. Không lấy expected từ writer, JSON, task hiện tại hay hàm đổi giờ của engine. Kiểm riêng writer từng mode với fixture DST, tích hợp chỉ dùng slot verifier chấp nhận. So kết quả engine trước/sau.
- **T05–T07, T10 · F10.** Kiểm DTO, OpenAPI và hai client với câu có thời lượng hoặc đổi giờ kèm một hạn, câu thêm buổi khớp, câu bỏ buổi do giới hạn từ. Bác mã thừa, lặp, đảo, thiếu hoặc text khác null khi thiếu chứng cứ. Backend và E30 bắt cả factor có căn cứ bị cắt, căn cứ thiếu factor, số phút sai hay mô tả thao tác sai dù mảng hợp lệ. M01/M06 đối chiếu từng mệnh đề với facts và fixture độc lập kể cả khi không có mã riêng.

### Ma trận T02 và E30

Mỗi strategy chạy GENERATE qua API tuần chưa có Active Plan và REPLAN qua API tuần hiện tại đã có Active Plan, mỗi mode có phiên mới. Chỉ REPLAN dùng fixture có protected lẫn phiên mới. Giả lập provider và điều khiển clock. So executionOutcome, fallbackReason, source và ID với receipt. Ghi riêng ca 409 và stale. Nhánh GENERATE protected trong PlanningWorkerTransactions chỉ là unit test hộp trắng, loại khỏi tích hợp, E2E và mẫu E30.

| Chiến lược yêu cầu | Đường chạy phải thử |
| --- | --- |
| DETERMINISTIC | RULE_BASED bình thường và thiếu sức chứa hợp lệ ở cả hai mode. Giữ protected ở REPLAN. Không có lượt model để cứu. |
| WORKFLOW | Thành công AI, lỗi provider dẫn tới fallback hợp lệ và candidate được cứu nếu worker nhận được bản hợp lệ trước cutoff. |
| SINGLE_AGENT | Thành công AI, lỗi dẫn tới fallback, PARTIAL khi giữ được candidate hợp lệ trước cutoff rồi bị ngắt. |
| MULTI_AGENT | Thành công từ nhánh đã xác minh, lỗi dẫn tới fallback, PARTIAL khi đã có candidate hợp lệ và nhánh khác dừng. |

Chạy test harness theo chính sách hiện hành khi không bật strategy trên UI. Nhánh không có đường thực thi theo policy phải ghi N/A kèm bằng chứng ở worker và policy. Nhánh có hỗ trợ mà chưa kích hoạt được là NOT VERIFIED. Ít nhất một fallback thật và một PARTIAL rescue hợp lệ phải đi qua ghi và đọc. Phân biệt PARTIAL của worker với thiếu capacity. Chưa công bố lịch không tạo mẫu phiên nhưng vẫn kiểm hành vi W6–W9.

### E30 · Đơn vị và quyết định

Khóa danh sách fixture và kỳ vọng trước chạy. Mỗi lần đọc chuẩn **S** là một bộ owner/plan/revision/logical ID được phép, một lần mỗi bản, kể cả draft đã lưu. Gắn nhãn mới N, cũ L theo D1. Dùng thêm lượt lặp và chuỗi sao chép cho lịch sử. Lượt retry không làm tăng coverage. Tính cả theo từng writer, strategy và outcome rồi cộng tử và mẫu, không lấy trung bình phần trăm. Báo thêm số quyết định gốc duy nhất và số bản chép từng nhóm.

**G** là các câu được phát dưới nhãn GROUNDED trong S, kể cả câu sai định dạng. **Q** là toàn bộ request GET giải thích trong bài tích hợp cô lập, gồm cả lỗi, retry và hai owner. Đối chiếu cả GET revision cho side effect bằng cùng phép đo, báo tách endpoint. Fixture cố tình làm hỏng bằng chứng sau ghi và mock FE hỏng hợp đồng chỉ dùng làm đối chứng âm, báo riêng kỳ vọng và kết quả. Mọi lỗi tự phát trong corpus chính vẫn nằm trong mẫu. Tuần trống không tạo phiên ảo.

Với chỉ tiêu bắt buộc, **PASS** khi đủ bằng chứng, mẫu dương và đạt đích. **FAIL** ngay khi có phản ví dụ, kể cả khi một nhóm khác chưa đủ mẫu. **NOT VERIFIED** khi thiếu bằng chứng, thiếu lát cắt bắt buộc hoặc mẫu số 0, ghi n/0 là N/A. Đích 0 yêu cầu tổng bằng 0 trên tập có quan sát. Hai dòng chỉ báo cáo ghi giá trị quan sát hoặc NOT VERIFIED khi thiếu mẫu, không gán PASS/FAIL theo mức điểm.

| ID và mục tiêu | Đơn vị, tử / mẫu và loại trừ | Thu bằng chứng |
| --- | --- | --- |
| M01 Grounding 100% | Số G có ít nhất một căn cứ R1 và mọi mệnh đề đúng / toàn bộ G. Câu rỗng trượt. Loại thông báo UI và summary khỏi G. | T01, T05, T10 đối chiếu từng câu với snapshot, allocation và oracle độc lập. |
| M02 Coverage mới 100% | Số N trả 200 GROUNDED đạt R1–R2 / mọi N trong S, gồm dòng manual và các bản sao. Thiếu, sai HTTP hoặc sai hợp đồng tính trượt. Báo thêm tỷ lệ theo quyết định gốc, chỉ đạt khi tất cả bản sao đạt. | T02–T04, T10 nối fixture với hàng DB và response theo khóa D1. |
| M03 Độ dài 100% | Số G đạt 20–60 từ / mọi G. Loại thông báo và tóm tắt. | T05, T10 lưu text chuẩn hóa và số từ D3. |
| M04 Số câu 100% | Số G có 1–2 câu hoàn chỉnh / mọi G. Loại thông báo và tóm tắt. | T05, T10 lưu mốc kết thúc câu và đối chiếu mẫu. |
| M05 Lịch sử 100% | Cặp đọc có cùng status, factors, text và cùng dữ kiện gốc / mọi cặp định trước của cùng quyết định trước và sau biến đổi, kể cả L thiếu. So thêm D6 trên cùng revision. Loại cặp khác quyết định hoặc dòng đã bỏ, kiểm hai trường hợp này riêng. | T03, T04, T09, T10 lưu diff DTO đã bỏ khóa vật lý, giữ kiểm tra ID riêng. 404 bất ngờ tính trượt. |
| M06 Nhận định thiếu căn cứ 0 | Số mệnh đề không chứng minh được / mọi mệnh đề nguyên tử trong G và summary, kể cả quan hệ nhân quả. Bỏ nhãn, lỗi và thông báo thiếu. | T05, T09, T10 tách từng con số, mô tả, so sánh và factor, ghi đường dẫn chứng cứ hoặc lỗi. |
| M07 Đọc trái phép 0 | Số request âm trả dữ liệu hoặc lộ sự tồn tại / mọi request âm lỗi auth, quyền, khác chủ hoặc sai quan hệ. Loại request hợp lệ. | T06 lưu ma trận principal và bộ khóa, so status, code, nội dung với ID vắng. |
| M08 Lượt LLM mỗi request 0 | Tổng lần gọi provider / số Q, không bỏ lỗi. Kiểm cả max theo request bằng 0. | T06 spy mọi adapter và đếm outbound theo request trong môi trường không chạy worker nền. |
| M09 Ghi DB mỗi request 0 | Tổng INSERT, UPDATE, DELETE, DDL và ghi qua ORM kể cả rollback / số Q. Max bằng 0. Loại seeding và cleanup ngoài request. | T06 thu statement theo connection và request kể cả filter, kiểm dirty flush và diff DB. |
| M10 Legacy thiếu · báo cáo | Số L trả INSUFFICIENT_EVIDENCE / mọi L trong S. Báo cạnh số L GROUNDED đạt R1–R2 / tất cả L và số lỗi còn lại. | T01, T04, T10 liệt kê theo null, thiếu, mâu thuẫn, đủ hạn và số vòng copy. |
| M11 Dễ hiểu · báo cáo | Tổng điểm từng tiêu chí / số lượt chấm hợp lệ của tiêu chí đó. Báo n, phân bố 1–5, lượt bỏ trống và lý do. Không đưa thông báo thiếu vào điểm lời giải thích. | T11 lưu phiếu ẩn danh cho từng câu và tóm tắt, tách hai nhóm. |

**Đánh giá độc lập của người đọc.** Chọn mẫu có đủ bốn chiến lược, fallback, rescue, chỉnh tay, legacy có căn cứ và các dạng tóm tắt. Che strategy và đáp án. Người đọc tiếng Việt diễn giải lại căn cứ chọn giờ hoặc trọng tâm tuần, rồi chấm riêng độ rõ và mức hữu ích. Điểm 1 là không hiểu hoặc không rút ra được thông tin. Điểm 2 là nhận ra chủ đề nhưng hiểu nhầm ý chính hoặc cần trợ giúp nhiều. Điểm 3 là hiểu ý chính sau đọc lại hoặc dùng được một phần. Điểm 4 là hiểu ngay và nhận ra yếu tố giúp xem xét lịch. Điểm 5 là diễn đạt lại chính xác, dễ dàng chỉ ra thông tin giúp giữ hoặc cân nhắc đổi giờ. Điểm chỉ để báo cáo. Sai sự thật phát hiện khi đọc được xác minh lại bằng oracle M01/M06.

### Lệnh dự kiến

Từ gốc theo [gate W9](../../dev-note/W9-replan/test-plan-report.md), thực hiện từng lệnh và ghi exit code. Các bài mới phải được đưa vào suite tương ứng sau khi duyệt.

```powershell
Push-Location BE/EduMate/EduMate
.\gradlew.bat --no-daemon clean check bootJar
Pop-Location
Push-Location FE
npm.cmd test
npm.cmd run build
Pop-Location
```

- **T01–T03 · F03, F08.** Kiểm schema, writer và reader với `America/New_York`, `Asia/Ho_Chi_Minh` hợp lệ và ZoneId không hợp lệ được từ chối an toàn. Từ chối `ReasonFacts.zoneId` không khớp múi giờ revision gốc. Sao phân bổ không đổi sau khi múi giờ hồ sơ thay đổi và xác nhận giữ nguyên zoneId theo vùng cùng Instant hạn gốc, kể cả DST overlap; không thay bằng zone revision đích hoặc offset cố định. Giữ các giới hạn chứng cứ legacy hiện hành.

## Test Report

**NOT RUN · T01–T12, M01–M11 và toàn bộ ca triển khai W10.** Chưa có mẫu runtime. NOT VERIFIED là cách diễn giải chỉ số khi đánh giá mà thiếu bằng chứng. Khi thực thi, ghi trong dev-note từng lệnh thực tế, môi trường, seed, run ID, số đếm, artifact, PASS / FAIL / NOT RUN và các ca bỏ qua. Báo riêng tự động, trình duyệt thật và người đọc.
