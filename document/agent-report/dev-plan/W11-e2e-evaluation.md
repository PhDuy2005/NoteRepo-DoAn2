# W11 · Hành trình người dùng và đánh giá so sánh

**APPROVED · Owner duyệt kế hoạch W11 ngày 27/12/2026.** [W11-PLAN và W11-01–03 đã duyệt](W11-e2e-evaluation/minor-adr.md). Model cụ thể, cap tài nguyên và trần chi phí còn mở. Triển khai và chạy live chờ chỉ đạo riêng. Kiểm thử W11 **NOT RUN**, Gate D **NOT VERIFIED**.

Theo [roadmap W11](../../approved-application-docs/system-design/06-implementation-roadmap.md), cần trả lời hai câu hỏi riêng. Người dùng có hoàn tất một tuần học đúng quy tắc và đạt các NFR không? Với cùng đầu vào và ngân sách, mỗi cách lập lịch cho kết quả gì, mất bao lâu và có thực sự chạy đúng kiến trúc đã yêu cầu không?

| Đọc theo thứ tự | Nội dung |
|---|---|
| [Root Requirements](W11-e2e-evaluation/requirements.md) | UC-01–10, MUST, SHOULD và Gate D |
| [Detail Design](W11-e2e-evaluation/detail-design.md) | Corpus, đối chứng, E0–E4 và số đo |
| [Evidence](W11-e2e-evaluation/evidence.md) | Bằng chứng có sẵn và phần phải đo lại |
| [AC](W11-e2e-evaluation/acceptance-criteria.md) | Điều kiện kết luận và lỗi chặn |
| [Test Plan / Report](W11-e2e-evaluation/test-plan-report.md) | Trình tự, lệnh dự kiến, ma trận 10 NFR và demo |
| [Minor ADR](W11-e2e-evaluation/minor-adr.md) | Quyết định đã duyệt và thông số cần chốt trước live |

**Trình tự đề xuất.** Khóa thiết kế đo → kiểm tra offline và oracle → chạy hành trình, đo giao diện và demo mất mạng → kiểm tra năng lực provider trước benchmark live → hồi quy và đối chiếu Gate A–D. Nếu thiếu quyền live, tiếp tục phần offline và ghi rõ các ô còn thiếu. Chỉ tạo dev-note khi có kết quả, quyết định hoặc blocker mới theo [quy ước repo](../../../AGENTS.md).
