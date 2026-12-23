# W8 · Tiến độ triển khai

[Plan W8](../dev-plan/W8-progress.md)

Đã triển khai ghi check-in một lần, hạch toán remaining trong cùng giao dịch, tổng kết D-09 và chốt tuần theo W8-01/02/03 đã duyệt. Lịch tuần gọi API thật để ghi nhận kết quả và tải lại tổng kết. Xem [kết quả kiểm thử](W8-progress/test-plan-report.md#test-report) và [trạng thái nghiệm thu](W8-progress/acceptance-criteria.md).

Archive và Apply qua API thật, chốt tuần qua restart và bốn thứ tự cạnh tranh trên MySQL đều PASS. Gate backend cuối có 401 PASS, 11 skip và 0 FAIL. [Báo cáo gate](W8-progress/test-plan-report.md#gate-backend-w7w8-cuối)

- [Root Requirements](W8-progress/requirements.md)
- [Detail Design](W8-progress/detail-design.md)
- [Evidence](W8-progress/evidence.md)
- [AC](W8-progress/acceptance-criteria.md)
- [Test Plan / Report](W8-progress/test-plan-report.md)
- [Minor ADR](W8-progress/minor-adr.md)

**Remediation F02–F05 · 2026-12-23:** các kết quả phía trên là baseline trước remediation. Xem [cross-wave API](W8-progress/test-plan-report.md#f02--cross-wave-api-trên-cây-tích-hợp-2026-12-23), [migration tích hợp](W7-manual-edit/test-plan-report.md#f02--kiểm-tra-migration-tích-hợp-2026-12-23) và [AC remediation](W8-progress/acceptance-criteria.md#f03--kiểm-tra-phân-bổ-lịch-sử).

**Final Remediation · owner duyệt 2026-12-23 trên HEAD 420399d.** W8 nhận ID thay thế như phiên độc lập và quy credit vào allocation thực hiện mới. Lịch sử D-09 tiếp tục giữ phiên gốc. [Nghiệm thu amendment](W8-progress/acceptance-criteria.md#final-remediation--owner-duyệt-2026-12-23) · [Kết quả kiểm thử](W8-progress/test-plan-report.md#final-remediation--owner-duyệt-2026-12-23)
