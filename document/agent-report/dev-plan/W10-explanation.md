# W10 · Giải thích quyết định xếp lịch

**24/12/2026 · Đã sửa thiết kế sau REQUEST CHANGES, chờ chủ dự án và reviewer duyệt lại.** Mốc review `main@f87c773`. Ba quyết định [W10-01–03](W10-explanation/minor-adr.md) đã được duyệt. Phần thiết kế chi tiết và tiêu chí đo dưới đây cần được rà soát trước khi triển khai.

[W10 trong roadmap](../../approved-application-docs/system-design/06-implementation-roadmap.md) bao gồm UC-10, popup “Tại sao?” và tóm tắt chiến lược tuần trên Planner và Calendar. Java dựng câu từ dữ kiện lưu lúc xếp phiên. Khi lịch cũ thiếu bằng chứng, người học thấy thông báo thiếu dữ liệu. Mỗi lần xếp mới phải có lời giải thích đạt yêu cầu.

| Tài liệu | Nội dung |
| --- | --- |
| [Root Requirements](W10-explanation/requirements.md) | R1–R7 và giới hạn W6–W9 |
| [Detail Design](W10-explanation/detail-design.md) | D1–D6, ma trận thao tác, JSON, API và UI |
| [Evidence](W10-explanation/evidence.md) | Mã nguồn và ma trận truy vết F01–F06 |
| [AC](W10-explanation/acceptance-criteria.md) | AC01–AC08 |
| [Test Plan / Report](W10-explanation/test-plan-report.md) | T01–T12 và cách đo E30 |
| [Minor ADR](W10-explanation/minor-adr.md) | Ba quyết định APPROVED và hệ quả |

**NOT RUN** cho toàn bộ kiểm thử triển khai W10. Sau khi thiết kế được duyệt, triển khai lần lượt fixture và hợp đồng, các luồng ghi, API chỉ đọc, hai màn hình rồi E30 và hồi quy. Dừng ở W10. Gate C và W11 nằm ngoài đợt bàn giao này.
