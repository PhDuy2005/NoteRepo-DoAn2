# W10 · Ghi nhận triển khai giải thích xếp lịch

**W10 READY FOR FINAL REVIEW · 27/12/2026 · `393a65a`.** [AC01–AC08 đạt](W10-explanation/acceptance-criteria.md) theo tiêu chí đã duyệt. [R01–R04 CLOSED](W10-explanation/evidence.md#final-393a65a). Kết quả này thay thế trạng thái BLOCKED tại `bba7c1c`. W10 chờ review cuối.

- **[F07 và T12 PASS](W10-explanation/test-plan-report.md#final-393a65a)**. F07 đạt 102/102, gồm cả NEW_ID và rollback. Backend 781 PASS, 0 FAIL, 13 SKIPPED trong 794 lượt. Checkstyle, PMD, bootJar, JaCoCo, frontend 333/333, build và Python 18/18 đều PASS.
- **[T10 PASS sau khi chạy lại](W10-explanation/evidence.md#final-393a65a)** trên cùng lock. M01–M09 PASS với 219 lượt đọc chuẩn, 130 cặp lịch sử, 499 mệnh đề và 413 GET chính. M10 chỉ báo cáo, 62/85 legacy thiếu bằng chứng, 23/85 có căn cứ và 0 lỗi khác. [Kết quả evaluator](W10-explanation/e30/report.json) giữ nhãn cố định NOT VERIFIED cho M10.
- **[T11 COMPLETED_WITH_LIMITATIONS](W10-explanation/t11/ket-qua.md)** theo quyết định owner. Một người nội bộ và một người độc lập. Giữ điểm M11 đã chốt. Bộ B không chạy.
- **Backlog không chặn nghiệm thu** gồm [đề xuất UX đã ghi ở T11](W10-explanation/t11/ket-qua.md), tiêu đề danh sách xuống nhiều dòng ở 375 px, cảnh báo Vue trong test và ký tự phân cách khoảng trong mô tả độ dài ở openapi/w10.json. Không thay đổi UX hoặc mở lại T11.

| Tài liệu | Nội dung |
| --- | --- |
| [Root Requirements](W10-explanation/requirements.md) | Nguồn yêu cầu và phạm vi |
| [Detail Design](W10-explanation/detail-design.md) | Tình trạng thay đổi triển khai |
| [Evidence](W10-explanation/evidence.md) | Môi trường và bằng chứng hiện có |
| [AC](W10-explanation/acceptance-criteria.md) | Đối chiếu AC01–AC08 và ma trận F07 |
| [Test Plan / Report](W10-explanation/test-plan-report.md) | Lệnh thực tế, kết quả và giới hạn |
| [Minor ADR](W10-explanation/minor-adr.md) | Quyết định và vấn đề còn mở |

Kết quả triển khai và kiểm tra thực tế được duy trì tại note này; plan không phải báo cáo kết quả.
