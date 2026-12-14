# W2 — Evidence

[Chỉ mục W2](../W2-availability.md) · [Kế hoạch kiểm thử](test-plan-report.md)

Đối chiếu tĩnh ngày 2026-12-14 trên `main@cc2360b`. [Roadmap W2](../../../approved-application-docs/system-design/06-implementation-roadmap.md) dùng mốc cũ hơn. Checkout hiện có code W1, còn [dev-note W1](../../dev-note/W1-student-profile.md) ghi nhận nghiệm thu của người dùng đang chờ. Các đề xuất dưới đây phục vụ lập kế hoạch.

## Backend và dữ liệu

| Bằng chứng tại baseline | Hệ quả cho W2 |
|---|---|
| [Flyway](../../../../BE/EduMate/EduMate/src/main/resources/db/migration) dừng ở [V3](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V3__create_student_profile.sql). Hồ sơ lưu múi giờ và `input_version`, chưa có giờ ngủ. Chưa thấy bảng lịch bận hoặc audit xác nhận chồng lấn. | Dự kiến thêm V4. Theo [W2-01](minor-adr.md), V4 cần thêm giờ ngủ mặc định cho cả hồ sơ cũ và mới. |
| [ProfileInput](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/domain/dto/request/ProfileInput.java) giới hạn tên trường và chuẩn hóa JSON từ trường thực gửi. [profileApi](../../../../FE/src/services/profileApi.ts) tự tuần tự hóa input. | Bổ sung hai trường giờ ngủ ở BE và FE, giữ hash lệnh W1 cũ khi không gửi trường mới. |
| [StudentProfileRepository](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/repository/StudentProfileRepository.java) khóa dòng tài khoản bằng `lockOwner`, khóa hồ sơ bằng `findByOwnerForUpdate`. [ProfileService.patch](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/service/ProfileService.java) so phiên bản dưới khóa hồ sơ. [StudentProfile.update](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/domain/entity/StudentProfile.java) tăng phiên bản khi cập nhật các trường hồ sơ. | Đề xuất dùng cùng khóa hồ sơ cho thay đổi lịch và thêm phương thức miền tăng phiên bản độc lập để tránh ghi lại thông tin hồ sơ. Mọi truy vấn nằm trên repository interface theo [AGENTS.md](../../../../AGENTS.md). |
| [V3](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V3__create_student_profile.sql) đặt khóa duy nhất trên chủ sở hữu, thao tác và khóa idempotency. [CommandReceipt](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/domain/entity/CommandReceipt.java) gán cứng HTTP 201 và đòi JSON phản hồi. | Có thể tái sử dụng cho tạo mới trả 201. Nếu cần phát lại phản hồi khác 201 hoặc không có body, phải điều chỉnh cách lưu và kiểm thử hồi quy W1. |
| [ApiError](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/common/error/ApiError.java) và [httpClient.parseError](../../../../FE/src/services/httpClient.ts) chỉ giữ `code`, `message`, `requestId`, `fieldErrors` dạng chuỗi theo trường. | Với `details` theo [D-10](../../../approved-application-docs/system-design/08-decision-register.md), phải thay cả hợp đồng BE, kiểu [ApiError FE](../../../../FE/src/types/api.ts) và bộ đọc lỗi để hộp xác nhận nhận được danh sách xung đột. |

## Giao diện

- [Router](../../../../FE/src/router/index.ts) có hai đường dẫn riêng `/availability` và `/calendar`. [AvailabilityView](../../../../FE/src/views/AvailabilityView.vue) thêm lịch tuần và ngoại lệ cả ngày qua [planStore](../../../../FE/src/stores/planStore.ts). [availabilityStore](../../../../FE/src/stores/availabilityStore.ts) từ chối cả hai thao tác ngoài mock mode. Cần bổ sung luồng API đọc, thêm, sửa, xóa và xác nhận, có thể tham khảo cách [profileApi](../../../../FE/src/services/profileApi.ts) gửi header và kiểm tra phản hồi.
- [WeekCalendar](../../../../FE/src/components/domain/WeekCalendar.vue) nhận phiên học, lịch bận theo thứ và tổng phút, mặc định hiển thị 07–22 giờ. Khi tích hợp, kiểm tra cách biểu diễn ngoại lệ theo ngày, khoảng rảnh và các khoảng ngoài khung mặc định. Không suy ra chính sách giờ nghỉ từ khung hiển thị.

## Điểm mở rộng kiểm thử

- [BackendIntegrationTests](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/BackendIntegrationTests.java) có ca W1 về quyền sở hữu, phát lại và ghi đồng thời. `cleanIsolatedDatabase` kiểm tra kết nối thực trước khi dọn dữ liệu. Giữ bước bảo vệ này và dọn bảng con V4 theo thứ tự khóa ngoại trước khi xóa hồ sơ hoặc tài khoản.
- [planStore.spec](../../../../FE/src/stores/__tests__/planStore.spec.ts) và [WeeklyCalendarView.spec](../../../../FE/src/views/WeeklyCalendarView.spec.ts) kiểm tra khi lịch bận đổi trong lúc xử lý đề xuất hoặc xung đột. Các ca này chưa chứng minh lưu lịch UC-02 qua API, tính khoảng rảnh phía server hay ghi audit trong giao dịch.

Kết quả triển khai W2 sau baseline được lưu trong [Dev-note Evidence](../../dev-note/W2-availability/evidence.md) và [Dev-note Test Report](../../dev-note/W2-availability/test-plan-report.md). Kết quả lịch sử W1 nằm tại [Test Report W1](../../dev-note/W1-student-profile/test-plan-report.md).
