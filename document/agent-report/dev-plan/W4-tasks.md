# W4 — Kế hoạch quản lý task học thuật

**Trạng thái:** APPROVED PLAN / PHASE C DELIVERED. Ngày lập/phê duyệt: 2026-12-15; baseline khảo sát `main@9aa6800`. W4-01–07 đã được owner duyệt, sau đó cho phép thực thi. Phase C đã hoàn tất trong phạm vi local verification và T07 owner cho hoãn; chưa commit. Actual results/limitations thuộc dev-note. Phê duyệt plan không sửa approved application docs hay tự xác nhận acceptance.

Phạm vi: AcademicTask CRUD/archive, importance/effort/status, Task API/UI và Course archive tích hợp Task thật theo D-09. W5–W9, Session/revision/check-in/summary và optional estimate assistance ngoài W4 như các phần liên kết.

## Chỉ mục

1. [Root Requirements](W4-tasks/requirements.md)
2. [Detail Design](W4-tasks/detail-design.md)
3. [Evidence baseline](W4-tasks/evidence.md)
4. [Acceptance Criteria](W4-tasks/acceptance-criteria.md)
5. [Test Plan / baseline Test Report](W4-tasks/test-plan-report.md)
6. [Minor ADR và quyết định](W4-tasks/minor-adr.md)

[Dev-note W4](../dev-note/W4-tasks.md) sở hữu implementation status, actual test results, runtime evidence và remaining work. Test state hiện hành phải đọc tại note; test plan không thay actual report.

## Điều phối

Agent chính điều phối tổng, dependency và tích hợp. **6.3-Astra chỉ điều phối và review giao diện**, không trực tiếp implementation, fix hoặc chạy kiểm thử. Terra/Luna thực thi; tối đa **3 Terra/Luna đồng thời toàn W4**, kể cả worker do Astra phân công. Agent độc lập tạo skill W4-SK01 theo skill-creator được owner miễn trần này.

| Đợt | Công việc thực thi Terra/Luna | Cổng chuyển đợt |
|---|---|---|
| A | Backend schema/domain/repository; FE khảo sát/thiết kế; review contract | Chốt W4-01–07, DTO, migration |
| B | Backend commands/atomic cascade; FE API/store/view; DB/race tests | Contract, owner isolation và atomic workflow |
| C — đã bàn giao | Fix findings, independent review, regression, browser và handoff | Exact evidence, remaining decisions, final verification |

**W4-QA01:** owner cho phép tạm hoãn T07 chưa chạy; giữ **DEFERRED BY OWNER / NOT RUN**, không đổi invariant hoặc ghi PASS. **W4-SK01:** đã duyệt tạo skill riêng; kết quả ở dev-note. Không tự đóng W3 AC09/T08 tổng thể: Session/revision Apply/progress snapshot vẫn chờ milestone tương lai.
