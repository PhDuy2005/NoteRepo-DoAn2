# W10 · Giải thích quyết định xếp lịch

**25/12/2026 · CONDITIONAL APPROVAL — Minor Changes Required** tại `w10@497d182`, baseline `main@f87c773`. Review độc lập chấp nhận phương án F01–F06. [W10-01–03](W10-explanation/minor-adr.md) giữ APPROVED. F07–F10 đã có thiết kế chờ review cuối. **Chặn triển khai** đến khi chủ dự án quyết định W10-04 về sao origin W9 và hoàn tất review F07–F10.

[W10 trong roadmap](../../approved-application-docs/system-design/06-implementation-roadmap.md) bao gồm UC-10, popup “Tại sao?” và tóm tắt chiến lược tuần trên Planner và Calendar. Java dựng câu từ dữ kiện lưu lúc xếp phiên. Khi lịch cũ thiếu bằng chứng, người học thấy thông báo thiếu dữ liệu. Mỗi lần xếp mới phải có lời giải thích đạt yêu cầu.

| Tài liệu | Nội dung |
| --- | --- |
| [Root Requirements](W10-explanation/requirements.md) | R1–R7 và giới hạn W6–W9 |
| [Detail Design](W10-explanation/detail-design.md) | D1–D6, ma trận thao tác, JSON, API và UI |
| [Evidence](W10-explanation/evidence.md) | B1–B8 và truy vết F01–F10 |
| [AC](W10-explanation/acceptance-criteria.md) | AC01–AC08 |
| [Test Plan / Report](W10-explanation/test-plan-report.md) | T01–T12 và cách đo E30 |
| [Minor ADR](W10-explanation/minor-adr.md) | W10-01–03 APPROVED, W10-04 OPEN |

**NOT RUN** cho toàn bộ kiểm thử triển khai W10. Đợt này dừng ở review thiết kế W10.
