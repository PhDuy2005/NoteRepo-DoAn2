# W9 · Tái lập lịch tuần

**APPROVED · 2026-12-24.** Owner duyệt kế hoạch W9 qua phản hồi “approved” trong cuộc trao đổi lập plan. Các mục trong [Minor ADR](W9-replan/minor-adr.md) chờ xác nhận riêng. Kiểm thử ứng dụng W9 **NOT RUN**.

W9 triển khai UC-09 trên lịch tuần đang áp dụng. Sinh viên yêu cầu tái lập phần thời gian còn lại, xem các thay đổi và cảnh báo, rồi xác nhận áp dụng. Lịch sử, phiên đang diễn ra, phiên đã check-in và phiên ghim được bảo vệ. Banner gợi ý theo FR-REPLAN-002 nằm trong scope SHOULD. [Roadmap W9](../../approved-application-docs/system-design/06-implementation-roadmap.md) · [UC-09](../../approved-application-docs/use-case/use-cases.md#uc-09-re-plan-study-schedule)

- [Root Requirements](W9-replan/requirements.md)
- [Detail Design](W9-replan/detail-design.md)
- [Evidence](W9-replan/evidence.md)
- [AC](W9-replan/acceptance-criteria.md)
- [Test Plan / Report](W9-replan/test-plan-report.md)
- [Minor ADR](W9-replan/minor-adr.md)

**Trình tự đề xuất.** Chốt trigger và các tình huống thiếu slot, sau đó triển khai lát cắt backend snapshot → worker → diff → Apply, nối giao diện /planner, rồi chạy gate tích hợp với W7/W8. W10 phụ trách giải thích mở rộng và W11 phụ trách đánh giá so sánh đầy đủ. [Thiết kế](W9-replan/detail-design.md) · [Quyết định mở](W9-replan/minor-adr.md)
