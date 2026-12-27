# W10 · Ghi nhận triển khai giải thích xếp lịch

**W10 · Phase 2/3 hoàn tất · 27/12/2026.** [R01 và R02 đã sửa](W10-explanation/evidence.md#f07-phase2). [Phase 2](W10-explanation/test-plan-report.md#f07-negative) đạt 75/75 lượt, gồm 18 ca từ chối và rollback F07 cùng các đường đi hợp lệ của [Phase 1](W10-explanation/test-plan-report.md#f07-positive). [AC02–AC03](W10-explanation/acceptance-criteria.md#f07) đạt phần F07 đã kiểm. W10 vẫn chờ nghiệm thu theo [W10-C01 phương án A](W10-explanation/minor-adr.md). Chưa thực hiện Phase 3.

- **[Gate T12 trước Phase 2 PASS](W10-explanation/test-plan-report.md#t12-final)** tại `b94c32b`. Backend 737 đạt, 13 bỏ qua, 0 lỗi. Checkstyle, PMD, JaCoCo và bootJar đạt. Python 18/18, frontend 333/333 và build đạt. Chưa chạy lại toàn bộ gate sau khi sửa backend.
- **[T10 PASS](W10-explanation/test-plan-report.md#t10-final)** dùng lại capture tại `5a5c761`. M01–M09 PASS với 219 lượt đọc chuẩn, 130 cặp lịch sử, 499 mệnh đề và 413 GET chính. M10 chỉ báo cáo, 62/85 legacy thiếu bằng chứng, 23/85 có căn cứ và 0 lỗi khác. [Kết quả evaluator](W10-explanation/e30/report.json) giữ nhãn cố định NOT VERIFIED cho M10.
- **[T11 COMPLETED_WITH_LIMITATIONS](W10-explanation/t11/ket-qua.md)** theo quyết định owner. Một người nội bộ và một người độc lập. Giữ điểm M11 đã chốt. Bộ B không chạy.
- **Backlog không chặn nghiệm thu** gồm [đề xuất UX đã ghi ở T11](W10-explanation/t11/ket-qua.md), tiêu đề danh sách xuống nhiều dòng ở 375 px, cảnh báo Vue trong test và ký tự phân cách khoảng trong mô tả độ dài ở openapi/w10.json. Không thay đổi UX hoặc mở lại T11.

| Tài liệu | Nội dung |
| --- | --- |
| [Root Requirements](W10-explanation/requirements.md) | Nguồn yêu cầu và phạm vi |
| [Detail Design](W10-explanation/detail-design.md) | Tình trạng thay đổi triển khai |
| [Evidence](W10-explanation/evidence.md) | Môi trường và bằng chứng hiện có |
| [AC](W10-explanation/acceptance-criteria.md) | Đối chiếu AC01–AC08 và giới hạn F07 |
| [Test Plan / Report](W10-explanation/test-plan-report.md) | Lệnh thực tế, kết quả và giới hạn |
| [Minor ADR](W10-explanation/minor-adr.md) | Quyết định và vấn đề còn mở |

Kết quả triển khai và kiểm tra thực tế được duy trì tại note này; plan không phải báo cáo kết quả.
