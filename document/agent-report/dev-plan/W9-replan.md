# W9 · Tái lập lịch tuần

**APPROVED · 2026-12-24.** Owner duyệt kế hoạch và bốn lựa chọn W9-01–04 trong *W9 — Resolve Review Findings & Finalize Design*. Phase A đã qua re-review tại `256e8e2`. F06/F07 được sửa theo yêu cầu owner trước Phase B, và owner đã cho phép triển khai Phase B. Kết quả W9 tại thời điểm bàn giao nằm trong [dev-note](../dev-note/W9-replan.md).

**25/12/2026 · [W10-04 · APPROVED A](W10-explanation/minor-adr.md).** Chủ dự án duyệt ngoại lệ về biểu diễn nguồn audit tại `df8d886` cho [§4](W9-replan/detail-design.md). W9-01–04 giữ nguyên. Kiểm thử bổ sung **NOT RUN**. [W10 Phase 0](W10-explanation.md) · **PENDING FINAL DESIGN REVIEW**.

W9 triển khai UC-09 cho lịch Active của tuần hiện tại theo múi giờ sinh viên. Sinh viên có thể yêu cầu tái lập lịch mà không cần tín hiệu gợi ý, xem nháp và xác nhận Apply. Banner cấp tuần theo dõi riêng MISSED chưa xử lý và ONE_OFF mới. [UC-09](../../approved-application-docs/use-case/use-cases.md#uc-09-re-plan-study-schedule) · [Decision register](../../approved-application-docs/system-design/08-decision-register.md#w9-owner-decisions--2026-12-24)

- [Root Requirements](W9-replan/requirements.md)
- [Detail Design](W9-replan/detail-design.md)
- [Evidence và ma trận review](W9-replan/evidence.md)
- [AC](W9-replan/acceptance-criteria.md)
- [Test Plan / Report](W9-replan/test-plan-report.md)
- [Minor ADR](W9-replan/minor-adr.md)

Trình tự sau cổng review: migration và contract → lifecycle/snapshot → provenance/diff/Apply/watermark → planner → kiểm chứng API, MySQL, browser và hồi quy W6–W8. W10 phụ trách giải thích mở rộng. W11 phụ trách đánh giá so sánh đầy đủ. [Roadmap](../../approved-application-docs/system-design/06-implementation-roadmap.md)

Bằng chứng triển khai và kiểm thử thực tế: [dev-note W9](../dev-note/W9-replan.md).
