# AC · W10

[Index](../W10-explanation.md) · [Plan AC](../../dev-plan/W10-explanation/acceptance-criteria.md) · [Report](test-plan-report.md)

**W10 BLOCKED · Phase 3/3 · 27/12/2026.** [W10-C01 APPROVED A](minor-adr.md) giữ nguyên tiêu chí bắt buộc. [R03](evidence.md#f07-r03) là phản ví dụ cho cả AC02 và AC03 tại `bba7c1c`. Xem [kết quả nghiệm thu](test-plan-report.md#phase3) và [ma trận F07](#f07).

| Tiêu chí | Kết luận | Bằng chứng |
| --- | --- | --- |
| AC01 | PASS | M01–M04 đạt trên 157 lượt GROUNDED. 74/74 quyết định mới cùng 60 bản sao có căn cứ. Legacy tách riêng 23/85 có căn cứ và 62/85 thiếu, 0 lỗi khác. |
| AC02 | **FAIL** | Trong nháp REPLAN đã lưu, phiên editable trùng đúng task và hai Instant với base vẫn được Apply sau khi đổi logical ID 21 → 24 và xóa origin 60. Đường sao hợp lệ và bốn ca ID mới có override đều PASS. |
| AC03 | **FAIL** | Phiên 24 không có audit nhưng vẫn được miễn BUSY của phiên 21. Apply đổi Active, xóa Draft, tăng version và ghi cả receipt lẫn watermark. Các đối chứng đổi riêng ID hoặc xóa riêng origin đều bị bác đúng. |
| AC04 | PASS trên mẫu quy định E30 | F08 đủ 6 case, ReasonFactsWriterTest kiểm cả hai Instant ở 5 đường ghi. Reader kiểm zone, legacy và cô lập dòng lỗi. M03–M04 đạt 157/157, M06 không có mệnh đề sai trong 499 mệnh đề. Điểm M11 báo riêng. |
| AC05 | PASS | PlanningQueryIntegrationTest kiểm MockMvc và OpenAPI sinh thực tế. Hai ví dụ 200 qua parser, lỗi HTTP qua Vitest. M07 đạt 46 request âm và 22 cặp. Xem [T10](test-plan-report.md#phase3) cho M08–M09. Rà 22 file service thay đổi, truy vấn qua repository interface. |
| AC06 | PASS | T07 kiểm parser, panel, hai view, lỗi, retry, auth và phản hồi muộn. T08 trên Chrome với API thật kiểm đúng phiên, lịch sử, thiếu chứng cứ, focus, giữ form và Network. Không suy ra đã thử mọi tổ hợp lỗi trên từng thiết bị. |
| AC07 | PASS | D6 đạt 7/7 nhóm, GET 2 và 10 phiên cùng 7 SELECT. T08 đối chiếu hai view với revision trả về. Parser W9 nhận DTO W10, parser W10 nhận bản thiếu trường và ẩn summary không hợp lệ. |
| AC08 | PASS về đo lường và báo cáo | T10 có kết quả theo mode, strategy, nhánh, chỉ tính protected ở REPLAN. M01–M09 PASS. M10 và M11 chỉ báo cáo. T12 ghi riêng các ca bỏ qua và lỗi F07 khi Apply. |

<a id="f07"></a>
## F07 · Đối chiếu AC02–AC03 sau Phase 3

[Ma trận bắt buộc T03–T04 và T12](../../dev-plan/W10-explanation/test-plan-report.md) yêu cầu kiểm chứng [D2.1](../../dev-plan/W10-explanation/detail-design.md) ngoài phép đo lịch sử M05.

- **PASS đường đi hợp lệ theo nguồn.** [Phase 1](test-plan-report.md#f07-positive) kiểm AI, RULE_BASED và MANUAL legacy qua protected và exact editable, hai vòng REPLAN → Apply, sao tay và Archive trước hoặc sau REPLAN. Kiểm lại đúng audit B hoặc C khi sửa phiên khác sau Archive.
- **PASS từ chối và rollback trong Phase 2.** [Phase 2](test-plan-report.md#f07-negative) kiểm riêng xóa raw, thay bằng audit cùng tuple, audit thừa, tự trỏ, trỏ qua bản sao trung gian và lỗi đọc repository ở cả ba bước. Kiểm thêm bốn ca trên ID mới tại Apply. Các lệnh bị bác đều giữ nguyên Active, Draft, receipt và watermark.
- **PASS NO_CHANGE.** Publish chỉ kết thúc run, không tạo nháp. Apply trả 409 NO_CHANGE khi bỏ dòng thay đổi duy nhất khỏi nháp thật và giữ nguyên phiên chuyển từ audit ngầm sang tường minh. [R02](evidence.md#f07-phase2) phân biệt ca giả định mất origin với đổi biểu diễn hợp lệ.

| Điều kiện còn phải đối chiếu theo D2.1, W9 §4 và T02–T04 | Kết quả và bằng chứng |
| --- | --- |
| GENERATE, race, ID mới, ghép một lần, protected và lịch sử | PASS trong các ca hợp lệ. ReplanRunApiIntegrationTest kiểm 409 REPLAN_REQUIRED, PlanningWorkerRaceIntegrationTest kiểm race và PARTIAL_CAPACITY. ReplanIdentityTest kiểm tie-break, ID giả và Instant. T04 MIXED/V1/LEGACY kiểm cả null, hai vòng Apply, Archive và 404 dòng bị loại. |
| W7, cha thật và lịch sử xác nhận | PASS. E30ManualHistoryIntegrationTest.sourceAndOverride kiểm fingerprint cũ, xác nhận mới và bất biến quyết định cho ba nguồn. ManualIdempotencyIntegrationTest.successiveManualDraftsKeepDecisionAndUseActualParentAtApply kiểm nháp nối tiếp. W10OverrideHistory đối chiếu từng hàng audit, phiên đối chứng không audit và lần sửa sau Archive. |
| Xác minh origin, phân biệt audit với quyền hiện tại | PASS ở resolver. OverrideOriginTest và E30OverrideNegativeTest kiểm 41 → 52 → 63, thao tác, revision, fingerprint, conflicts, thiếu audit và tự trỏ. [14 ca bổ sung](test-plan-report.md#phase3) thay riêng owner, plan, logical ID, task, start, end, pin và bằng chứng BUSY. JSON giả không cấp quyền. Khi hết trùng, liên kết lịch sử vẫn còn. |
| Quyền ở phiên đích sau khi ghép và trước khi đổi Active | **FAIL R03**. [7 ca Apply](evidence.md#f07-r03) có xác nhận thật và trùng live. Đổi block hoặc khoảng giao bị bác. ID mới không có audit trên đúng slot cũ lại được chấp nhận. ReplanBusyOverrideTest chỉ kiểm slot ở engine trước chuẩn hóa ID. |
| Stale, rollback và ledger | PASS trong các ca đã bị từ chối. Xem 18 ca Phase 2, replanPublishRejectsInputRace, signalCreatedAfterPublishMakesDraftStaleWithoutAcknowledgement, commitAfterWeekEndRollsBackPointerReceiptAndWatermark và missedLedgerSurvivesReplanAndReplacementCanBeCheckedInBeforeClose. **FAIL** bảo toàn trạng thái ở R03 do lệnh đã được chấp nhận. |

**Giới hạn.** Phase 2 dùng audit mô phỏng, lịch bận không giao phiên đích. Phase 3 kiểm riêng từng trường ở resolver và kiểm giao dịch Apply trên MySQL. **NOT RUN** cho mọi tổ hợp biến thể ở cả ba giao dịch và cho việc tái hiện sửa nháp qua giao diện. R03 chỉ cần một phản ví dụ ở Apply để bác [AC gốc](../../dev-plan/W10-explanation/acceptance-criteria.md). Giữ nguyên W10-04.

## Checklist hoàn tất T11 · 27/12/2026

- [x] Đối chiếu [hai phiếu](t11/ket-qua.md), tách người phát triển và người đọc độc lập.
- [x] Báo cáo M11 theo nhóm và người đọc, giữ ô thiếu, ghi giới hạn và đề xuất UX.
- [x] Đóng T11 với trạng thái **COMPLETED_WITH_LIMITATIONS**.
