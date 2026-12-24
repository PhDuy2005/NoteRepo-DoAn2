# Detail Design · W10

[Index](../W10-explanation.md) · [R1–R7](requirements.md) · [B1–B6](evidence.md) · [ADR](minor-adr.md) · [AC](acceptance-criteria.md)

## D1. Quyết định gốc và tuổi dữ liệu · F01, F02

Một quyết định phân bổ gắn với owner, plan, logicalSessionId, taskId và hai instant startAt, endAt. Revision và allocationId xác định **bản ghi vật lý** của lần xuất bản. Thay hàng vật lý hoặc đổi pinned không tự tạo quyết định. Xác định bản gốc theo luồng ghi và dòng cha thực tế, không tìm phiên trông giống ở revision bất kỳ. Sau khi xóa rồi thêm lại, cùng giờ và task vẫn là quyết định khác.

- **Legacy** là quyết định trước khi kích hoạt writer W10, kể cả mọi bản sao sau mốc đó. Grandfathering chỉ cho phép hiển thị thiếu chứng cứ và báo cáo riêng. Cấm backfill từ profile, task, đồng hồ hoặc provider hiện tại. Phiên có căn cứ cũ đạt D3 vẫn được giải thích.
- **Mới** gồm quyết định phát sinh từ lúc bật W10 trên tất cả writer, kể cả fallback, thêm tay, đổi task hoặc đổi một đầu mút giữ ID. Ghi từ snapshot đã kiểm tra trong transaction hiện có. Dùng ID thật sau bước cấp ID, chuẩn hóa instant theo độ chính xác lưu trữ. Sao chép kế thừa nhóm của quyết định gốc.
- Trong E30, fixture ghi nhãn trước khi chạy theo sự kiện và quan hệ cha → con, độc lập với JSON. Đối chiếu receipt, danh sách base và row kết quả. Không suy nhóm từ ngày tạo revision hoặc sự có mặt của schema. Thiếu nguồn gốc đánh dấu UNKNOWN, báo riêng, chặn kết luận đủ độ phủ đến khi xác minh. API không cần phân nhóm để kiểm tra chứng cứ.
- GET trả `INSUFFICIENT_EVIDENCE` nếu thiếu căn cứ, vẫn xem được lịch. Trên quyết định mới đây là lỗi W10, kể cả null do lỗi writer. Giữ các quy tắc validator, CAS, fallback và Apply hiện hành. Không thêm điều kiện chặn công bố, chạy lại solver hay ghi sửa lịch khi đọc.

## D2. Ma trận thao tác · F01, F02

Theo [B1–B3](evidence.md), cột thao tác mô tả sự kiện trong luồng ghi và fixture. Dùng source của revision, mode, command và so sánh trước/sau. `source` của allocation mô tả quyết định, không dùng để suy ra thao tác gần nhất. Không cần event log mới. Một bản manual draft có thể dựa trên draft khác, không dùng baseActiveRevisionId thay cho bản đang sửa.

| Thao tác | logicalSessionId | Quyết định / source | reasonFacts | Override |
| --- | --- | --- | --- | --- |
| GENERATE mới, gồm fallback, PARTIAL | Cấp ID máy chủ | GENERATE, AI hoặc RULE_BASED theo kết quả thực | Tạo v1 sau verifier | Không kế thừa |
| GENERATE giữ phiên bảo vệ | Giữ ID đã đối chiếu với active gốc | Giữ nguồn gốc | Sao nguyên | Theo preservedOverrideOrigins của snapshot W7 |
| REPLAN protected hoặc khớp editable | Giữ ID theo W9-03 | Giữ nguồn gốc | Sao nguyên | Sao nguyên origin |
| REPLAN mới, kể cả bù lịch sử | ID mới, không tin ID provider | REPLAN, AI hoặc RULE_BASED | Tạo v1 | Không kế thừa |
| ADD tay | ID mới | MANUAL_ADD / MANUAL | Tạo v1 | Theo xác nhận W7 |
| Đổi giờ hoặc độ dài cùng task | Giữ ID tương lai, cấp mới khi dời phiên đã kết thúc sang tương lai theo W7-01, giữ ID nếu sửa lịch sử hợp lệ tại quá khứ | MANUAL_RESCHEDULE / MANUAL | Tạo v1 theo giờ mới | Xác thực lại W7 |
| Đổi task kể cả cùng giờ | ID mới | MANUAL_REPLACE / MANUAL | Tạo v1 theo task mới | Xác thực lại W7 |
| Chỉ ghim, bỏ ghim hoặc PATCH cùng task và khoảng giờ | Giữ ID | Giữ nguồn quyết định kể cả AI | Sao nguyên kể cả null | Theo W7 bên dưới |
| Xác nhận trùng lịch bận | Theo thao tác kèm theo | Theo dòng tương ứng | Chỉ tạo lại nếu đổi quyết định | Ghi audit của allocation được xác nhận |
| Sửa phiên khác, xóa, Archive chuẩn bị nháp | Giữ ID dòng còn lại, bỏ dòng bị loại khỏi bản mới | Giữ nguyên | Sao nguyên | Copy origin theo W7 hoặc nguyên trường khi Archive |
| Apply, đọc lịch sử, replay | Dùng đúng bản đã lưu | Giữ nguyên | Không ghi lại | Giữ nguyên |
| Replan không sinh nháp | Không tạo hàng | Giữ active | Không ghi facts | Giữ nguyên |

**Đối chiếu khi ghi.** GENERATE lấy dòng bảo vệ qua repository theo owner, plan, live base trong transaction xuất bản sau kiểm tra version, khớp ID, task, giờ và ghim. Thiếu hoặc lệch dòng bảo vệ đi theo lỗi stale hiện có. Chỉ phiên bảo vệ được sao trong Generate. W9 dùng ReplanIdentity, khớp protected trước, rồi lấy từng dòng editable tương lai chưa ghim cùng task/start/end một lần theo logical ID tăng dần. Chỉ nhánh original null tạo facts. Apply tiếp tục so sameProvenance gồm sameExecution, source, JSON và override với base, kiểm tra ghim của protected. Archive giữ nguyên dòng được giữ và đọc được bản cũ đã loại task. Giữ snapshot D-09 và khóa phiên đang diễn ra, đã check-in hoặc đang ghim theo W7.

**Chỉnh tay.** Truyền loại thay đổi và dòng gốc từ ManualSessionService qua Prepared, trước khi thay bằng ID tạm. Ưu tiên thay task, rồi đổi khoảng giờ, cuối cùng đổi ghim. Ghi dữ kiện từ snapshot validation và task cùng owner trong transaction, kể cả sửa lịch sử hợp lệ. Nếu task vắng trong demand, dùng deadline của chính task đã xác thực lúc ra quyết định mới. Không tra lại khi đọc. Giữ mô tả “Bạn đã chọn…” cho thao tác tay. Không gán chủ ý chọn giờ vì hạn.

**Override độc lập với facts.** Dòng sao nguyên không đổi ghim dùng copyOrigin để giữ liên kết audit gốc hợp lệ, kể cả origin ngầm từ ID của dòng manual. Ghim thay đổi làm sai điều kiện khớp pinned của hasAudit. Với dòng chỉnh, W7 kiểm lại xung đột, không chuyển xác nhận cũ sang ghim khác. Còn trùng phải xác nhận fingerprint mới, ghi audit của chính hàng mới, origin ngoài để null. Không còn trùng thì không mang xác nhận cũ sang. Để copyOrigin nhận ra audit mới cả khi source quyết định vẫn AI hoặc RULE_BASED, tra audit theo owner và ID hàng nếu origin null trước khi kết luận không có audit. Vẫn kiểm đủ logical ID, task, giờ, ghim và danh sách xung đột khi sử dụng quyền ngoại lệ. Không cấp ngoại lệ từ facts. Không sửa protected hoặc nới hard constraint.

## D3. ReasonFacts và dựng câu · F01–F03

Dùng cột JSON nullable hiện tại. Object v1 phẳng, các khóa trong bảng bắt buộc, chỉ hai trường sở thích cho phép null. Không nhận số dạng chuỗi, khóa trùng hay trường ngoài schema. So sánh JSON theo giá trị khi kiểm tra nội dung. Riêng luồng copy chuyển thẳng giá trị lưu, giữ kiểm tra bằng nhau hiện tại của W9.

| Trường | Kiểu và quy tắc |
| --- | --- |
| `schemaVersion` | Integer đúng 1. |
| `decisionType`, `source` | Enum theo D2. GENERATE hoặc REPLAN đi với AI hay RULE_BASED, MANUAL_ADD, MANUAL_RESCHEDULE hoặc MANUAL_REPLACE đi với MANUAL. source phải khớp hàng. Nguồn thực của kết quả thắng, kể cả rescue, độc lập strategy yêu cầu. |
| `originRevisionId`, `logicalSessionId`, `taskId` | Số nguyên dương int64. Bản gốc là revision lúc quyết định, kể cả khi ID được tái dùng để dời. Đối chiếu revision gốc qua repository theo owner, plan, ID gốc và logical ID. Khớp task, hai mốc giờ, source và toàn bộ v1 với hàng gốc. Không ràng buộc pinned, override hay allocationId mới vào JSON. |
| `startAt`, `endAt`, `deadlineAt`, `zoneId` | Chuỗi RFC3339 UTC kết thúc Z, tối đa 6 chữ số thập phân, start < end, khớp hai instant hàng lưu. Hạn của task trong snapshot quyết định. ZoneId Java hợp lệ của revision gốc. |
| `durationMinutes`, `minutesBeforeDeadline` | int64, lần lượt Duration.between(start,end).toMinutes() dương và Duration.between(end,deadline).toMinutes() có dấu, bỏ phần lẻ về 0. Dấu và bằng hạn xét theo instant trước khi làm tròn. |
| `preferredPeriod`, `preferredPeriodMatched` | MORNING, AFTERNOON, EVENING, ANY hoặc null. ANY và không biết dùng matched null. Ba buổi cụ thể bắt buộc boolean đúng theo giờ bắt đầu trong zone gốc và [B2](evidence.md). |
| `reasonCodes` | Mảng duy nhất theo thứ tự DEADLINE_DISTANCE rồi PREFERRED_START nếu matched true. Không lặp. Tính lại tập kỳ vọng, loại toàn bộ nếu sai. |

Không lưu text tự do, operation hay comparison trong v1. GET revision giữ kiểu reasonFacts mở cho client cũ. Dữ liệu có sẵn giữ nguyên. Đọc từng dòng độc lập, không thực hiện truy vấn trong vòng lặp tóm tắt. Nạp các bản gốc cần thiết theo lô qua repository interface.

**Ba mức chứng cứ**

1. Quan sát gồm task, giờ, thời lượng và chênh lệch hạn. Kiểm tra các số tính lại với hàng lưu. Thời lượng đơn lẻ không đủ R1.
2. Khớp buổi bắt đầu chứng minh một sở thích được đáp ứng. Chỉ nói đúng hạn khi hai instant bằng nhau. Không hứa rảnh, tối ưu hoặc cả phiên nằm trong buổi đó.
3. So sánh cần tập ứng viên khả thi, khóa sắp hạng, bước chọn và kết quả cùng lần quyết định theo R3. [B1](evidence.md) thiếu bằng chứng này. V1 bỏ hoàn toàn câu so sánh và mã ưu tiên, kể cả khi biết thứ tự lịch, điểm, tổng phút hoặc hạn của hai task. Chỉ xem xét mở rộng có phiên bản nếu chính bước lựa chọn cung cấp được đối chứng.

**Đối chiếu nguồn.** Writer lấy hạn từ task.deadline().atZone(snapshot.zone()).toInstant() theo B1. Khi đổi giờ mùa hè, dùng đúng offset mà engine đã dùng khi xác thực. Dòng sao có thể thuộc revision khác zone. Khi origin bị thiếu hoặc lệch trả INSUFFICIENT_EVIDENCE, khi truy vấn lỗi trả 500. Dữ kiện sai nhưng nhất quán trên cả hàng gốc và bản sao cần đối chiếu snapshot độc lập ở E30.

**Đọc tương thích.** Chỉ nhận legacy không có khóa schemaVersion với code AVAILABLE_BEFORE_DEADLINE, source AI hoặc RULE_BASED, đúng bộ khóa B1, deadlineAt UTC hợp lệ, durationMinutes và minutesBeforeDeadline nguyên khớp hàng, end ≤ deadline, preferredPeriodMatched boolean và text kiểu string. Chỉ dùng khoảng cách hạn, bỏ nội dung text và cờ khớp thiếu buổi gốc. MANUAL_EDIT, PRESERVED_PIN, PRESERVED_SESSION, null, thiếu trường, JSON sai kiểu, version lạ kể cả null, mã lạ, lệch khóa, sai số hoặc mâu thuẫn đều trả INSUFFICIENT_EVIDENCE. Không hạ v1 lỗi xuống legacy, không sửa dữ liệu khi đọc. Lỗi hạ tầng theo D4.

**Mẫu Java.** Dùng yếu tố hạn trước, sau đó mới thêm buổi khớp. Nêu “kết thúc trước hạn nộp … phút”, “kết thúc đúng hạn nộp” hoặc “kết thúc sau hạn nộp … phút” theo dấu. Với chênh lệch khác 0 dưới một phút dùng “chưa đầy một phút”. Nhánh âm kiểm thử phòng vệ, không cấp quyền xếp quá hạn. Ví dụ “Phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 120 phút. Giờ bắt đầu nằm trong buổi tối bạn ưu tiên.” Với đổi giờ “Bạn đã đổi giờ học của phiên này. Theo lịch đã lưu, phiên học kết thúc trước hạn nộp 120 phút.”

Chuẩn hóa NFC, trim, gộp mọi khoảng trắng Unicode thành một dấu cách, mỗi cụm cách nhau là một từ, kể cả số và giờ. Mỗi câu hoàn chỉnh kết thúc bằng một dấu chấm, không viết tắt có dấu chấm trong mẫu. Bỏ câu phụ nếu vượt giới hạn và bỏ factor tương ứng, dùng lại mẫu hạn đủ dài. Nếu không đạt R1–R2, trả thiếu chứng cứ và ghi nhận lỗi kiểm thử. Cùng dữ liệu và phiên bản mẫu phải có cùng kết quả.

Đọc cùng quyết định qua bản sao luôn dùng decisionType gốc. Với legacy chỉ nêu khoảng cách hạn, không suy thao tác ban đầu.

## D4. Hợp đồng REST và OpenAPI · F04

Theo [B4](evidence.md) và R4, thêm `GET /api/v1/plans/{planId}/revisions/{revisionId}/sessions/{logicalSessionId}/explanation`, operationId `getSessionExplanation`. Bearer JWT, không body, không If-Match. Ba path param bắt buộc, integer int64 dương. Controller lấy CurrentUser.id, kiểm tra role USER, service transaction read-only. [PlanSessionRepository](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/repository/PlanSessionRepository.java) khai báo lookup theo ownerId, planId, revisionId, logicalSessionId sau khi kiểm tra plan và revision như GET revision. Dùng cùng phạm vi đọc kể cả draft stale và các trạng thái lịch sử. Không tự chuyển active, không lấy theo allocationId, không báo ai sở hữu dòng bị thiếu.

Cả hai GET trả application/json, Cache-Control no-store. Mỗi 200 có header `X-Input-Version` là chuỗi số thập phân không âm của profile owner tại lúc đọc như PlanningQueryService.version, có thể khác data.inputVersion của revision. Chỉ dùng đồng bộ đầu vào, không dùng làm dữ kiện lịch sử hay điều kiện GET. Lỗi không yêu cầu header này. Mọi query nằm ở repository interface. Không flush, lock ghi, audit ghi, cập nhật cache bền, chạy worker hay gọi model.

Theo RestResponse, bắt buộc đúng bốn khóa `statusCode` integer bằng HTTP, `message` string, `error` và `data`. Thành công error null, data DTO. Lỗi data null, error gồm code và requestId string, fieldErrors map string → string và details object hoặc null theo mapper chung. Giữ message chung, không lộ ID của người khác, snapshot hoặc prompt.

| HTTP | error.code | Điều kiện |
| --- | --- | --- |
| 200 | error null | Tìm thấy đúng dòng, kể cả thiếu bằng chứng |
| 400 | VALIDATION_FAILED | Segment ID có mặt nhưng sai kiểu, tràn long, 0 hoặc âm. Kiểm tra binding lỗi tại controller theo quy ước 400. |
| 401 | UNAUTHENTICATED | Thiếu hoặc hết hiệu lực đăng nhập |
| 403 | ACCESS_DENIED | Thiếu quyền domain USER, role admin không tự cấp quyền |
| 404 | PROFILE_REQUIRED | Thiếu profile của chính principal khi đọc version, kiểm tra trước lookup tài nguyên như GET revision |
| 404 | RESOURCE_NOT_FOUND | Không tồn tại, sai quan hệ hoặc khác owner, cùng thông báo |
| 500 | INTERNAL_ERROR | Lỗi hạ tầng ngoài lỗi dữ kiện đã phân loại |

**ExplanationDto.** DTO đóng, sáu khóa bắt buộc kể cả null. planId, revisionId và logicalSessionId là int64 dương trùng path. status là discriminator. text và factors theo bảng dưới đây. FE giới hạn ID ở Number.isSafeInteger như client hiện tại.

| status | text | factors |
| --- | --- | --- |
| GROUNDED | string đạt D3, không rỗng | Mảng 1–2 phần tử, DeadlineFactor trước, tối đa một PreferredFactor sau. Mỗi phần tử tương ứng một nhận định hiển thị. |
| INSUFFICIENT_EVIDENCE | null | [] |

Factor là union đóng theo code. Mọi khóa dưới đây bắt buộc, không null, không có payload khác.

- DeadlineFactor có `code: "DEADLINE_DISTANCE"`, `endAt` và `deadlineAt` cùng định dạng D3, `minutesBeforeDeadline` int64 có dấu theo D3. endAt trùng phiên đang xem.
- PreferredFactor có `code: "PREFERRED_START"`, `preferredPeriod` thuộc MORNING, AFTERNOON, EVENING và `preferredPeriodMatched: true`. Không trả ANY, false, lý do provider hoặc tên task.

Ví dụ 200 khi có bằng chứng

```json
{"statusCode":200,"message":"Thành công","error":null,"data":{"planId":3,"revisionId":9,"logicalSessionId":15,"status":"GROUNDED","text":"Phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 120 phút. Giờ bắt đầu nằm trong buổi tối bạn ưu tiên.","factors":[{"code":"DEADLINE_DISTANCE","endAt":"2026-12-24T13:00:00Z","deadlineAt":"2026-12-24T15:00:00Z","minutesBeforeDeadline":120},{"code":"PREFERRED_START","preferredPeriod":"EVENING","preferredPeriodMatched":true}]}}
```

Ví dụ 200 khi thiếu bằng chứng

```json
{"statusCode":200,"message":"Thành công","error":null,"data":{"planId":3,"revisionId":9,"logicalSessionId":16,"status":"INSUFFICIENT_EVIDENCE","text":null,"factors":[]}}
```

Với GET revision, DTO lỗi và quyền giữ như hiện có. Bảng mã lỗi trên áp dụng cho đường dẫn giải thích, kiểm quyền trước khi tra ID. Request thành công không yêu cầu version hiện tại bằng inputVersion của revision.

**OpenAPI sinh từ backend.** Khai báo bearer, path params, produces, responses và header như trên, RestResponse chuyên biệt cho 200 và lỗi. data dùng oneOf theo status với enum một giá trị ở từng nhánh, required và nullable tường minh, factors dùng items oneOf theo code, minItems/maxItems tương ứng 1/2 hoặc 0/0, uniqueItems, additionalProperties false trên từng DTO đóng, date-time UTC và ví dụ trên. Mô tả ràng buộc thứ tự, số học, 20–60 từ và điều kiện null bằng description và contract test. Cập nhật schema revision theo D6. Giữ tương thích định dạng OpenAPI hiện dùng.

Ví dụ khi không tìm được phiên trong bản được yêu cầu

```json
{"statusCode":404,"message":"Resource not found","error":{"code":"RESOURCE_NOT_FOUND","requestId":"req-41","fieldErrors":{},"details":null},"data":null}
```

## D5. Planner và Calendar · F04

- Trong API mode, mở “Tại sao?” trên thẻ hoặc chi tiết đã lưu mới tải GET qua planningApi và hiển thị AiExplanationPanel. Ghi rõ giờ đã lưu khi form đang sửa. Bỏ cả đường ghép lý do nháp và đường đọc text, rationale, reasonFacts hoặc lý do provider trên lịch. Không tạo giải thích từ summary, message hay dữ kiện tự suy. Tách mock. Không gọi hàng loạt.
- Kiểm tra envelope trước khi httpClient bóc data, vì client chung chấp nhận cả DTO trực tiếp. Kiểm header theo version(), HTTP, content type, ID khớp, shape, enum, null, số an toàn, timestamp hợp lệ, phép trừ và thứ tự factor, quy tắc từ và câu. Dùng text thuần qua binding Vue. Server chịu trách nhiệm kiểm chứng ngữ nghĩa. Sai hợp đồng là lỗi phản hồi, không dùng text dù có sẵn.
- Mở thì xóa câu cũ và hiện “Đang tải lý do…”. Thiếu chứng cứ hiện “Chưa đủ dữ liệu để giải thích giờ học này.” Mất mạng, timeout, 5xx hoặc sai payload hiện lỗi và “Thử lại” đúng khóa. 400 báo liên kết sai, 401 theo luồng đăng nhập, 403 báo thiếu quyền, 404 PROFILE_REQUIRED yêu cầu hoàn tất hồ sơ, 404 RESOURCE_NOT_FOUND đề nghị tải lại lịch. Không retry tự động, không lộ phản hồi thô.
- Gắn request với phiên đăng nhập, plan, revision, logical ID và số lượt tăng dần. Hủy và loại cả success, error, finally muộn khi retry, đổi tài khoản, tuần, phiên, revision, Apply, lưu chỉnh sửa, đóng hoặc unmount. Đóng bằng nút hoặc Escape, trả focus và giữ form. Không tự Apply hay check-in.

## D6. Chiến lược tuần · F04, F06

GET `/api/v1/plans/{planId}/revisions/{revisionId}` thêm trực tiếp `data.weeklyStrategySummary: string | null`. Máy chủ W10 luôn gửi khóa này. OpenAPI ghi nullable và optional để đọc bản cũ. Giữ summary hiện hành và sessions[].reasonFacts. FE chấp nhận thiếu hoặc null, ẩn phần tóm tắt khi sai kiểu, rỗng hay quá 100 từ và vẫn cho xem lịch. Planner và Calendar dùng nguyên văn ở đầu tuần theo ID revision hiện trên màn hình, kể cả lịch sử. Cùng cơ chế chống kết quả muộn D5. Không trộn bản nháp với active, cảnh báo, diff hay lịch chưa lưu.

**Thuật toán Java tất định** theo B4, B6 và R5. Duyệt đúng các allocation của revision, mỗi logical ID một lần. Bỏ qua check-in, remaining, giờ hiện tại, profile, tên hiện tại, trạng thái archive và bảng progress. Dùng zone lưu trên revision để nhóm ngày theo lúc bắt đầu. Với tuần trống trả null. Nếu trùng ID, thiếu taskId trên allocation, sai khoảng giờ hoặc không tính được thời lượng tin cậy, trả null thay vì tổng sai. Thiếu zone hợp lệ thì bỏ phần ngày. Dùng phút D3 tính trực tiếp từ hàng kể cả lịch cũ. Không cần v1 cho các quan sát này.

1. Mở bằng tổng phút, số phiên và số ngày học phân biệt khi có. Nêu ngày bận nhất theo tổng phút ngày, dùng “thứ Hai” đến “Chủ nhật”. Đồng hạng cao nhất thì nói số ngày cùng mức, một ngày thì bỏ so sánh. Phiên qua nửa đêm tính vào ngày bắt đầu.
2. Nhóm taskId theo tổng phút giảm dần. Khi có nhiều task và một nhóm dẫn đầu, nêu số phút trên tổng và số phiên của công việc đó. Đồng hạng nêu số công việc và số phút mỗi việc. Với một task nêu trực tiếp số phiên. Khi chưa có nhãn lịch sử an toàn, nhận diện công việc dẫn đầu bằng giờ bắt đầu đầu tiên theo zone revision nếu duy nhất, không dùng ID thô. Đếm task có từ hai phiên để mô tả chia nhỏ nếu chưa rõ từ câu trên.
3. Nếu toàn bộ dòng có hạn hợp lệ D3, đếm phiên kết thúc từ 0 đến 24 giờ trước hạn, tính cả hai biên theo instant. Chỉ nêu khi có ít nhất một phiên như vậy. Thiếu một hạn thì bỏ cả nhận định này. Không suy ưu tiên hoặc mục đích từ cụm gần hạn.
4. Ghép theo thứ tự trên, bỏ lần lượt mệnh đề gần hạn, chi tiết chia nhỏ, ngày cao nhất nếu vượt 100 từ theo D3. Giữ câu trọn nghĩa về trọng tâm hoặc phân bố khi có dữ liệu. Không thể tạo câu đúng thì null và đánh dấu lỗi fixture có đủ dữ kiện.

Khi tổng phút bằng nhau, duyệt theo ngày trong tuần rồi giờ bắt đầu và logical ID tăng dần, vẫn hiển thị đồng hạng. Nếu chỉ một phiên, dùng “Tuần này bạn dành 60 phút cho một phiên học vào thứ Hai.” với số phút và ngày từ bản lưu, bỏ ngày nếu thiếu zone. Khi thiếu hạn, vẫn dùng phân bổ theo task và ngày dù task đã lưu trữ.

Ví dụ “Tuần này bạn có 240 phút học trong 5 phiên trải trên 3 ngày. Thứ Tư có nhiều giờ học nhất với 120 phút. Công việc bắt đầu lúc 8 giờ thứ Hai chiếm 150 phút, chia thành 3 phiên. Có 2 phiên kết thúc trong vòng 24 giờ trước hạn nộp.”
