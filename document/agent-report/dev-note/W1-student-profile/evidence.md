# W1 — Evidence (dev-note)

## Hiện trạng kiến trúc

| Finding | Evidence | Trạng thái |
|---|---|---|
| Service truy vấn DB trực tiếp không được chấp nhận theo yêu cầu user. | Tiền refactor, service dùng `JdbcTemplate`; user yêu cầu mọi DB query nằm trong repository interfaces. | Đã thay đổi; lịch sử được giữ trong report. |
| Profile và receipt persistence qua repository interfaces. | [ProfileService.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/ProfileService.java), [StudentProfileRepository.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/StudentProfileRepository.java), [CommandReceiptRepository.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/CommandReceiptRepository.java) | Coordinator static scan PASS; service injects interfaces, repository chứa query methods. Post-refactor MySQL verification PASS theo report. |
| Entities/migration hiện có cho profile và receipt. | [StudentProfile.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/StudentProfile.java), [CommandReceipt.java](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/profile/CommandReceipt.java), [V3 migration](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V3__create_student_profile.sql) | Source evidence; không tự chứng minh runtime. |
| FE/API mode app shell render route profile. | [App.vue](../../../../FE/src/App.vue), [ProfileView.vue](../../../../FE/src/views/ProfileView.vue), [profileApi.ts](../../../../FE/src/services/profileApi.ts) | App-shell fix và browser coverage được báo trong report. |

## Kết quả thực tế

Chỉ [Test Report](test-plan-report.md) là nguồn authoritative về lệnh, kết quả, artifacts và verification limits. Mọi BE outcome trước repository refactor được dán nhãn pre-refactor.
