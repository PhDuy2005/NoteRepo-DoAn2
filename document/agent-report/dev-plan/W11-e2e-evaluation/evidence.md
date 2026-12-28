# Evidence · Mốc đối chiếu trước W11

## Amendment W11-L02 C

Baseline `31069b0` gồm audit HTTP boundary, probe retry/follow-up, manifest 15 attempt Sol, parity E3/E4 và oracle. Dùng kết quả dựa trên số request thực nhận tại upstream loopback để xây ca hồi quy. Giữ manifest lịch sử làm nguồn ID, thứ tự và expected outcome, rồi khóa lại cấu hình thực thi theo C trước live. [Evidence T00](../../dev-note/W11-e2e-evaluation/evidence.md#phase-531--t00-offline-preflight) · [Trạng thái kiểm chứng amendment](../../dev-note/W11-e2e-evaluation/test-plan-report.md#amendment-w11-l02-c)

[T00 Phase 5.3.1 · Evidence offline](../../dev-note/W11-e2e-evaluation/evidence.md#phase-531--t00-offline-preflight)

[Evidence Phase 5.1 · T09 Final Integration offline](../../dev-note/W11-e2e-evaluation/evidence.md#phase-51--t09-final-integration-offline)

## Phase 4.3 · Nguồn đối chiếu product

Dùng [manifest 240 ô Phase 4.1](../../dev-note/W11-e2e-evaluation/t06-t07/comparative-manifest.json), seed 19377 và [đặc tả M1–M6 v1](../W6.5-initial-evaluation/metrics-specification.md). Kết quả thực thi nằm ở [Evidence](../../dev-note/W11-e2e-evaluation/evidence.md#phase-43--product-budget-benchmark) và [Test Report](../../dev-note/W11-e2e-evaluation/test-plan-report.md#phase-43--product-budget-benchmark).

[Chỉ mục W11](../W11-e2e-evaluation.md) · [Kết quả đối chiếu T00–T01](../../dev-note/W11-e2e-evaluation/test-plan-report.md)

Kiểm tra tĩnh trên main tại `a6098ee` ngày 27/12/2026. Các liên kết sau dùng để thiết kế phép đo. Khi bắt đầu triển khai phải khóa lại SHA và xác nhận trạng thái từng gate.

| Nguồn | Điều cần xử lý |
|---|---|
| [W6.5](../../dev-note/W6.5-initial-evaluation.md) và [ADR](../../dev-note/W6.5-initial-evaluation/minor-adr.md) | Gate B v2 còn NOT VERIFIED. Preflight một fixture và cap Planner của pilot không đại diện cho ma trận W11. Xác nhận lại policy thực tế khi enqueue. |
| [Corpus provider](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/planning/provider/PlanningProviderCorpusTest.java) | Gọi provider trực tiếp. Cần đọc outcome từng lượt, bổ sung worker, publication và thời gian render. |
| [Giới hạn theo strategy](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningBudgetLimits.java) và [Multi-Agent](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/MultiAgentPlanningStrategy.java) | Cap model/tool khác nhau. Supervisor có quyền chọn nhánh. Cần chứng minh giới hạn matched và overlap thực, không suy từ tên test. |
| [W9](../../dev-note/W9-replan/test-plan-report.md) | AC06 chưa quan sát EMPTY_DRAFT qua đường chạy bình thường. Tách ca phòng vệ khỏi E12 zero capacity. Kiểm kê migration và canary bị skip từng lần chạy. |
| [W10](../../dev-note/W10-explanation.md) và [T11](../../dev-note/W10-explanation/t11/ket-qua.md) | Note ghi READY FOR FINAL REVIEW. Giữ M10 report-only NOT VERIFIED, T11 COMPLETED_WITH_LIMITATIONS, một người nội bộ và một độc lập, bộ B chưa chạy. Giữ nguyên M11. Điểm đánh giá giải thích W10 không đo thời gian hoàn thành USAB-01. |

Theo [roadmap](../../../approved-application-docs/system-design/06-implementation-roadmap.md), T00 cần lập danh sách bằng chứng Gate A, B v2, C theo commit, dữ liệu, môi trường, owner acceptance và phạm vi thực sự đã đo. Chỉ tái sử dụng khi chứng minh tương đương, nếu có thay đổi liên quan thì chạy lại. Merge không tự xác nhận gate. [Kế hoạch kiểm tra](test-plan-report.md).

[Evidence Phase 4.1 · T06/T07 offline](../../dev-note/W11-e2e-evaluation/evidence.md#phase-41--comparative-harness-offline)
