# W9 · Evidence

[Chỉ mục](../W9-replan.md)

**Bổ sung thiết kế ngày 25/12/2026.** [B7 tại W10](../W10-explanation/evidence.md) đối chiếu writer và comparator tại `df8d886`. [W9 T03 trước đây](../../dev-note/W9-replan/test-plan-report.md) có fixture origin tường minh. Với null và audit trực tiếp, sao nguyên null làm đổi ID tra cứu. [W10-04 A](../W10-explanation/minor-adr.md) sửa [§4](detail-design.md) cho trường hợp này. Truy vết W10 F07 → W9 AC03/04/06/07 → T03/04/07/08. Kiểm thử bổ sung **NOT RUN**.

Reviewed W9 commit `b35df02281bc3952ba21318e21bd3bb1ab225fd9` có parent `main@359671a`. Khi bắt đầu Phase A, HEAD của `w9` trùng commit review, working tree sạch và không có diff kể từ commit đó. Nguồn quyết định: tài liệu owner *W9 — Resolve Review Findings & Finalize Design*, 2026-12-24.

| Baseline source đã kiểm | Khoảng trống liên quan |
|---|---|
| [Run controller](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/controller/PlanningRunController.java), [run service](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningRunService.java), [run repository](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/repository/PlanningRunRepository.java) | CreateRequest chỉ có weekStart, replay so tuần; có lock queue toàn cục. Cần mode bền vững, lane theo owner/tuần và recheck Active để chặn bypass. |
| [Snapshot](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningSnapshotService.java), [Worker transactions](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorkerTransactions.java), [PlanSession](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/domain/PlanSession.java) | Snapshot đã phân biệt protected và reservation, nhưng `storeSessions` sử dụng result.provenance/reason mới cho cả protected. Allocation persisted đang có source, JSON lý do và override origin để copy. |
| [Weekly progress reader](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/progress/service/WeeklyProgressReader.java), [facts](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/progress/service/WeeklyProgressFacts.java), [CheckInService](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/progress/service/CheckInService.java) | W8 `replanSuggested` rộng, `missedCount` theo eligibility thống kê. Ledger actual có identity, outcome và version. Giữ projection lịch sử và đọc tín hiệu thực tế riêng. |
| [Availability service](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/availability/service/AvailabilityService.java), [BusyBlock](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/availability/domain/entity/BusyBlock.java), [V4](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V4__availability.sql), [V14](../../../../BE/EduMate/EduMate/src/main/resources/db/migration/V14__progress_summary.sql) | Mutation dùng profile lock và bump inputVersion. ONE_OFF có localDate/id. V14 cung cấp ledger version cho signal ordering. Chưa có watermark. |
| [Command service](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningCommandService.java), [planner](../../../../FE/src/views/PlannerView.vue), [client](../../../../FE/src/services/planningApi.ts) | Có receipt/If-Match, live validator, review confirmation và tracker, chưa có outcome không nháp, diff/recommendation theo W9. |
| [Worker](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningWorker.java), [D-14–D-17](../../../approved-application-docs/system-design/08-decision-register.md), [W7 report](../../dev-note/W7-manual-edit/test-plan-report.md), [W8 report](../../dev-note/W8-progress/test-plan-report.md) | Pipeline W6 hiện hỗ trợ verified rescue/PARTIAL và fallback. Báo cáo W7/W8 là mốc regression trước triển khai W9. |

## Traceability review

| Finding | Thiết kế xử lý | AC và test |
|---|---|---|
| F01 · P1 | Mode mặc định, idempotency trước eligibility, Active guard ở submit/capture/publish. Tuần tới đã Active chờ đúng tuần hoặc dùng W7 hợp lệ. | AC01, AC02, AC07 · T01, T02 |
| F02 · P1 | Copy allocation authoritative với toàn bộ provenance, exact identity match, verifier và historical attribution. | AC03, AC04, AC08 · T03, T04, T08 |
| F03 · P1 | Eligibility độc lập với recommendation và remaining demand. UC-08 partial CTA dẫn cùng workflow với CTA thủ công. | AC02, AC05, AC08 · T01, T06, T08 |
| F04 · P2 | Watermark per owner/tuần theo tín hiệu snapshot, advance atomically khi Apply. Xử lý restart/replay và các race. | AC05, AC07 · T05, T06 |
| F06 · P1 | W9 dùng migration V15 mới, giữ nguyên V14 và các migration đã áp dụng. | AC08 · T01 |
| F07 · P2 | Khôi phục CTA bắt buộc trong UC-08 cho MISSED và PARTIALLY_COMPLETED đủ điều kiện, độc lập banner. | AC02 · T06 |
| F05 · P2 | Ma trận no-op/zero capacity/partial/fallback và guards ở Apply. Chặn chuyển nguồn qua W7 draft edit. | AC06, AC07, AC08 · T07, T09 |

[Detail Design](detail-design.md) · [AC](acceptance-criteria.md) · [Test Plan](test-plan-report.md#test-plan)

## Phase A review

**Review thiết kế độc lập: PASS (Phase A).** Reviewer đối chiếu yêu cầu owner, F01–F05, quyết định W5–W8 và source baseline. Lượt đầu phát hiện thứ tự outcome preflight chưa nhất quán, cần quy tắc nâng cấp khi trùng lane, cần tách provenance đã lưu khỏi quyền waiver hiện tại và làm rõ khóa watermark/run. Đã sửa các điểm này trong thiết kế, AC và test plan liên quan; reviewer kiểm lại và xác nhận không còn P0/P1 hoặc xung đột chính sách. Kiểm tra tài liệu xác nhận 211 liên kết nội bộ, ánh xạ F01–F05 đến 8 AC và 9 nhóm test, và diff sạch lỗi whitespace.

**Re-review của owner tại `w9@256e8e2`:** F01–F05 đã xử lý ở mức thiết kế. Owner yêu cầu sửa F06/F07 rồi cho phép triển khai Phase B. Runtime W9 **NOT RUN** tại thời điểm sửa tài liệu.

Kết quả thực tế và trạng thái hiện hành: [dev-note W9](../../dev-note/W9-replan/test-plan-report.md).
