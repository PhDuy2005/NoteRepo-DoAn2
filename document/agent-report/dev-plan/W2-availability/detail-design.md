# W2 — Detail Design

[Chỉ mục](../W2-availability.md) · [Yêu cầu](requirements.md) · [Baseline](evidence.md) · [Quyết định W2](minor-adr.md)

Đây là thiết kế đề xuất cho UC-02. Áp dụng các quyết định W2-01 đến W2-04. Tên trường và cách biểu diễn khoảng ngủ dưới đây là đề xuất kỹ thuật.

## 1. Lưu lịch gốc và bằng chứng xác nhận

Theo [thiết kế DB](../../../approved-application-docs/system-design/03-database-design.md) và [V3 hiện tại](evidence.md), thêm Flyway V4 sau khi kiểm tra số migration với W3.

- `busy_block` có id, owner_id tham chiếu student_profile, title sau trim 1–160 ký tự, kind, weekday, local_date, start_minute, end_minute, thời điểm tạo/sửa và archived_at. CHECK buộc WEEKLY có thứ ISO 1–7 và ngày null, ONE_OFF có ngày và thứ null. Kiểm tra tường minh IS NOT NULL cho trường bắt buộc từng nhánh. Dùng số nguyên `0 ≤ start < end ≤ 1440`. Tạo unique (owner_id,id) và hai index theo (owner_id,kind,weekday,archived_at) và (owner_id,local_date,archived_at).
- `manual_override_audit` chỉ thêm bản ghi. V4 chỉ nhận BUSY_BLOCK_OVERLAP, actor bằng owner, FK ghép (owner_id,busy_block_id), lưu thời điểm và JSON mô tả thao tác, đầu vào đã chuẩn hóa, ID cùng khoảng trùng tại lúc xác nhận. Archive vẫn giữ liên kết. Để V6 bổ sung đích allocation và ràng buộc XOR khi đã có bảng phiên.
- Dùng `command_receipt` V3. Giữ đường tạo 201 và cách đọc JSON cũ của W1. Với lệnh W2, lưu đúng mã 201/200/204 và JSON chứa version trả về cùng body nếu có. Khi phát lại 204 chỉ trả header, tránh ghi SQL NULL vào response_json. Không lưu token. Thời hạn theo W2-04.

### Giờ ngủ trong hồ sơ · W2-01

- V4 thêm hai cột số phút nguyên NOT NULL vào `student_profile`, gồm `sleep_start_minute` mặc định 1380 và `wake_minute` mặc định 420. Áp dụng cho hồ sơ V3 hiện có và hồ sơ mới. Giữ nguyên dữ liệu W1 khác.
- Đề xuất một khoảng ngủ mỗi đêm, bắt đầu ngày D ở phút B, thức ngày D+1 ở phút W. Mốc 24:00 là B = 1440. Trên giao diện, ghi rõ “24:00 (nửa đêm)” để tránh nhầm 01:00 hôm sau với giờ đi ngủ sớm. Không dùng phép chia dư để hợp thức hóa giờ sau nửa đêm.
- CHECK tại DB và kiểm tra tương đương ở BE, FE với `0 ≤ W < B ≤ 1440` và `1440 − B + W ≥ 360`. Điều kiện W < B là giả định kỹ thuật cho một chu kỳ ngủ ngắn hơn một ngày. Ví dụ 24:00–06:00 hợp lệ, 24:00–05:59 thiếu một phút. Hiển thị thời lượng khi chỉnh, báo rõ lỗi giới hạn trên form.
- Mở rộng GET/POST/PATCH `/api/v1/profile` với `sleepStartMinute` và `wakeMinute`. POST thiếu trường dùng mặc định tương ứng. PATCH thiếu trường giữ giá trị đang lưu, kiểm tra cả cặp sau khi ghép dưới khóa W1. Từ chối null, sai kiểu hoặc ngoài miền với 400 VALIDATION_FAILED. Không đổi hash lệnh W1 cũ. Khi phát lại receipt cũ thiếu hai trường, giữ phản hồi gốc và GET hồ sơ hiện hành trước khi chỉnh.
- Cho sửa tại [ProfileView](../../../../FE/src/views/ProfileView.vue), liên kết từ /availability. Dùng If-Match và cơ chế tăng inputVersion hiện có của W1 đúng một lần khi lưu, không tăng thêm ở availability. Vô hiệu hóa dữ liệu tuần đã tải và xác nhận trùng cũ, đọc lại khoảng rảnh khi trở về lịch. Không sửa các khung bận.

## 2. Hợp đồng HTTP dự kiến

Dựa trên [API UC-02 và từ điển lỗi](../../../approved-application-docs/system-design/04-api-contract.md). Các đường dẫn dưới đây tương đối với `/api/v1/availability`. Dùng CurrentUser.id và quyền USER. Từ chối 401 khi thiếu xác thực, 403 khi thiếu quyền, 404 PROFILE_REQUIRED nếu thiếu hồ sơ, 404 RESOURCE_NOT_FOUND với ID ngoài phạm vi. Không nhận owner từ client.

| Lệnh | Đầu vào | Thành công |
|---|---|---|
| GET /blocks | weekStart tùy chọn, ngày thứ Hai ISO | 200 danh sách mẫu tuần và khung một lần thuộc tuần, bỏ bộ lọc thì lấy toàn bộ khung còn hiệu lực |
| GET /slots | weekStart bắt buộc | 200 tuần, múi giờ, bảy ngày với intervals, availableMinutes, dailyBudgetMinutes và tổng availableMinutes tuần |
| POST /blocks | Khung mới | 201 khung đã lưu kèm id |
| PATCH /blocks/{id} | Đủ trường của khung thay thế | 200 khung sau sửa |
| DELETE /blocks/{id} | Không body | 204 sau archive |

Ví dụ hai dạng lệnh tạo theo [mô hình miền](../../../approved-application-docs/system-design/02-domain-model.md).

~~~json
{"title":"Học trên lớp","kind":"WEEKLY","weekday":1,"startMinute":540,"endMinute":660}
~~~
~~~json
{"title":"Bận cả ngày","kind":"ONE_OFF","localDate":"2027-01-06","startMinute":0,"endMinute":1440}
~~~

Trả `X-Input-Version` theo cùng snapshot với dữ liệu. PATCH và DELETE cần `If-Match: "input-<n>"`, thiếu trả 428 PRECONDITION_REQUIRED. POST kiểm tra nếu gửi. POST và DELETE cần `Idempotency-Key`, PATCH hỗ trợ. Sai định dạng, thiếu key bắt buộc, trường lạ, ngày hoặc khoảng sai trả 400 VALIDATION_FAILED. FE gửi cả hai header khi ghi. Kiểm tra CORS và giữ hợp đồng W1.

## 3. Một giao dịch ghi cho mỗi lệnh

Theo [khóa theo chủ sở hữu](../../../approved-application-docs/system-design/01-system-architecture.md), [xác nhận xung đột](../../../approved-application-docs/system-design/04-api-contract.md) và [AGENTS.md](../../../../AGENTS.md).

1. Sau xác thực và kiểm tra cấu trúc, khóa hồ sơ qua `StudentProfileRepository.findByOwnerForUpdate`. Tra cứu đích theo owner, kể cả bản ghi đã archive để kiểm tra quyền trước replay. Mọi truy vấn, khóa và ghi qua repository interface. Service điều phối transaction và nghiệp vụ.
2. Với key, tra receipt theo owner, operation và key. So hash của method, đường dẫn có ID, body chuẩn hóa kể cả xác nhận và precondition. Trùng trả kết quả gốc trước khi xét version hiện tại. Khác trả 409 IDEMPOTENCY_CONFLICT. Với lệnh mới, loại đích đã archive, so version, sai trả 409 STALE_INPUT.
3. Khi tạo/sửa, loại chính ID đang sửa và khung đã archive. Hai khoảng giao nếu `a.start < b.end && b.start < a.end`. Hai mẫu so cùng thứ, hai ngày so cùng ngày, cặp hỗn hợp so thứ của ngày. Khi sửa/tạo mẫu tuần, kiểm tra cả ngoại lệ cùng thứ ngoài tuần đang xem vì mẫu áp dụng nhiều tuần. Tách cảnh báo này khỏi việc trừ giờ ngủ.
4. Nếu trùng, trả 409 BUSY_CONFLICT với `details.conflicts` gồm ID, thứ/ngày và phần giao, cùng `details.confirmationFingerprint`. Tính SHA-256 trên owner, thao tác, đích, version, nội dung khung và snapshot xung đột sắp theo ID. Loại key và trường xác nhận khỏi fingerprint. Chưa ghi dữ liệu. Khi người dùng đồng ý, gửi nội dung cũ kèm `confirmBusyOverlap=true`, fingerprint và key mới. Tính lại dưới khóa. Chỉ chấp nhận khi khớp, sai thì cảnh báo mới hoặc báo stale khi version đổi. Nếu xung đột đã biến mất, yêu cầu tải lại trước khi gửi lệnh mới.
5. Lưu khung hoặc archive, thêm audit nếu xác nhận, tăng inputVersion đúng một lần qua phương thức miền của StudentProfile và ghi receipt nếu dùng key. Bất kỳ lỗi nào cũng rollback toàn bộ. Không chờ người dùng trong transaction.

## 4. Tính khoảng rảnh để dùng lại ở W5

Theo [TimeInterval](../../../approved-application-docs/system-design/02-domain-model.md), [FR-SCHEDULE-002](../../../approved-application-docs/functional-requirement/schedule-availability.md#fr-schedule-002) và [E02/E03](../../../approved-application-docs/system-design/07-evaluation-strategy.md).

1. AvailabilityQuery đọc hồ sơ và khung trong cùng snapshot nhất quán. Hàm thuần nhận tuần địa phương, mẫu tuần, ngoại lệ và chính sách nghỉ. Triển khai mỗi mẫu đúng một lần trong tuần, lọc ngoại lệ theo [thứ Hai, thứ Hai kế tiếp).
2. Mỗi ngày thêm phần ngủ từ đêm trước [0,W) và phần đêm nay [B,1440), bỏ khoảng rỗng, kể cả khi tính ngày đầu và cuối tuần. Với mặc định, hai phần là [0,420) và [1380,1440). Sắp theo đầu rồi cuối, hợp khoảng giao hoặc kề bằng cách giữ điểm cuối lớn nhất. Chỉ khi tính hợp mới gộp khoảng kề. Duyệt từ phút 0 đến 1440 lấy mọi khoảng trống dương, kể cả dưới 30 phút. Chi phí sắp xếp O(n log n) với n khoảng trong tuần.
3. Trả ngày địa phương, startAt/endAt UTC và durationMinutes cho từng khoảng. Phút 1440 là đầu ngày kế tiếp. Cộng phút trước khi định dạng giờ. Ví dụ với giờ ngủ mặc định, bận 9–11 và 10–12 giờ thì rảnh 7–9 và 12–23 giờ, tổng 780 phút. Với trần học 240 phút, ngân sách sơ bộ là min(780,240). W5 xử lý các phiên được bảo vệ và thời gian nghỉ giữa phiên. Không lưu slot hoặc sửa lịch học ở W2.

## 5. Tích hợp giao diện

Theo [baseline FE](evidence.md) và [kiến trúc giao diện](../../../approved-application-docs/system-design/01-system-architecture.md).

- Dùng AvailabilityView, component UI sẵn có và availabilityStore với client typed riêng. Tách nguồn mock. Mở tuần hiện tại theo múi giờ hồ sơ, cho chuyển tuần. Mở rộng WeekCalendar để thấy cả khoảng ngoài 07–22 giờ, khung một lần, giờ nghỉ và khoảng rảnh. Giữ hành vi màn hình /calendar. Hiện tổng giờ và phút rảnh của tuần, phân biệt với trần học.
- Form tiếng Việt cho phép lặp theo thứ hoặc một lần theo ngày, chọn nhanh cả ngày hoặc một buổi bằng giờ cụ thể, hỗ trợ kết thúc lúc 24:00. Hướng dẫn tách lịch qua đêm thành hai khung độc lập. Nêu rõ sửa/xóa mẫu ảnh hưởng mọi tuần, xác nhận trước xóa.
- Cảnh báo nêu từng khoảng trùng, kể cả ngày ở tuần khác. Cho sửa lại, hủy hoặc xác nhận theo W2-02. Mở rộng ApiError và parseError để giữ details. Khi stale, giữ form, bỏ fingerprint cũ, tải lại và yêu cầu xem lại. Khi mất phản hồi, chỉ thử lại cùng key cho cùng lệnh. Không tự gửi lại sau 401.
- Sau ghi, tải lại blocks và slots. Chỉ ghép hai kết quả cùng tài khoản, tuần và version. Nếu lệch, tải lại có giới hạn rồi hiện nút thử lại. Xóa state khi đổi tài khoản, bỏ phản hồi muộn. Thiếu hồ sơ thì dẫn tới /profile. Phân biệt đang tải, lỗi, chưa có lịch bận và hết giờ rảnh.
