# Root Requirements

## Phase 5.3.5

Theo yêu cầu owner ngày 29/12/2026, tổng hợp hai mẫu Product đã lưu theo [M1–M6 v1](../../dev-plan/W6.5-initial-evaluation/metrics-specification.md) và [thiết kế W11](../../dev-plan/W11-e2e-evaluation/detail-design.md). Giữ nguyên lỗi và mẫu thiếu, xuất số liệu và hình cho Chương 6. Không chạy thêm live, mở matched, gọi Ollama hoặc sửa production.

## Phase 5.3.1 · T00 offline preflight

Nguồn nghiệm thu là [W11-L01–L04 đã APPROVED](../../dev-plan/W11-e2e-evaluation/minor-adr.md#phase-531--live-evaluation-design) tại `f39a5e7`. T00 cần khóa cấu hình Sol, kiểm tra khả năng cưỡng chế calls/token/USD trước dispatch, đăng ký 15 attempt và đối chiếu parity/oracle. Owner cấp quyền preflight offline. Quyền thực thi T06 và T07 được xét riêng sau khi có bằng chứng guard. [Tiêu chí và kết quả](acceptance-criteria.md#phase-531--t00-offline-preflight)

## Phase 5.1 · T09 Final Integration offline

Phạm vi owner giao ngày 28/12/2026 gồm các tích hợp bắt buộc T09, kiểm rollback, ghi trùng và toàn vẹn dữ liệu. Dừng để review nếu xác nhận lỗi production hoặc cần quyết định thiết kế. Full regression, live, matched budget và thay đổi mặc định WORKFLOW ngoài phạm vi. [T09](../../dev-plan/W11-e2e-evaluation/test-plan-report.md) · [Decision register](../../../approved-application-docs/system-design/08-decision-register.md)

## Phase 4.3 · Product Budget Benchmark

Owner duyệt phương án C trên base `3c83c59`. Chạy 120 ô product theo seed đã khóa. C12 dùng 15 click browser và báo riêng 12 product NFR với 3 E3 experimental. Lưu M1–M6, chất lượng draft fixture, latency, model/tool calls, token usage, outcome và oracle verdict. Giữ manifest matched và policy production. [Amendment](../../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-02-a--amendment-phase-43--approved-c)

## Phase 4.2 · Matched budget

Owner yêu cầu áp dụng W11-02 A cho E1–E4, cùng trần model calls, tổng input + output token và deadline. Shared reservation phải có hiệu lực trước dispatch, kể cả nhiều subagent cùng chạy. Giữ policy product 55/60 giây và mặc định WORKFLOW. Cần ghi OPEN ADR trước khi triển khai phần thiếu cơ chế reservation đáng tin cậy hoặc giá trị cap. Phần độc lập là kiểm C12 với `renderMs` âm. Lượt này chỉ được chạy offline. [Quyết định W11](../../dev-plan/W11-e2e-evaluation/minor-adr.md#quyết-định-w11-đã-duyệt) · [AC06 và AC07](../../dev-plan/W11-e2e-evaluation/acceptance-criteria.md).

## Phase 3.3 · T05 NFR measurement

Owner duyệt base `aa98a38` ngày 28/12/2026 cho T05 offline. Áp dụng ngưỡng dưới 500 ms cho từng click check-in hoàn thành hoặc lưu tiến độ. Với Generate, ghi click → đúng revision hiển thị và acceptedAt → terminal bằng hai đồng hồ độc lập. Mẫu kiểm instrumentation nằm ngoài ma trận C12. PERF-01 product theo phân bổ 12 lượt trong [AC07 đã duyệt](../../dev-plan/W11-e2e-evaluation/acceptance-criteria.md). [T05 và unit cases M4/C12](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#t05--ma-trận-nfr)

Đối chiếu REL-01, AI-01, AI-02 và PRIV-01 trên evidence hiện có. Giữ USAB-01 và EXPL-01 **NOT VERIFIED**, USAB-02 **FAIL** theo W11-P3-01 B, MAINT-01 tại T09. [AC và phạm vi evidence](acceptance-criteria.md#phase-33--t05-nfr-measurement)

## Phase 3.1 · T04

Owner duyệt base `52f822c` cho T04 offline ngày 28/12/2026. Phạm vi là hành trình UI trên FE, BE và MySQL, kiểm tra revision qua API và dữ liệu lưu, cùng hai nhánh pin xung đột và bỏ draft. [T04 đã duyệt](../../dev-plan/W11-e2e-evaluation/test-plan-report.md#các-bước-và-kết-quả-mong-đợi) · [AC03 và EXPL-01](../../dev-plan/W11-e2e-evaluation/acceptance-criteria.md).

[Chỉ mục](../W11-e2e-evaluation.md) · [Nguồn T00–T01](../../dev-plan/W11-e2e-evaluation/test-plan-report.md) · [BR-PLAN và E01–12](../../../approved-application-docs/system-design/07-evaluation-strategy.md)

Chỉ đạo Phase 1 giới hạn ở harness offline, dữ liệu tổng hợp, khôi phục, oracle độc lập, mutation và kiểm kê. Phạm vi xác minh sản phẩm là Generate deterministic, gồm từ chối trước admission khi không có task và draft rỗng khi hết capacity. Kiểm E3/E4 qua transport giả lập local chỉ phục vụ parity. [R01](../../dev-plan/W11-e2e-evaluation/minor-adr.md) thay đổi cách phân nhóm phép đo về sau. Không có quyền chạy provider thật hay thay đổi mặc định sản phẩm.

## Phase 2

Theo [T02–T03 và tích hợp liên quan](../../dev-plan/W11-e2e-evaluation/test-plan-report.md) và [E13–E29](../../../approved-application-docs/system-design/07-evaluation-strategy.md), kiểm fault, deadline, Apply, BR-USER-001–005, BR-PROGRESS-001–004, protected, owner và privacy. Phạm vi owner giao ngày 28/12/2026 là backend offline. Tái dùng kiểm tra tích hợp thuộc T09 khi cần cho hai bước này. Chưa thực hiện T09 toàn bộ, UI, benchmark hay thay đổi production.
