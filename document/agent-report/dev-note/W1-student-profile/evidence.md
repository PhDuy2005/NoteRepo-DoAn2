# W1 — Evidence (dev-note)

## Hiện trạng kiến trúc

| Finding | Evidence | Trạng thái |
|---|---|---|
| Service truy vấn DB trực tiếp không được chấp nhận theo yêu cầu user. | Tiền refactor, service dùng `JdbcTemplate`; user yêu cầu mọi DB query nằm trong repository interfaces. | Đã thay đổi; lịch sử được giữ trong report. |
| Profile và receipt persistence qua repository interfaces. | [ProfileService.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/service/ProfileService.java), [StudentProfileRepository.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/repository/StudentProfileRepository.java), [CommandReceiptRepository.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/repository/CommandReceiptRepository.java) | Coordinator static scan PASS. Service gọi repository interfaces, nơi khai báo các query. |
| Entities/migration hiện có cho profile và receipt. | [StudentProfile.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/domain/entity/StudentProfile.java), [CommandReceipt.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/domain/entity/CommandReceipt.java), [V3 migration](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V3__create_student_profile.sql) | Source evidence về mapping, ràng buộc và vòng đời entity. |
| FE/API mode app shell render route profile. | [App.vue](../../../../FE/src/App.vue), [ProfileView.vue](../../../../FE/src/views/ProfileView.vue), [profileApi.ts](../../../../FE/src/services/profileApi.ts) | App-shell fix và browser coverage được báo trong report. |
| W1 dùng đồng hồ JVM cho timestamps. | [User.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/user/domain/entity/User.java), [W1 dev-plan DD](../../dev-plan/W1-student-profile/detail-design.md), entity và migration ở trên. | `Instant.now()` được cắt đến microsecond và lưu bằng `DATETIME(6)`. [ADR-W1-N03](minor-adr.md#adr-w1-n03--w1-profile-timestamps-use-the-application-clock) ghi nhận chênh lệch so với thiết kế dùng đồng hồ DB. |
| Request presence, validation và receipt hash. | [ProfileInput.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/domain/dto/request/ProfileInput.java), [BackendIntegrationTests.java](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/BackendIntegrationTests.java) | Binding kiểm tra trường và kiểu JSON, giữ canonical payload cho hash. |
| Draft an toàn và request chỉ có writable fields. | [ProfileView.spec.ts](../../../../FE/src/views/ProfileView.spec.ts), [profileApi.spec.ts](../../../../FE/src/services/profileApi.spec.ts) | Test deferred create/update, hai dạng conflict và retry. Test transport đối chiếu cả body và headers. |

## Kết quả thực tế

Xem [Test Report](test-plan-report.md) để đối chiếu lệnh, kết quả, artifacts và giới hạn kiểm chứng theo từng phiên bản.
