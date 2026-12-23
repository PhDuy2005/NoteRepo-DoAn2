# W8 · Detail Design

[Chỉ mục](../W8-progress.md)

### Giao diện

- Lịch tuần dùng cờ `checkInEligible` từ allocation hiện hành để mở đúng thao tác. Nút Hoàn thành gửi trực tiếp, hai nút Hoàn thành một phần và Bỏ lỡ mở form hiện có. Form học một phần gửi phút đã học và ước lượng còn lại qua hai trường riêng. Form bỏ lỡ nhận lý do tùy chọn.
- UI dùng `If-Match` của revision đang mở. Nếu mất phản hồi, lần thử lại có cùng payload và revision tái dùng idempotency key. Khi máy chủ báo xung đột, form vẫn mở và lịch tải lại để người dùng kiểm tra. Sau khi ghi, lịch tải lại trạng thái phiên, công việc và tổng kết tuần.
- Route `/progress` và lịch tuần hiển thị cùng dữ liệu tổng kết từ API. Hiển thị trường hợp chưa có phiên kết thúc, tiến độ đã chốt và gợi ý tái lập kế hoạch khi backend trả cờ. W9 sẽ cung cấp thao tác tự động.

- Flyway V13 tạo bảng ledger với unique riêng logical ID và executed allocation ID, khóa ngoại ghép và check constraint cho hạch toán. V12 dành cho W7.
- `CheckedInSessions` là port đọc của planning. Projection chỉ gắn kết quả vào allocation có cùng task và khoảng thời gian như allocation đã thực thi. Planning Snapshot loại phiên đã check-in khỏi reservation liên tuần.
- `PlanSessionRepository.startedAtEffectiveRevision` dùng appliedAt và revisionNo để truy lịch sử mỗi tuần. `WeeklyProgressFacts` loại trùng theo logical ID trước khi xét endAt. Các truy vấn persistence thuộc repository interface.
- `WeeklyProgressReader.read` nối hai truy vấn owner/plan-scoped và lọc ledger theo `recordedAt <= asOf`. Service nhận biên tuần và cutoff tường minh, đọc trong transaction read-only với REPEATABLE_READ. Phần này dùng được cho API tổng kết sau khi chốt W8-03.
- Lịch tuần đọc outcome và actual từ revision API. Dialog có trạng thái đang gửi, lỗi lưu và ô lý do bỏ lỡ tùy chọn cho luồng API tương lai.

### Ghi check-in và chốt tuần

- V14 bổ sung ước lượng của người dùng, input version và ledger version vào ledger. `weekly_progress_snapshot` lưu kết quả đã chốt cùng ID allocation và version.
- POST check-in dùng khóa profile theo owner như W7/Apply. Lệnh xác thực plan/revision theo owner, chuẩn hóa payload và kiểm replay trước kiểm stale. Khi ghi mới, allocation hiện hành phải trùng task và khung giờ với lần bắt đầu đã commit của logical ID. Request trả 201 từ receipt gốc, kể cả khi replay sau đổi revision hoặc chốt tuần.
- Credit, cập nhật task, ledger, input version và command receipt cùng transaction. Ledger giữ actual và ước lượng còn lại để tham khảo. Draft cũ được đánh dấu stale qua input version. Lịch tuần chỉ hiển thị thao tác cho allocation có `checkInEligible`.
- GET progress trả số liệu tới `asOf`. D-09 lấy allocation có hiệu lực lúc bắt đầu và chỉ đếm phiên đã kết thúc. Planned minutes gồm lịch sử đã bắt đầu và tương lai của Active, tính một lần mỗi logical ID. Actual tính báo cáo tới cutoff, kể cả khi allocation chưa kết thúc.
- Job định kỳ chốt tại biên thứ Hai theo timezone hồ sơ. GET có thể ghi cùng snapshot nếu đến biên trước lượt job, qua khóa owner và unique theo plan. Từ biên chốt đã từ chối ghi mới, kể cả lúc snapshot chưa được tạo. Tuần có snapshot trả lại dữ liệu lưu. `ledgerVersion` là phiên bản ledger theo owner tại cutoff. Chưa có thao tác restatement.

## Tích hợp amendment W7-01

Logical ID của phiên thay thế độc lập với phiên gốc. W8 dùng projection và ledger hiện có để chọn allocation có hiệu lực tại startAt và quy credit. D-09 đếm hai phiên ở hai mốc endAt. Khi vừa dời, phút kế hoạch đã chứa bản thay thế trong Active nhưng mẫu số chỉ chứa phiên gốc cho đến khi bản thay thế kết thúc.
