# W9 · Test Plan / Report

[Chỉ mục](../W9-replan.md) · [AC](acceptance-criteria.md) · [Ma trận đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md)

## Test Plan

| ID | Mức và kịch bản | Kết quả mong đợi |
|---|---|---|
| T01 | API/MySQL trên schema mới và migration từ baseline. Generate payload cũ, REPLAN đúng/sai owner, tuần hết hạn, thiếu Active, key retry và key khác mode. GET/SSE sau restart. | Giữ dữ liệu cũ, đúng mode, đúng ownership, một run cho replay hợp lệ. Diff gắn base revision lưu thật. |
| T02 | Engine/snapshot với clock cố định. E25–E27, trước/đúng/sau startAt và endAt, đến biên tuần, ngày địa phương; past/ongoing/pin/checked-in, override đã lưu và ghim vi phạm lịch bận. | Ràng buộc hard đạt theo oracle độc lập, protected giữ 100%, ghim xung đột có bằng chứng và không xuất bản nháp. |
| T03 | Engine/provider contract cả bốn chiến lược, dùng transport fixture cho AI. Partial, Missed, unreported past, task hết effort/archived/overdue, reservation tuần khác, slot thiếu hoặc không có slot, fallback và timeout. | Remaining dựa trên W8, không overcommit, thứ tự W5 đúng, cảnh báo phần chưa xếp. Cả candidate thường và fallback qua verifier. |
| T04 | API/MySQL E18/E19. Dùng barrier và clock để đổi task, busy, pin/Active hoặc vượt mốc start trước capture/publish/Apply; thử nháp superseded, request thiếu precondition, Apply lặp và tình huống nháp rỗng/theo W9-04. | Dữ liệu lỗi thời trả lỗi có thể phục hồi hoặc run STALE. Không partial write. Apply hợp lệ tạo đúng một revision/receipt. |
| T05 | MySQL check-in cạnh tranh với publish/Apply theo cả hai thứ tự; check-in cũ và phiên bù mới, kiểm allocation gốc và ledger sau reload. | Phiên vừa bảo vệ không bị thay đổi. Credit đúng một lần vào allocation thực hiện; bảo toàn planned, actual, mẫu số theo D-09/W8. |
| T06 | FE unit và browser /planner với API thật. CTA, 1/2 Missed, ONE_OFF mới/cũ/khác tuần, diff giữ/thêm/bỏ/dời, đóng/mở tiến độ, đổi tuần, lỗi stale, hủy và xác nhận Apply. | Active chỉ đổi sau xác nhận thành công, review và cảnh báo đúng, reload đọc đúng Active và tổng kết. |
| T07 | Regression W6 Generate/Apply, W7 manual/pin/history, W8 close-week và archive D-09; đối chiếu summary đã chốt cả khi tải lại sau restart. Review ranh giới repository/service. | Snapshot chốt giữ nguyên, các luồng cũ đạt gate hiện hành, truy vấn runtime ở đúng lớp. |

Chạy backend theo [CI của repo](../../../../.github/workflows/backend-ci.yml) từ `BE/EduMate/EduMate` với MySQL test cô lập. Chạy `npm.cmd test` và `npm.cmd run build` từ `FE`. Chạy browser với service thật và fixture owner riêng. Khi triển khai, báo cáo lệnh thực tế, commit, ID run/revision hoặc request, kết quả từng ca và báo cáo CI nếu đã chạy.

## Test Report

**NOT RUN** cho T01–T07. W9 hiện ở giai đoạn lập kế hoạch.
