# W3 — Detail Design

[Chỉ mục W3](../W3-courses.md) · [Hiện trạng](evidence.md) · [Quyết định đã duyệt](minor-adr.md)

## 1. Dữ liệu

Đề xuất theo [thiết kế DB](../../../approved-application-docs/system-design/03-database-design.md) và [V3–V4](evidence.md). Flyway V5 tạo `course` với id BIGINT tự tăng, owner_id tham chiếu student_profile(user_id), name VARCHAR(160), code VARCHAR(32) và instructor VARCHAR(120) nullable, color CHAR(7), archived_at DATETIME(6) UTC nullable. UNIQUE(owner_id,id) để W4 tạo FK ghép. Index (owner_id,archived_at,name,id) hỗ trợ phân trang ổn định. Không đặt unique toàn cục cho mã môn.

Trim trước khi kiểm tra độ dài, từ chối tên trắng, chuyển mã và giảng viên rỗng thành null. Chỉ nhận màu khớp `^#[0-9A-Fa-f]{6}$`. Từ chối trường lạ, kể cả ownerId và priority. Đặt truy vấn trên interface CourseRepository theo [AGENTS.md](../../../../AGENTS.md). Service điều phối nghiệp vụ và giao dịch.

## 2. Hợp đồng đề xuất

Theo [API UC-03](../../../approved-application-docs/system-design/04-api-contract.md) và [tiền lệ W2](evidence.md), dùng tiền tố `/api/v1/courses`. Lấy owner từ CurrentUser, yêu cầu USER, không cấp quyền đọc chéo cho ADMIN. DTO trả id, name, code, instructor, color, archivedAt. Trả X-Input-Version nhất quán với dữ liệu đọc hoặc kết quả lệnh.

| Phương thức và hậu tố | Đầu vào và kết quả |
|---|---|
| GET danh sách | page ≥ 0, size 1–100, archived=false mặc định. Đề xuất true chỉ lấy môn lưu trữ. Trả 200 PageResponse, sắp name rồi id. |
| GET /{id} | 200 DTO của chủ sở hữu, kể cả khi đã lưu trữ để tra cứu. |
| POST danh sách | name, color, code?, instructor? → 201 DTO. |
| PATCH /{id} | 200 DTO. Chỉ cập nhật trường gửi lên, null xóa trường tùy chọn. Từ chối sửa môn đã lưu trữ. |
| GET /{id}/archive-impact | 200 gồm ID task liên kết, ID task và phiên bị ảnh hưởng, trạng thái chặn và fingerprint. Chỉ đọc. |
| POST /{id}/archive | confirm=true và fingerprint từ lần xem trước → 200 gồm môn đã lưu trữ và tác động thực tế. |

## 3. Giao dịch và xác nhận

Theo [kiến trúc](../../../approved-application-docs/system-design/01-system-architecture.md), [domain](../../../approved-application-docs/system-design/02-domain-model.md) và W3-01, đề xuất trình tự sau.

1. Kiểm tra quyền, định dạng và Idempotency-Key cho các lệnh ghi, kể cả PATCH để phục hồi mất phản hồi. PATCH và archive cần `If-Match: "input-<n>"`. Thiếu phiên bản trả 428, sai định dạng hoặc dữ liệu trả 400.
2. Khóa hồ sơ bằng findByOwnerForUpdate, thiếu trả 404 PROFILE_REQUIRED. Tra cứu tài nguyên bằng owner và id trước khi trả receipt, khác chủ hoặc không tồn tại cùng trả 404.
3. So receipt theo owner, operation, key và hash của phương thức, đường dẫn, nội dung chuẩn hóa, điều kiện phiên bản. Trùng khớp trả kết quả cũ trước khi kiểm tra stale hoặc trạng thái lưu trữ. Đổi nội dung trả 409 IDEMPOTENCY_CONFLICT. Lệnh mới có phiên bản cũ trả 409 STALE_INPUT.
4. Khi lưu trữ, tính lại tác động dưới khóa. Fingerprint ràng buộc owner, course, phiên bản, danh sách ID đã sắp và trạng thái chặn. Thiếu xác nhận hoặc dấu không khớp trả 409 ARCHIVE_CONFIRMATION_REQUIRED. Không dùng lại xác nhận sau thay đổi. Chặn lệnh mới trên môn đã lưu trữ.
5. Ghi thay đổi, tăng input_version một lần và lưu receipt trong cùng giao dịch. Lỗi ở bất kỳ bước nào phải rollback toàn bộ.

### Hợp đồng tích hợp Archive Impact và cổng W4

**Nguyên nhân finding:** `SchemaCheckedCourseArchiveImpactReader` suy tác động từ sự tồn tại của bảng trong `information_schema`. Schema chưa có bảng cho kết quả rỗng; có bảng thì 503, dù course có thể không có dependency. Metadata schema không xác định được dữ liệu, quyền owner hay tính đầy đủ của impact. Không suy empty từ việc thiếu bảng hoặc provider.

**Thiết kế dự kiến cho finding:** `CourseArchiveImpactReader` là cổng được CourseService gọi trong cùng transaction với preview/confirm. Mỗi module tích hợp cài `CourseArchiveDependencyProvider` cho `TASK` hoặc `SESSION`, nhận `(ownerId, courseId)` và trả tập Dependencies đầy đủ trong transaction hiện hành bằng truy vấn repository theo owner. Cấu hình mỗi module có lifecycle tường minh: `NOT_IMPLEMENTED` không đòi provider và biểu thị module chưa được phát hành; `INTEGRATED` đòi đúng một provider và successful complete read. `INTEGRATED` với tập rỗng nghĩa là đã đọc thành công và không có dependency. Thiếu/sai trạng thái, provider thiếu/trùng/thừa, exception, null result/list hoặc ID không hợp lệ phải fail closed thành `503 ARCHIVE_IMPACT_UNAVAILABLE`, không lưu thay đổi. Không dùng metadata bảng để chọn lifecycle.

**Giao dịch và concurrency cho provider tương lai:** Provider tham gia transaction caller và truy vấn repository interface; không mở transaction độc lập hoặc đọc ngoài owner. Mọi mutation có thể đổi kết quả impact khóa cùng StudentProfile của owner (`findByOwnerForUpdate`) trước khi đổi dữ liệu và tăng `inputVersion` trong cùng transaction. Mutation gán course kiểm tra active course cùng owner dưới cùng khóa. Preview và confirm đều đọc lại provider; thay đổi giữa hai lượt làm input version/fingerprint cũ bị từ chối. Provider phải đánh giá lại điều kiện phụ thuộc thời gian tại từng lượt đọc. Giao dịch confirm vẫn bao gồm archive và receipt hiện hữu để rollback toàn bộ khi provider lỗi.

**Phạm vi chính sách:** D-09 đã được owner phê duyệt ngày 2026-12-15; contract dữ liệu không tự thực thi policy. Dùng [D-09 chi tiết](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md) cho completed/unfinished task, session protection, revision application, history, progress denominator và atomicity. Không triển khai module Task/Session trong W3.

**Cổng bắt buộc W4 và phase tiếp theo:** Khi từng module sẵn sàng, tích hợp provider thật cho Task/Session, cấu hình `INTEGRATED`, chứng minh không-dependency vẫn preview/archive được, dependency thật trả impact đúng và có owner isolation. Kiểm tra assignment vào course archived/sai owner, tính nhất quán giao dịch/khóa/version khi mutation cạnh tranh preview-confirm, provider failure rollback course/version/receipt, và archive thật với linked entities/historical records theo D-09 đã duyệt. Các mốc: W4 task archive; W5 session/history protection và fail-closed nếu chưa có Apply an toàn; W6 atomic archive+revision Apply; W8 progress snapshot/ledger; W9 replan giữ thống kê lịch sử. Hoàn thành AC09/T08 chỉ với end-to-end evidence trên real modules; test doubles chỉ xác minh contract/lỗi. Không tạo plan W4 placeholder.

## 4. Giao diện

Theo [hiện trạng FE](evidence.md) và [kiến trúc FE](../../../approved-application-docs/system-design/01-system-architecture.md), dùng client TypeScript và store riêng cho môn thật, tách UUID mẫu. Giữ bố cục thẻ, BaseTextField, BaseButton và FeedbackBanner. Hiển thị tên kèm màu, mã và giảng viên nếu có. Bổ sung phân trang, trạng thái tải, rỗng, lỗi, sửa và hộp thoại nêu rõ tác động. Hủy không gửi lệnh. Sau lưu tải lại trang thích hợp, lùi trang nếu trang cuối rỗng.

Hiển thị lỗi bằng tiếng Việt. Khi 409 giữ dữ liệu nhập, tải lại và yêu cầu xem lại trước khi gửi mới. Khi mất phản hồi, chỉ thử lại đúng lệnh với cùng khóa và phiên bản. Sau replay đọc lại dữ liệu mới nhất. Khi đổi tài khoản xóa state và bỏ qua phản hồi cũ. Không trộn task mẫu vào kết quả xem trước.
