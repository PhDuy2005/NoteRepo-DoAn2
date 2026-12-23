# W7 · Triển khai chỉnh lịch và ghim phiên

Cây làm việc dựa trên `95bb585`. W7 có lệnh sửa Active và Draft, sổ audit, lịch sử phiên bản và luồng chỉnh lịch trong giao diện. Đã bổ sung quy tắc W7-01 duyệt ngày 2026-12-23. Xem phạm vi được duyệt trong [dev-plan](../dev-plan/W7-manual-edit.md) và trạng thái [kiểm thử](W7-manual-edit/test-plan-report.md).

Các ca API và trình duyệt trong phạm vi nghiệm thu PASS. Gate backend cuối có 401 PASS, 11 skip và 0 FAIL. [Báo cáo gate](W8-progress/test-plan-report.md#gate-backend-w7w8-cuối) · [Nghiệm thu W7](W7-manual-edit/acceptance-criteria.md)

- [Root Requirements](W7-manual-edit/requirements.md)
- [Detail Design](W7-manual-edit/detail-design.md)
- [Evidence](W7-manual-edit/evidence.md)
- [AC](W7-manual-edit/acceptance-criteria.md)
- [Test Plan / Report](W7-manual-edit/test-plan-report.md)
- [Minor ADR](W7-manual-edit/minor-adr.md)

**Remediation F02–F05 · 2026-12-23:** kết quả trước đây ở trên là baseline, không phải gate của cây tích hợp hiện tại. Xem [bằng chứng F02](W7-manual-edit/evidence.md#f02--tích-hợp-main-2026-12-23), [migration](W7-manual-edit/test-plan-report.md#f02--kiểm-tra-migration-tích-hợp-2026-12-23), [cross-wave](W8-progress/test-plan-report.md#f02--cross-wave-api-trên-cây-tích-hợp-2026-12-23), [F05](W7-manual-edit/minor-adr.md#f05--đối-chiếu-quyết-định-còn-mở-2026-12-23). Tại lượt review trước phê duyệt, W7-02 và W7-03 còn OPEN.

**Final Remediation · owner duyệt 2026-12-23 trên HEAD 420399d.** Amendment F03 Option B cấp logical ID mới khi dời phiên đã kết thúc chưa check-in sang tương lai. W7-02 yêu cầu key cho cả ba lệnh. W7-03 giữ policy validator hiện có. [Quyết định](../dev-plan/W7-manual-edit/minor-adr.md) · [Nghiệm thu amendment](W7-manual-edit/acceptance-criteria.md#final-remediation--owner-duyệt-2026-12-23) · [Kết quả kiểm thử](W7-manual-edit/test-plan-report.md#final-remediation--owner-duyệt-2026-12-23)
