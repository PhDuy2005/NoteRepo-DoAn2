# W10 · Giải thích quyết định xếp lịch

**DRAFT · 24/12/2026 · Chờ chủ dự án duyệt kế hoạch.** Phạm vi [W10 trong roadmap](../../approved-application-docs/system-design/06-implementation-roadmap.md) gồm UC-10, popup tiếng Việt cho từng phiên và tóm tắt chiến lược tuần. Phụ thuộc W6 và D-07. Đã đối chiếu [kết quả W9](../dev-note/W9-replan.md) để bao phủ lịch được lập lại.

Mục tiêu là trả lời “Tại sao học vào giờ này?” bằng dữ kiện của đúng phiên tại thời điểm xếp lịch. Nếu lịch cũ thiếu căn cứ, giao diện phải nói rõ giới hạn đó. [W10-01](W10-explanation/minor-adr.md) cần quyết định về mức chấp nhận cho dữ liệu cũ.

| Tài liệu | Nội dung |
| --- | --- |
| [Root Requirements](W10-explanation/requirements.md) | Phạm vi, nguồn đã duyệt và thứ tự ưu tiên |
| [Detail Design](W10-explanation/detail-design.md) | Ghi dữ kiện, đọc theo phiên bản, hiển thị |
| [Evidence](W10-explanation/evidence.md) | Hiện trạng tại f87c773 và khoảng trống |
| [AC](W10-explanation/acceptance-criteria.md) | Điều kiện nghiệm thu và liên kết kiểm thử |
| [Test Plan / Report](W10-explanation/test-plan-report.md) | E30, tích hợp, trình duyệt và hồi quy |
| [Minor ADR](W10-explanation/minor-adr.md) | Quyết định đã có và đề xuất cần xem xét |

**NOT RUN** cho toàn bộ kiểm thử W10. Chưa triển khai. Sau khi duyệt, thứ tự đề xuất là chốt hợp đồng và fixture → chuẩn hóa dữ kiện ở các luồng ghi → API và mẫu câu → lịch tuần và bản nháp → E30 và hồi quy. Dừng tại W10, chưa kết luận Gate C hoặc bắt đầu W11.
