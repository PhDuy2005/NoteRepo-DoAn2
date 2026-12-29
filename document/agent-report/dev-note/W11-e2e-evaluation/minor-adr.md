# Minor ADR

## Bàn giao

**W11-H01 · APPROVED · 29/12/2026.** Sau khi xem [finding](evidence.md#w11-h01--thứ-tự-kết-thúc-http), owner chọn sửa riêng fixture rồi chạy lại regression và CI thay vì chỉ ghi nhận lỗi. Tại `8b4c10f`, recorder test gọi implementation thật trước khi thả Planner khi nhận span Critic. Giữ barrier hai request, timeout, phép kiểm overlap và thứ tự kết thúc. Không thay đổi production, deadline hay policy.

**W11-H02 · PROPOSED · 29/12/2026.** Owner yêu cầu cân nhắc trạng thái kết thúc W11. Đề xuất COMPLETED WITH LIMITATIONS cho công việc đánh giá khi CI đầu nhánh đạt và owner chấp nhận danh sách giới hạn. Nếu còn lỗi blocking trên revision bàn giao, giữ mở để review. Quyết định này tách khỏi Gate D, quyền merge và phát hành. [Kết quả và giới hạn](../W11-e2e-evaluation.md#final-acceptance).

## Final Acceptance

Ngày 29/12/2026, owner xác nhận Phase 5.3.5 **APPROVED** tại `1c43f2f` và yêu cầu nghiệm thu trên evidence đã có. [W11-535-01](#w11-535-01--mặc-định-sau-t07) giữ trạng thái khuyến nghị, cấu hình không đổi. [Ma trận](acceptance-criteria.md#final-acceptance) áp dụng các quyết định sau.

| Nguồn | Phạm vi và hệ quả |
|---|---|
| [W11-PLAN, W11-01–03, R01](../../dev-plan/W11-e2e-evaluation/minor-adr.md) | Không ấn định mẫu UX thay cho quan sát thật. E3 tuần tự, R01 tách 12 click NFR và 3 E3. Phương án C hoãn W11-P4-01/02, 120 ô matched gồm 15 C12 NOT RUN. |
| W11-P2-01 A, P2-02 B và [P3-01 B](#w11-p3-01--phân-loại-lịch-bận-để-áp-dụng-mã-màu) | E15 chấp nhận bằng chứng tách rời, vẫn PARTIALLY VERIFIED. E28 ưu tiên 404 cho ID ngoài owner, 409 cho version cũ đúng owner. Giữ màu chung và USAB-02 FAIL. |
| [L01–04 và T07-01–03](../../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-t07-01--quyết-định-mở-t07-sol) | Sol Product được mở dù L03 FAIL. Ollama APPROVED SKIP, NOT RUN, capability NOT VERIFIED, quota riêng. Đổi tài khoản sau 5 và 13 ô, giữ outcome, tách nhóm và cộng dồn ngân sách. L02 C giới hạn 1.344 dispatch T07 từ guard tới gateway. 12 triệu token và 90 USD là ngưỡng giám sát. Gateway có thể replay ngoài guard. Khoản dự phòng 509 token không phải usage quan sát. |
| [T07 tại `be8f0e8`](phase-5-3-5/README.md) | APPROVED WITH LIMITATIONS. Ba JUnit FAIL, hai dispatch thiếu usage và các metric thiếu dữ liệu giữ nguyên khi duyệt bản tổng hợp. |

## W11-535-01 · Mặc định sau T07

**PROPOSED · 29/12/2026.** Giữ WORKFLOW hay chuyển sang một cấu hình khác? Owner duyệt T07 tại `be8f0e8` với giới hạn và yêu cầu đề xuất giữ WORKFLOW. [Kết quả](phase-5-3-5/README.md) cho thấy E1 có đủ bằng chứng ở 24/24 lượt live, dùng ít token quan sát nhất trong các cấu hình AI và có trung vị thấp nhất trong nhóm đó. E0 nhanh hơn và đạt cùng vector ưu tiên. E2–E4 chưa cho thấy tăng phút phân bổ trên các cặp có dữ liệu. Giữ E1 duy trì hành vi hiện tại và vẫn phát sinh chi phí provider. Không thay cấu hình hoặc suy ra Gate D đạt.

## W11-T00-01 · Guard campaign tại HTTP dispatch

**APPROVED C · 28/12/2026.** Owner chọn C trong yêu cầu soạn amendment, trên baseline T00 `31069b0`. Câu hỏi là giữ hard cap cho những đại lượng nào sau khi T00 xác định thiếu guard campaign và hợp đồng cận token, đồng thời tái hiện HTTP follow-up.

- **A · Đề xuất.** Dùng một cổng outbound cho T06/T07 có ledger bền vững và reserve nguyên tử, giữ cancel/timeout/missing usage chưa đối soát, chặn retry/follow-up. Dry-run với upstream loopback, đối chiếu số request thực nhận và snapshot ledger khi cạnh tranh phần quota cuối, khi từng chiều quota cạn độc lập, khi hủy hoặc mất usage, khi retry/follow-up và khi khởi động lại. Review tài liệu route/token/billing trước khi kích hoạt. [Thiết kế tối thiểu](detail-design.md#phase-531--t00-offline-preflight)
- **B · Giữ live NOT RUN.** Giữ 15 attempt đã đăng ký và 120 ô Product tham chiếu trong khi chờ nguồn giá và cơ chế guard.
- **C · Owner chọn.** Hard cap physical HTTP dispatch tại campaign boundary, với bộ đếm nguyên tử trong bộ nhớ và fail-closed. Token/USD chuyển thành ngưỡng theo dõi. Mất trạng thái kết thúc campaign. C thay yêu cầu durable ledger và token/USD reservation của A. [Amendment W11-L02 C](../../dev-plan/W11-e2e-evaluation/minor-adr.md#amendment-w11-l02-c)
- **Hệ quả.** Thiết kế và dry-run theo C chờ review. Quyền triển khai, live và chi tiêu cần chỉ đạo riêng. [Trạng thái kiểm chứng](test-plan-report.md#amendment-w11-l02-c) · [Evidence T00](evidence.md#phase-531--t00-offline-preflight)

## Phase 5.1 · T09 Final Integration offline

N/A cho quyết định thiết kế mới. D-06 và quy tắc owner đã có trong yêu cầu. Phạm vi owner duyệt ngày 28/12/2026 là T09 offline, tái sử dụng evidence tương đương và bổ sung ca thiếu. Đề xuất thay mặc định WORKFLOW để lại cho đánh giá cuối W11 khi có đủ evidence. [Test Report](test-plan-report.md#phase-51--t09-final-integration-offline)

## Phase 4.3 · Product Budget Benchmark

| Quyết định | Trạng thái | Hệ quả |
|---|---|---|
| W11-P4-01 | **DEFERRED** | Hoãn xác định hợp đồng cận token cho payload và adapter. |
| W11-P4-02 | **DEFERRED** | Hoãn chốt cap chung model calls, token và chi phí matched. |

Owner chọn **C** ngày 28/12/2026 trên base `3c83c59`. Chạy 120 ô product offline, giữ 120 ô matched **NOT RUN** và trạng thái matched **NOT VERIFIED**. Hợp đồng A giữ làm điều kiện nếu matched được mở lại. Policy product, token reservation và mặc định WORKFLOW nằm ngoài phạm vi sửa. [Amendment W11-02 A](../../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-02-a--amendment-phase-43--approved-c)

Ngày 28/12/2026, owner **APPROVED** review Phase 4.3 tại `b858f9d` với điều kiện CI **PASS** để đóng. Điều kiện đã đạt trên SHA được duyệt. [Backend CI](https://github.com/PhDuy2005/NoteRepo-DoAn2/actions/runs/52277107985)

## Phase 4.2 · Matched budget

| ID và trạng thái | Câu hỏi, phương án và hệ quả |
|---|---|
| W11-P4-01 · DEFERRED | Transport nào có thể cung cấp cận trên input token cho đúng payload sau serialize, kể cả history, tool schema và phần framing của provider, cùng trần output có hiệu lực? Đề xuất chỉ cho phép adapter có hợp đồng đã kiểm chứng và từ chối dispatch matched khi không có cận trên. Ước lượng từ byte hoặc cộng usage sau phản hồi không đủ để bảo đảm hard cap. Cần xác định adapter và bằng chứng trước khi tích hợp reservation. |
| W11-P4-02 · DEFERRED | Chọn bao nhiêu model calls và tổng input + output token cho mỗi run E1–E4? Đề xuất chọn một cặp cap theo model/adapter đủ điều kiện và khóa trong manifest trước khi chạy, đồng thời chốt trần chi phí theo ADR nguồn. Có thể chọn mức thấp để đo khả năng ứng phó khi cạn ngân sách, hoặc mức cao hơn để các strategy có chỗ thực thi chuỗi delegation và repair. Trong mỗi cấu hình, dùng cùng một cặp cap cho E1–E4. Chưa có giá trị được duyệt để cấu hình matched. |

Nguồn ngày 28/12/2026 là yêu cầu Phase 4.2 và [W11-02 A](../../dev-plan/W11-e2e-evaluation/minor-adr.md#quyết-định-w11-đã-duyệt). Owner đã hoãn hai mục theo phương án C. Căn cứ kỹ thuật xem [audit dispatch](evidence.md#phase-42--audit-matched-budget).

## Phase 3.3 · Quy ước đo T05

- **T05-MEASUREMENT · Quyết định triển khai.** Dùng một fixture tuần, hai lượt đầu theo từng thao tác check-in để quan sát tải lạnh, hai lượt warm-up, rồi 10 lượt chính chia đều hai thao tác. “Tải lạnh” ở đây là lần đầu của từng thao tác sau đăng nhập và chuẩn bị fixture. Thời gian khởi động tiến trình nằm ngoài click latency.
- Dùng frame đầu có thông báo sau receipt cho PERF-02. Với PERF-01, ghi cả frame sau modal và frame chưa mở modal. Giữ độ trễ thao tác “Xem bản nháp” trong mẫu click → draft hiển thị của probe. Cỡ mẫu nhỏ và loopback giới hạn khả năng suy rộng.
- Owner giữ W11-P3-01 B. T05 áp dụng chuẩn PERF-01 product theo quyết định gốc. [Thiết kế](detail-design.md#phase-33--t05-nfr-measurement) · [Test Report](test-plan-report.md#phase-33--t05-nfr-measurement)

## Phase 3.1 · Môi trường kiểm T04

- **Quyết định thực thi** ngày 28/12/2026. Dùng chiến lược `DETERMINISTIC` và provider tắt trong một runtime cô lập, với dữ liệu tổng hợp tuần 28/12. Đây là cấu hình của lượt thử offline theo phạm vi owner giao.
- Dùng clock nghiệp vụ có offset trong fixture để kiểm check-in sau giờ kết thúc giữa cùng một lượt. Đồng hồ xác thực giữ theo runtime. Cách này cho phép chạy qua UI, scheduler và các API sản phẩm, kể cả reload và kiểm tra session thật. Thời lượng automation không dùng để kết luận NFR.
### W11-P3-01 · Phân loại lịch bận để áp dụng mã màu

- **Câu hỏi:** Lớp học và ca làm có cần trường phân loại riêng ngoài tần suất lặp của khung bận không?
- **Phương án A:** Owner duyệt taxonomy cho lớp học, việc làm và lịch bận khác, cùng cách xử lý bản ghi cũ. Sau khi duyệt mới lập kế hoạch cho schema, API, form và mã màu.
- **Phương án B:** Giữ hợp đồng hiện có và giữ trạng thái FAIL của phép kiểm màu lớp/việc làm trong USAB-02. Cách này hiện cho phép đọc tên, giờ và phân biệt khung bận với phiên học trên lưới.
- **Quyết định · APPROVED B:** Owner chọn B bằng phản hồi “B” ngày 28/12/2026 sau báo cáo re-review Phase 3.1. Giữ hợp đồng hiện tại với `WEEKLY` và `ONE_OFF` theo tần suất. Kết quả T04 cho tiêu chí mã màu lớp học và việc làm vẫn **FAIL** theo yêu cầu USAB-02. Gate D còn mở. [NFR-USAB-02](../../../approved-application-docs/requirements_analysis.md#nfr-usab-02-usability--trực-quan-hóa-lịch) · [Hợp đồng khung bận hiện tại](../../../../FE/src/services/availabilityApi.ts)

[Chỉ mục](../W11-e2e-evaluation.md) · [Quyết định nguồn](../../dev-plan/W11-e2e-evaluation/minor-adr.md)

- **R01 · APPROVED**, owner ngày 27/12/2026. Trong 30 click bắt buộc, chọn 12 product E0/E1/E2/E4 cho PERF-01 thay cho mẫu gộp. 3 E3 product và 15 matched vẫn được kiểm và báo riêng. Không thay đổi giới hạn deadline.
- **W11-02 · Thiếu bằng chứng thực thi**. [PlanningBudgetLimits](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningBudgetLimits.java) chia trần calls theo strategy. [PlanningTokenUsage](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningTokenUsage.java) cộng usage sau phản hồi. Dry-run không chứng minh reserve nguyên tử tổng token chung trước dispatch. Giữ matched NOT VERIFIED. Model, cap, chi phí còn mở theo ADR nguồn.
- **W11-E11 · APPROVED A · W11-F01**. Owner quyết định ngày 28/12/2026 trong yêu cầu sửa W11-F01. Khi Generate không có task đủ điều kiện, chọn A theo [E11–12](../../../approved-application-docs/system-design/07-evaluation-strategy.md) và [API](../../../approved-application-docs/system-design/04-api-contract.md) thay cho tiếp nhận 202 như Phase 1. Với yêu cầu mới hợp lệ, trả 422 NO_ELIGIBLE_TASKS trước khi tạo run. Sau khi khóa profile và xử lý replay/conflict, dùng cùng snapshot và logic eligibility của engine trong transaction tạo run. Không xét capacity tại bước này. E12 vẫn được tạo draft rỗng có cảnh báo. Replan giữ quy tắc riêng.

- **W11-P2-01 · APPROVED A · W11-F04**. Owner chốt ngày 28/12/2026 trong yêu cầu đóng W11-F04. A chấp nhận giới hạn của hai phép thử offline hiện có và giữ kiến trúc production. Phương án bổ sung Review role để chạy chuỗi tích hợp nằm ngoài quyết định đã duyệt. [PlanningProvider.attempt](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningProvider.java) kiểm candidate trực tiếp trong WORKFLOW, vốn không có bước Review ACCEPT. Critic của MULTI_AGENT được kiểm riêng.
  - **WORKFLOW candidate validation: PASS**.
  - **Final publication veto: PASS**. Test đưa trực tiếp candidate lỗi vào writer để mô phỏng đầu ra đã được ACCEPT ở upstream.
  - **Integrated Review ACCEPT → invalid candidate → validator veto: PARTIALLY VERIFIED**. Đóng W11-F04 theo A với giới hạn này. Xem [bằng chứng](evidence.md#w11-f04) và [test report](test-plan-report.md#w11-f04).
- **W11-P2-02 · APPROVED B · W11-F02**. Owner chốt ngày 28/12/2026 trong yêu cầu sửa W11-F02. Khi ID ngoại chủ hoặc không tồn tại đi kèm phiên bản cũ, A giữ 409 theo version trước, B ưu tiên 404 theo [E28](../../../approved-application-docs/system-design/07-evaluation-strategy.md). Chọn B cho [Apply và Discard](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningCommandService.java). Sau khóa profile, xử lý receipt của Apply và kiểm cú pháp If-Match, khóa plan theo owner rồi tra revision theo owner và plan. Chỉ so inputVersion khi cả hai thuộc caller. Sai version lúc đó trả 409 STALE_PLAN. Giữ nguyên replay và conflict của key.
