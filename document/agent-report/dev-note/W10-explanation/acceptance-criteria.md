# AC · W10

[Index](../W10-explanation.md) · [Plan AC](../../dev-plan/W10-explanation/acceptance-criteria.md) · [Report](test-plan-report.md)

**W10 BLOCKED · 27/12/2026.** [W10-C01 APPROVED A](minor-adr.md). [Phase 1/3](test-plan-report.md#f07-positive) bổ sung kiểm chứng F07. Các số đo vẫn lấy từ một [capture T10](test-plan-report.md#t10-final) và [JSON theo case](e30/report.json). Xem [gate cuối và giới hạn T12](test-plan-report.md#t12-final).

| Tiêu chí | Kết luận | Bằng chứng |
| --- | --- | --- |
| AC01 | PASS | M01–M04 đạt trên 157 lượt GROUNDED. 74/74 quyết định mới cùng 60 bản sao có căn cứ. Legacy tách riêng 23/85 có căn cứ và 62/85 thiếu, 0 lỗi khác. |
| AC02 | PENDING | ReplanRunApiIntegrationTest và PlanningWorkerRaceIntegrationTest kiểm 409 REPLAN_REQUIRED, race, identity, NO_CHANGE và thiếu capacity. T04 kiểm hai vòng Apply rồi Archive trên v1, legacy, mixed. M05 khớp 130/130 cặp. Còn thiếu kiểm chứng từ chối và rollback F07. |
| AC03 | PENDING | sourceAndOverride kiểm AI, RULE_BASED, MANUAL. F07NormalConfirmation kiểm ghim và bỏ ghim với audit riêng. OverrideOriginTest kiểm 41 → 52 → 63 và các audit sai. Chưa đủ ma trận âm ở giao dịch thật. |
| AC04 | PASS trên mẫu quy định E30 | F08 đủ 6 case, ReasonFactsWriterTest kiểm cả hai Instant ở 5 đường ghi. Reader kiểm zone, legacy và cô lập dòng lỗi. M03–M04 đạt 157/157, M06 không có mệnh đề sai trong 499 mệnh đề. Điểm M11 báo riêng. |
| AC05 | PASS | PlanningQueryIntegrationTest kiểm MockMvc và OpenAPI sinh thực tế. Hai ví dụ 200 qua parser, lỗi HTTP qua Vitest. M07 đạt 46 request âm và 22 cặp, M08–M09 không ghi hay gọi provider trên 413 GET. Rà 21 file service thay đổi, truy vấn qua repository interface. |
| AC06 | PASS | T07 kiểm parser, panel, hai view, lỗi, retry, auth và phản hồi muộn. T08 trên Chrome với API thật kiểm đúng phiên, lịch sử, thiếu chứng cứ, focus, giữ form và Network. Không suy ra đã thử mọi tổ hợp lỗi trên từng thiết bị. |
| AC07 | PASS | D6 đạt 7/7 nhóm, GET 2 và 10 phiên cùng 7 SELECT. T08 đối chiếu hai view với revision trả về. Parser W9 nhận DTO W10, parser W10 nhận bản thiếu trường và ẩn summary không hợp lệ. |
| AC08 | PASS về đo lường và báo cáo | T10 có kết quả theo mode, strategy, nhánh, chỉ tính protected ở REPLAN. M01–M09 PASS. M10 và M11 chỉ báo cáo. T12 ghi riêng skip và giới hạn F07. |

<a id="f07"></a>
## F07 · Khoảng trống chặn AC02–AC03

[Ma trận bắt buộc T03–T04 và T12](../../dev-plan/W10-explanation/test-plan-report.md) yêu cầu kiểm chứng [D2.1](../../dev-plan/W10-explanation/detail-design.md) ngoài phép đo lịch sử M05.

- **PASS đường đi hợp lệ theo nguồn.** [Phase 1](test-plan-report.md#f07-positive) kiểm AI, RULE_BASED và MANUAL legacy qua protected và exact editable, hai vòng REPLAN → Apply, sao tay và Archive trước hoặc sau REPLAN. Kiểm lại đúng audit B hoặc C khi sửa phiên khác sau Archive.
- **NOT RUN đủ ca âm.** Chưa có bằng chứng xuyên suốt publish, Apply và Archive khi liên kết bị xóa hoặc đổi sang ID khác cùng tuple, có audit thừa, tham chiếu vòng hoặc qua bản trung gian, hay lỗi đọc repository. Cần chứng minh từ chối trước khi đổi pointer, receipt và watermark. Test đổi reason_facts khi Apply và test rollback lỗi archive task kiểm các lỗi khác. Đối chứng sửa file capture chỉ kiểm bộ chấm.
- **PASS NO_CHANGE.** Publish với các slot giữ nguyên từ base có audit ngầm không tạo nháp. Hai vòng có thay đổi ở phiên khác kiểm việc lưu origin tường minh. ReplanApplyOriginNoChangeTest đã kiểm riêng validateChange khi cùng audit đổi từ ngầm sang tường minh.

Đây là giới hạn kiểm chứng. Chưa ghi nhận trường hợp thực tế được miễn BUSY sai. Không thay đổi W10-04 hoặc hạ tiêu chuẩn.

## Checklist hoàn tất T11 · 27/12/2026

- [x] Đối chiếu [hai phiếu](t11/ket-qua.md), tách người phát triển và người đọc độc lập.
- [x] Báo cáo M11 theo nhóm và người đọc, giữ ô thiếu, ghi giới hạn và đề xuất UX.
- [x] Đóng T11 với trạng thái **COMPLETED_WITH_LIMITATIONS**.
