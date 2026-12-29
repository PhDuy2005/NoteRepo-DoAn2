# W11 · Hành trình người dùng và đánh giá so sánh

[Kết quả T00 offline Phase 5.3.1](../dev-note/W11-e2e-evaluation.md#phase-531--t00-offline-preflight)

**[W11-T07-01](W11-e2e-evaluation/minor-adr.md#w11-t07-01--quyết-định-mở-t07-sol) · 29/12/2026.** Owner chấp nhận ngoại lệ L03 và cho chạy Sol T07 Product theo L04 với guard và giá ước tính đã duyệt. Giữ [quyết định bỏ Ollama](W11-e2e-evaluation/minor-adr.md#amendment-w11-03l03--approved-skip), không chuyển quota. [Trạng thái hiện hành](../dev-note/W11-e2e-evaluation.md)

**Sol T06 · APPROVED.** Owner duyệt [ranh giới đếm dispatch guard → gateway](W11-e2e-evaluation/minor-adr.md#w11-l02-c--đề-xuất-ranh-giới-đếm-dispatch-cho-sol-t06) ngày 29/12/2026. Xem [trạng thái triển khai và kiểm chứng](../dev-note/W11-e2e-evaluation/test-plan-report.md#sol-t06--live-preflight).

**Phase 5.3.1 · W11-L02 amended · APPROVED C.** Owner duyệt W11-T00-01 C trên `31069b0`. Thiết kế tối thiểu và tiêu chí triển khai chờ review. [Requirements](W11-e2e-evaluation/requirements.md#amendment-w11-l02-c) · [Detail Design](W11-e2e-evaluation/detail-design.md#amendment-w11-l02-c) · [Evidence](W11-e2e-evaluation/evidence.md#amendment-w11-l02-c) · [AC](W11-e2e-evaluation/acceptance-criteria.md#amendment-w11-l02-c) · [Test Plan](W11-e2e-evaluation/test-plan-report.md#targeted-test-plan-w11-l02-c) · [Minor ADR](W11-e2e-evaluation/minor-adr.md#amendment-w11-l02-c) · [Trạng thái kiểm chứng](../dev-note/W11-e2e-evaluation.md#amendment-w11-l02-c)

**Baseline Phase 5.3.1 · Live Evaluation Design.** Owner duyệt phương án A cho [W11-L01–L04](W11-e2e-evaluation/minor-adr.md#phase-531--live-evaluation-design) ngày 28/12/2026 trên thiết kế tại `2bcbd4c`. Phase 5.2 đã được duyệt tại `c311548`. Tại thời điểm duyệt thiết kế, T06 live và T07 live **NOT RUN**, matched **DEFERRED**, Gate D **NOT VERIFIED**. Quyền chạy và chi tiêu cần chỉ đạo riêng. [Báo cáo Phase 5.2](../dev-note/W11-e2e-evaluation.md#phase-52--full-regression-và-static-analysis-offline)

**APPROVED · Owner duyệt kế hoạch W11 ngày 27/12/2026.** [W11-PLAN và W11-01–03 đã duyệt](W11-e2e-evaluation/minor-adr.md). Owner cho phép T00–T01 offline và [R01](W11-e2e-evaluation/minor-adr.md). Xem [trạng thái kiểm thử và giới hạn](../dev-note/W11-e2e-evaluation.md). Các bước tiếp theo chờ chỉ đạo riêng.

**Phase 4.3 · Owner APPROVED C ngày 28/12/2026.** Phạm vi là 120 ô product offline trên base `3c83c59`. Matched hoãn theo [amendment W11-02 A](W11-e2e-evaluation/minor-adr.md#w11-02-a--amendment-phase-43--approved-c). [Trạng thái kiểm chứng và hồ sơ review](../dev-note/W11-e2e-evaluation.md#phase-43--product-budget-benchmark).

**Phase 5.1 · Owner cho phép ngày 28/12/2026.** Phạm vi là tích hợp T09 offline và tái sử dụng ca tương đương. Full regression, live, matched budget và thay đổi mặc định WORKFLOW nằm ngoài phạm vi. [Test Plan T09](W11-e2e-evaluation/test-plan-report.md) · [Trạng thái Phase 5.1](../dev-note/W11-e2e-evaluation.md#phase-51--t09-final-integration-offline)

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
