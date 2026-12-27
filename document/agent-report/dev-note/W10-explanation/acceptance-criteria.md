# AC · W10

[Index](../W10-explanation.md) · [Plan AC](../../dev-plan/W10-explanation/acceptance-criteria.md) · [Report](test-plan-report.md)

**W10 chờ nghiệm thu · Phase 2/3 · 27/12/2026.** [W10-C01 APPROVED A](minor-adr.md). Xem [kết quả F07](test-plan-report.md#f07-negative) và [gate T12 trước Phase 2](test-plan-report.md#t12-final). Các số đo vẫn lấy từ một [capture T10](test-plan-report.md#t10-final) và [JSON theo case](e30/report.json).

| Tiêu chí | Kết luận | Bằng chứng |
| --- | --- | --- |
| AC01 | PASS | M01–M04 đạt trên 157 lượt GROUNDED. 74/74 quyết định mới cùng 60 bản sao có căn cứ. Legacy tách riêng 23/85 có căn cứ và 62/85 thiếu, 0 lỗi khác. |
| AC02 | PASS phần F07 · nghiệm thu tổng thể PENDING | Protected và exact editable giữ ID, source, facts và origin qua hai vòng Apply rồi Archive. Bốn ca allocation mới có override đều bị bác. Kết quả cũ về 409 REPLAN_REQUIRED, race, thiếu capacity và M05 130/130 cặp giữ nguyên phạm vi. |
| AC03 | PASS phần F07 đã kiểm · nghiệm thu tổng thể PENDING | Ghim và bỏ ghim có audit riêng. Bản sao giữ đúng audit hoặc null. 18/18 ca âm ở publish, Apply và Archive giữ nguyên trạng thái. NO_CHANGE đạt ở cả hai bước. Xem giới hạn về miễn BUSY bên dưới. |
| AC04 | PASS trên mẫu quy định E30 | F08 đủ 6 case, ReasonFactsWriterTest kiểm cả hai Instant ở 5 đường ghi. Reader kiểm zone, legacy và cô lập dòng lỗi. M03–M04 đạt 157/157, M06 không có mệnh đề sai trong 499 mệnh đề. Điểm M11 báo riêng. |
| AC05 | PASS | PlanningQueryIntegrationTest kiểm MockMvc và OpenAPI sinh thực tế. Hai ví dụ 200 qua parser, lỗi HTTP qua Vitest. M07 đạt 46 request âm và 22 cặp, M08–M09 không ghi hay gọi provider trên 413 GET. Rà 21 file service thay đổi, truy vấn qua repository interface. |
| AC06 | PASS | T07 kiểm parser, panel, hai view, lỗi, retry, auth và phản hồi muộn. T08 trên Chrome với API thật kiểm đúng phiên, lịch sử, thiếu chứng cứ, focus, giữ form và Network. Không suy ra đã thử mọi tổ hợp lỗi trên từng thiết bị. |
| AC07 | PASS | D6 đạt 7/7 nhóm, GET 2 và 10 phiên cùng 7 SELECT. T08 đối chiếu hai view với revision trả về. Parser W9 nhận DTO W10, parser W10 nhận bản thiếu trường và ẩn summary không hợp lệ. |
| AC08 | PASS về đo lường và báo cáo | T10 có kết quả theo mode, strategy, nhánh, chỉ tính protected ở REPLAN. M01–M09 PASS. M10 và M11 chỉ báo cáo. T12 ghi riêng skip và giới hạn F07. |

<a id="f07"></a>
## F07 · Đối chiếu AC02–AC03 sau Phase 2

[Ma trận bắt buộc T03–T04 và T12](../../dev-plan/W10-explanation/test-plan-report.md) yêu cầu kiểm chứng [D2.1](../../dev-plan/W10-explanation/detail-design.md) ngoài phép đo lịch sử M05.

- **PASS đường đi hợp lệ theo nguồn.** [Phase 1](test-plan-report.md#f07-positive) kiểm AI, RULE_BASED và MANUAL legacy qua protected và exact editable, hai vòng REPLAN → Apply, sao tay và Archive trước hoặc sau REPLAN. Kiểm lại đúng audit B hoặc C khi sửa phiên khác sau Archive.
- **PASS từ chối và rollback.** [Phase 2](test-plan-report.md#f07-negative) kiểm riêng xóa raw, thay bằng audit cùng tuple, audit thừa, tự trỏ, trỏ qua bản sao trung gian và lỗi đọc repository ở cả ba bước. Kiểm thêm bốn ca trên ID mới tại Apply. Các lệnh bị bác đều giữ nguyên Active, Draft, receipt và watermark.
- **PASS NO_CHANGE.** Publish chỉ kết thúc run, không tạo nháp. Apply trả 409 NO_CHANGE khi bỏ dòng thay đổi duy nhất khỏi nháp thật và giữ nguyên phiên chuyển từ audit ngầm sang tường minh. [R02](evidence.md#f07-phase2) phân biệt ca giả định mất origin với đổi biểu diễn hợp lệ.

**Giới hạn.** Các ca giả mạo DB dùng audit lịch sử mô phỏng và lịch bận không giao phiên đích. Chúng kiểm liên kết và trạng thái sau giao dịch. OverrideOriginTest và ReplanBusyOverrideTest kiểm riêng resolver và miễn BUSY theo slot. **NOT RUN** trong Phase 2 cho toàn bộ tổ hợp thay từng trường owner, plan, logical ID, task, hai Instant, pin và conflicts qua từng giao dịch với xung đột live. Không suy từ lỗi ghi R01 rằng đã quan sát được miễn BUSY trái phép. Giữ nguyên [AC gốc](../../dev-plan/W10-explanation/acceptance-criteria.md) và W10-04.

## Checklist hoàn tất T11 · 27/12/2026

- [x] Đối chiếu [hai phiếu](t11/ket-qua.md), tách người phát triển và người đọc độc lập.
- [x] Báo cáo M11 theo nhóm và người đọc, giữ ô thiếu, ghi giới hạn và đề xuất UX.
- [x] Đóng T11 với trạng thái **COMPLETED_WITH_LIMITATIONS**.
