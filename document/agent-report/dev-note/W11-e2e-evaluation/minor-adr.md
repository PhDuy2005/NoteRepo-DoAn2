# Minor ADR

## Phase 3.1 · Môi trường kiểm T04

- **Quyết định thực thi** ngày 28/12/2026. Dùng chiến lược `DETERMINISTIC` và provider tắt trong một runtime cô lập, với dữ liệu tổng hợp tuần 28/12. Đây là cấu hình của lượt thử offline theo phạm vi owner giao.
- Dùng clock nghiệp vụ có offset trong fixture để kiểm check-in sau giờ kết thúc giữa cùng một lượt. Đồng hồ xác thực giữ theo runtime. Cách này cho phép chạy qua UI, scheduler và các API sản phẩm, kể cả reload và kiểm tra session thật. Thời lượng automation không dùng để kết luận NFR.
- N/A cho thay đổi quyết định sản phẩm. Các phát hiện UI chuyển vào [báo cáo T04](test-plan-report.md#phase-31--t04-browser-e2e) để review.

[Chỉ mục](../W11-e2e-evaluation.md) · [Quyết định nguồn](../../dev-plan/W11-e2e-evaluation/minor-adr.md)

- **R01 · APPROVED**, owner ngày 27/12/2026. Trong 30 click bắt buộc, chọn 12 product E0/E1/E2/E4 cho PERF-01 thay cho mẫu gộp. 3 E3 product và 15 matched vẫn được kiểm và báo riêng. Không thay đổi giới hạn deadline.
- **W11-02 · Thiếu bằng chứng thực thi**. [PlanningBudgetLimits](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningBudgetLimits.java) chia trần calls theo strategy. [PlanningTokenUsage](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningTokenUsage.java) cộng usage sau phản hồi. Dry-run không chứng minh reserve nguyên tử tổng token chung trước dispatch. Giữ matched NOT VERIFIED. Model, cap, chi phí còn mở theo ADR nguồn.
- **W11-E11 · APPROVED A · W11-F01**. Owner quyết định ngày 28/12/2026 trong yêu cầu sửa W11-F01. Khi Generate không có task đủ điều kiện, chọn A theo [E11–12](../../../approved-application-docs/system-design/07-evaluation-strategy.md) và [API](../../../approved-application-docs/system-design/04-api-contract.md) thay cho tiếp nhận 202 như Phase 1. Với yêu cầu mới hợp lệ, trả 422 NO_ELIGIBLE_TASKS trước khi tạo run. Sau khi khóa profile và xử lý replay/conflict, dùng cùng snapshot và logic eligibility của engine trong transaction tạo run. Không xét capacity tại bước này. E12 vẫn được tạo draft rỗng có cảnh báo. Replan giữ quy tắc riêng.

- **W11-P2-01 · APPROVED A · W11-F04**. Owner chốt ngày 28/12/2026 trong yêu cầu đóng W11-F04. A chấp nhận giới hạn của hai phép thử offline hiện có và giữ kiến trúc production. Phương án bổ sung Review role để chạy chuỗi tích hợp nằm ngoài quyết định đã duyệt. [PlanningProvider.attempt](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningProvider.java) kiểm candidate trực tiếp trong WORKFLOW, vốn không có bước Review ACCEPT. Critic của MULTI_AGENT được kiểm riêng.
  - **WORKFLOW candidate validation: PASS**.
  - **Final publication veto: PASS**. Test đưa trực tiếp candidate lỗi vào writer để mô phỏng đầu ra đã được ACCEPT ở upstream.
  - **Integrated Review ACCEPT → invalid candidate → validator veto: PARTIALLY VERIFIED**. Đóng W11-F04 theo A với giới hạn này. Xem [bằng chứng](evidence.md#w11-f04) và [test report](test-plan-report.md#w11-f04).
- **W11-P2-02 · APPROVED B · W11-F02**. Owner chốt ngày 28/12/2026 trong yêu cầu sửa W11-F02. Khi ID ngoại chủ hoặc không tồn tại đi kèm phiên bản cũ, A giữ 409 theo version trước, B ưu tiên 404 theo [E28](../../../approved-application-docs/system-design/07-evaluation-strategy.md). Chọn B cho [Apply và Discard](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningCommandService.java). Sau khóa profile, xử lý receipt của Apply và kiểm cú pháp If-Match, khóa plan theo owner rồi tra revision theo owner và plan. Chỉ so inputVersion khi cả hai thuộc caller. Sai version lúc đó trả 409 STALE_PLAN. Giữ nguyên replay và conflict của key.
