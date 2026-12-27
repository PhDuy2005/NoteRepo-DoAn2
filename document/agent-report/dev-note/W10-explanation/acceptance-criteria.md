# AC · W10

[Index](../W10-explanation.md) · [Plan AC](../../dev-plan/W10-explanation/acceptance-criteria.md) · [Report](test-plan-report.md)

**W10 READY FOR FINAL REVIEW · 27/12/2026 · `393a65a`.** [Kết quả nghiệm thu](test-plan-report.md#final-393a65a) và [hồi quy R01–R04](evidence.md#final-393a65a) xác nhận AC01–AC08 đạt theo [tiêu chí gốc](../../dev-plan/W10-explanation/acceptance-criteria.md) và [W10-C01 phương án A](minor-adr.md).

| Tiêu chí | Kết luận | Bằng chứng |
| --- | --- | --- |
| AC01 | PASS | M01, M03 và M04 đạt 157/157. M02 đạt 134/134 gồm 74 quyết định mới và 60 bản sao. Legacy có 23/85 lượt đủ căn cứ và 62/85 thiếu, 0 lỗi khác. |
| AC02 | PASS | [F07](#f07) kiểm hai vòng REPLAN → Apply, Archive và lịch sử. Đổi ID trên cùng task và hai Instant rồi xóa origin bị bác cả khi còn và khi hết BUSY. ID tạm của provider được ghép đúng. |
| AC03 | PASS | Đúng audit gốc qua các bản sao và NO_CHANGE. Cả 18 ca lỗi liên kết hoặc đọc audit giữ nguyên trạng thái. [NEW_ID](evidence.md#final-393a65a) không được dùng miễn trừ BUSY của ID cũ. |
| AC04 | PASS trên mẫu quy định E30 | F08 đủ 6 case, ReasonFactsWriterTest kiểm cả hai Instant ở 5 đường ghi. Reader kiểm zone, legacy và cô lập dòng lỗi. M03–M04 đạt 157/157, M06 không có mệnh đề sai trong 499 mệnh đề. Điểm M11 báo riêng. |
| AC05 | PASS | PlanningQueryIntegrationTest kiểm MockMvc và OpenAPI sinh thực tế. Hai ví dụ 200 qua parser, lỗi HTTP qua Vitest. M07 đạt 46 request âm và 22 cặp. Xem [T10](test-plan-report.md#final-393a65a) cho M08–M09. Rà 22 file service thay đổi, truy vấn qua repository interface. |
| AC06 | PASS | T07 kiểm parser, panel, hai view, lỗi, retry, auth và phản hồi muộn. Dùng lại T08 ngày 25/12 trên Chrome với API thật kiểm đúng phiên, lịch sử, thiếu chứng cứ, focus, giữ form và Network. Không suy ra đã thử mọi tổ hợp lỗi trên từng thiết bị. |
| AC07 | PASS | D6 đạt 7/7 nhóm, GET 2 và 10 phiên cùng 7 SELECT. T08 đối chiếu hai view với revision trả về. Parser W9 nhận DTO W10, parser W10 nhận bản thiếu trường và ẩn summary không hợp lệ. |
| AC08 | PASS về đo lường và báo cáo | T10 có kết quả theo mode, strategy, nhánh, chỉ tính protected ở REPLAN. M01–M09 PASS. M10 và M11 chỉ báo cáo. T12 ghi riêng 13 ca SKIPPED và hồi quy W6–W9. |

<a id="f07"></a>
## F07 · Đối chiếu AC02–AC03 tại `393a65a`

[Ma trận bắt buộc T03–T04 và T12](../../dev-plan/W10-explanation/test-plan-report.md) yêu cầu kiểm chứng [D2.1](../../dev-plan/W10-explanation/detail-design.md) ngoài phép đo lịch sử M05.

- **PASS đường đi hợp lệ theo nguồn.** [Phase 1](test-plan-report.md#f07-positive) kiểm AI, RULE_BASED và MANUAL legacy qua protected và exact editable, hai vòng REPLAN → Apply, sao tay và Archive trước hoặc sau REPLAN. Kiểm lại đúng audit B hoặc C khi sửa phiên khác sau Archive.
- **PASS từ chối và rollback trong Phase 2.** [Phase 2](test-plan-report.md#f07-negative) kiểm riêng xóa raw, thay bằng audit cùng tuple, audit thừa, tự trỏ, trỏ qua bản sao trung gian và lỗi đọc repository ở cả ba bước. Kiểm thêm bốn ca trên ID mới tại Apply. Các lệnh bị bác đều giữ nguyên Active, Draft, receipt và watermark.
- **PASS NO_CHANGE.** Publish chỉ kết thúc run, không tạo nháp. Apply trả 409 NO_CHANGE khi bỏ dòng thay đổi duy nhất khỏi nháp thật và giữ nguyên phiên chuyển từ audit ngầm sang tường minh. [R02](evidence.md#f07-phase2) phân biệt ca giả định mất origin với đổi biểu diễn hợp lệ.

| Điều kiện đối chiếu theo D2.1, W9 §4 và T02–T04 | Kết quả và bằng chứng |
| --- | --- |
| GENERATE, race, ID mới, ghép một lần, protected và lịch sử | PASS trong các ca hợp lệ. ReplanRunApiIntegrationTest kiểm 409 REPLAN_REQUIRED, PlanningWorkerRaceIntegrationTest kiểm race và PARTIAL_CAPACITY. ReplanIdentityTest kiểm tie-break, ID giả và Instant. T04 MIXED/V1/LEGACY kiểm cả null, hai vòng Apply, Archive và 404 dòng bị loại. |
| W7, cha thật và lịch sử xác nhận | PASS. E30ManualHistoryIntegrationTest.sourceAndOverride kiểm fingerprint cũ, xác nhận mới và bất biến quyết định cho ba nguồn. ManualIdempotencyIntegrationTest.successiveManualDraftsKeepDecisionAndUseActualParentAtApply kiểm nháp nối tiếp. W10OverrideHistory đối chiếu từng hàng audit, phiên đối chứng không audit và lần sửa sau Archive. |
| Xác minh origin, phân biệt audit với quyền hiện tại | PASS ở resolver. OverrideOriginTest và E30OverrideNegativeTest kiểm 41 → 52 → 63, thao tác, revision, fingerprint, conflicts, thiếu audit và tự trỏ. [14 ca bổ sung](test-plan-report.md#final-393a65a) thay riêng owner, plan, logical ID, task, start, end, pin và bằng chứng BUSY. JSON giả không cấp quyền. Khi hết trùng, liên kết lịch sử vẫn còn. |
| Quyền ở phiên đích sau khi ghép và trước khi đổi Active | PASS. [7 ca Apply](evidence.md#final-393a65a) qua xác nhận thật trên MySQL. VALID thành công. CLEAR, NEW_ID_KEEP_RAW và NEW_ID trả STALE_PLAN. OTHER_BLOCK, OTHER_INTERVAL và SHIFT trả PLAN_INVALID. |
| Stale, rollback và ledger | PASS. NEW_ID giữ nguyên Active, Draft, version, receipt, watermark và số audit. Xem 18 ca Phase 2, replanPublishRejectsInputRace, signalCreatedAfterPublishMakesDraftStaleWithoutAcknowledgement, commitAfterWeekEndRollsBackPointerReceiptAndWatermark và missedLedgerSurvivesReplanAndReplacementCanBeCheckedInBeforeClose. |

**Giới hạn.** Phase 2 dùng audit mô phỏng. Phase 3 kiểm từng trường ở resolver và giao dịch Apply trên MySQL. Các ca sửa nháp tác động trực tiếp vào DB thử nghiệm. Kiểm tra toàn bộ tổ hợp biến thể ở cả ba giao dịch và tái hiện sửa nháp qua giao diện là NOT RUN.

## Checklist hoàn tất T11 · 27/12/2026

- [x] Đối chiếu [hai phiếu](t11/ket-qua.md), tách người phát triển và người đọc độc lập.
- [x] Báo cáo M11 theo nhóm và người đọc, giữ ô thiếu, ghi giới hạn và đề xuất UX.
- [x] Đóng T11 với trạng thái **COMPLETED_WITH_LIMITATIONS**.
