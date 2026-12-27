# W9 · Test Plan / Report

[Chỉ mục](../W9-replan.md) · [AC](acceptance-criteria.md) · [Ma trận đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md)

## Test Plan

| ID | Mức và kịch bản | Kết quả mong đợi |
|---|---|---|
| T01 | MySQL/API. Nâng từ V14 đã áp dụng lên V15, đối chiếu checksum lịch sử với run cũ có key và nhiều run QUEUED/RUNNING cùng owner/tuần, gồm run hết hạn. POST bỏ mode và GENERATE explicit. Old GENERATE replay sau khi có Active. New Generate gặp Active current/next. REPLAN manual không tín hiệu, tuần trước/tới, thiếu Active, owner khác, payload sai mode và key khác mode. GET/SSE sau reload. | Chỉ một run cũ còn hạn trong mỗi lane được giữ, các key vẫn replay đúng terminal/run. Replay 202 cùng run kể cả Active/scope đổi, key mismatch 409, new Generate 409 REPLAN_REQUIRED. REPLAN chỉ nhận current Active của owner có cửa sổ. Revision và receipt cũ còn nguyên. |
| T02 | MySQL race với barrier. GENERATE queued trước khi Apply tạo Active; Active đổi sau capture; đồng thời GENERATE/REPLAN và hai REPLAN cùng owner/tuần với khác key; đổi tuần, pin/task/lịch bận và startAt khi compute/publish/Apply. Bao gồm E18/E19. | Replay luôn trước checks mutable. Lane áp dụng cho cả hai mode. Queued GENERATE gặp Active bị STALE; không nháp vượt mode. Không supersede nháp/lịch khi terminal stale hoặc mất claim. |
| T03 | Snapshot/worker/MySQL. Tạo Active bằng strategy A rồi replan strategy B. Seed source khác, reasonFacts gồm null và JSON, audit provenance thủ công, pin, checked-in (kể cả check-in sớm), past/ongoing. Thử pinned row có override origin cũ nhưng overlap mới không được audit bao phủ. E25–E27 và múi giờ khác UTC. | Copy toàn bộ metadata protected, source mới chỉ cho allocation thực sự mới. Provenance cũ không cấp waiver cho conflict mới. Live verifier chặn pin xung đột. Past/ongoing/pin reservations đúng, bảo toàn ledger attribution. |
| T04 | Engine/revision query. Candidate AI cho ID giả, reorder, exact tuple, lệch giờ, retask, nhiều match ambiguous và duplicate candidate. Bù việc quá khứ và reload diff. | Server bỏ ID AI, deterministic tie-break một-một với base trùng, verifier từ chối candidate duplicate, exact match giữ ID, khác tuple remove/add và allocation bù có ID mới. |
| T05 | MySQL/API. Empty watermark adoption, legacy MISSED version 0, ONE_OFF baseline và new marker. Create/discard/fail/stale giữ dấu. Manual revision/Apply và archive không advance. Apply thành công, rollback receipt/ack, replay sau tín hiệu mới, restart và biên tuần. Check-in/ONE_OFF mới trong compute/review và hai thứ tự lock với Apply. | Chỉ tập signal của nháp đã Apply được lưu và đọc lại sau restart; phiên khác tuần/expired và tín hiệu mới không bị acknowledge nhầm. Một MISSED captured có thể được xử lý khi Apply dù chưa bật banner. |
| T06 | FE unit/browser API thật. Active current không có tín hiệu vẫn có “Tái lập lịch tuần”; CTA UC-08 cho cả MISSED và PARTIALLY_COMPLETED khi banner tắt, ẩn CTA ngữ cảnh khi không đủ điều kiện; một/hai MISSED; unreported past và ONE_OFF mới/cũ/expired/khác tuần. Đóng mở progress, refresh, đổi tuần, stale, dismiss review, Apply và banner sau restart. | Cùng workflow REPLAN; active không đổi trước Apply, banner theo server và chỉ reset sau Apply đủ điều kiện. Outcome không nháp có trạng thái riêng; Active tuần tới không có đường Generate thay thế. |
| T07 | Engine/MySQL/API theo từng hàng ma trận. Changed, partial capacity, no-op, destructive zero, zero slots, no eligible demand, pin conflict, empty draft/archive exception, stale, no valid fallback. Thử gọi Apply trực tiếp, đổi nguồn nháp qua W7 edit và receipt replay khi draft hết hạn. | Đúng status/warning, không model call khi hết demand, đúng stale/blocked code, có nháp chỉ với kết quả cho phép. No-op và các nhánh block không đổi Active, receipt, watermark. Partial-capacity Apply atomic. Nháp REPLAN không lách qua manual draft. |
| T08 | MySQL D-09/W8. Chuẩn bị missed/unreported/partial và phiên bù, cross-week reservation, task hoàn tất/archived/overdue. Replan rồi check-in và chốt; đối chiếu số liệu trước/sau, thử thao tác trên tuần đã chốt, tải lại sau restart. Hồi quy W7, archive và quyền ghi. | Remaining/ledger chỉ cập nhật bằng check-in; giữ original allocation, credit đúng một lần vào phiên bù, mẫu số theo endAt riêng, snapshot chốt giữ nguyên. |
| T09 | Bốn strategy qua mode REPLAN cùng regression GENERATE, dùng provider fixture và canary theo cấu hình hỗ trợ. Timeout/cancel, budget queue, tối đa 3 repairs/2 subagents, rescue W6 PARTIAL và fallback sau verify, rollback publication. | Cùng verifier/oracle và deadline; đúng provenance của candidate/rescue/fallback. Invalid candidate không publish; bốn strategy giữ policy W6. Review truy vấn runtime ở repository interface. |

Chạy backend theo [CI](../../../../.github/workflows/backend-ci.yml) với MySQL test cô lập, từ `BE/EduMate/EduMate`. Chạy `npm.cmd test` và `npm.cmd run build` tại `FE`, rồi browser với API thật và fixture owner riêng. Khi triển khai báo cáo lệnh, commit, run/revision/request ID, kết quả từng ca và báo cáo CI.

### Bổ sung theo W10-04 A · 25/12/2026

- T03/T04 kiểm cả protected và exact match theo [§4](detail-design.md). Tách null có audit trực tiếp, explicit hợp lệ và null không audit. Đối chiếu ID vật lý qua hai vòng REPLAN/Apply, giữ facts và lịch sử. Đổi conflict phải xét lại W7.
- T07 kiểm NO_CHANGE khi chỉ đổi biểu diễn. Trên nháp có thay đổi khác, xóa origin, tráo ID cùng tuple hoặc thêm audit trên bản sao. Apply phải từ chối nguyên tử, giữ Active, receipt và watermark.
- T08 kiểm cả sao tay và Archive trước/sau REPLAN, đối chiếu allocation đã thực hiện và ledger. [Fixture và ca âm W10](../W10-explanation/test-plan-report.md) dùng chung cho hồi quy này.

## Test Report

**NOT RUN** cho phần bổ sung W10-04. Áp dụng [cổng W10](../W10-explanation.md).

**NOT RUN** cho T01–T09 ban đầu tại cổng sửa tài liệu. [Bằng chứng review thiết kế](evidence.md#phase-a-review).

Kết quả thực tế và trạng thái hiện hành: [dev-note W9](../../dev-note/W9-replan/test-plan-report.md).
