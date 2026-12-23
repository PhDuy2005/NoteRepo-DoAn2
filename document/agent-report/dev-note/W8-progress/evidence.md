# W8 · Evidence

[Chỉ mục](../W8-progress.md) · [Kết quả chạy](test-plan-report.md#test-report)

Cây làm việc trên HEAD `95bb585` cùng các thay đổi W7/W8 chưa commit. MySQL dành riêng cho W8 dev ở `127.0.0.1:13678`. Schema tích hợp Spring là `edumate_test`. Schema migration riêng là `app_test`. Bộ kiểm thử kiểm tra URL datasource hiệu lực và catalog trước khi ghi fixture.

- Source schema tại `BE/EduMate/EduMate/src/main/resources/db/migration/V13__session_check_in.sql` và `V14__progress_summary.sql`.
- Source backend tại module `progress` và các điểm tích hợp `PlanningQueryService`, `PlanningSnapshotService`, `PlanSessionRepository` và `ArchivePreparationService`.
- `ProgressCommandIntegrationTest.courseArchivePublishesRevisionWhileKeepingCheckInAndClosedWeekHistory` chạy Course Archive and Apply sau khi ghi partial. Trước khi truyền cờ check-in từ protected allocation vào candidate, ca này tái hiện `PLAN_INVALID`. [XML tái hiện lỗi](../../../../.tmp/w78-w8-dev/archive-red/test-results/test/TEST-com.uit.se.doan2.edumate.ProgressCommandIntegrationTest.xml)
- XML lượt kiểm lại xác nhận revision mới chỉ chứa logical ID đã check-in và ledger vẫn trỏ đến allocation thực thi trong revision gốc. Snapshot đã lưu được đọc lại sau khi xóa persistence context. Ca `creditsOnceCapsEffortAndPersistsClosedSnapshot` kiểm tra thêm archive thành công sau chốt và đọc lại snapshot không đổi. [XML kiểm lại](../../../../.tmp/w78-w8-dev/archive-finish-final-build/test-results/test/TEST-com.uit.se.doan2.edumate.ProgressCommandIntegrationTest.xml) · [Log Gradle](../../../../.tmp/w78-w8-dev/archive-finish-final.log)
- Source FE tại `planningApi.ts`, `WeeklyCalendarView.vue` và `SessionCheckInDialog.vue`.
- XML từng suite ở `BE/EduMate/EduMate/build/test-results/test` sau lượt Gradle liệt kê trong báo cáo. Cây dùng chung có thể ghi đè kết quả này khi chạy suite khác.
- Lượt QA độc lập dùng MySQL 8.4.13 tại `127.0.0.1:13677` với `edumate_test`, `app_test` và `w78_browser` riêng theo loại kiểm thử. Xem [kết quả tích hợp](test-plan-report.md#kiểm-chứng-tích-hợp-độc-lập), [log datasource](../../../../.tmp/w78-qa/final-be-runtime.log) và [bảng đối chiếu ca kiểm](../../../../.tmp/w78-qa/independent-matrix.md).

## F03 · Evidence remediation

Test tích hợp trên MySQL xác nhận allocation cũ còn trong revision gốc, phiên dời giữ logical ID nhưng mapping planned/eligible chọn ID allocation gốc; phiên dời bị từ chối check-in và không tạo ledger. Đây là kiểm thử với fixture và đồng hồ kiểm soát, không phải bằng chứng browser cho ca lịch sử. [Chi tiết](acceptance-criteria.md#f03--kiểm-tra-phân-bổ-lịch-sử).

## Final Remediation · owner duyệt 2026-12-23

[PlanningCommandIntegrationTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/PlanningCommandIntegrationTest.java) dùng MySQL và clock cố định để đối chiếu allocation gốc trước/sau, thay đổi thời gian, eligibility, ID và allocation ledger, một credit khi replay và ranh giới endAt của D-09. Ca riêng kiểm dời phiên chưa bắt đầu cùng task giữ ID. [Kết quả MySQL và browser](test-plan-report.md#final-remediation--owner-duyệt-2026-12-23).
