# Acceptance Criteria

[Chỉ mục](../W11-e2e-evaluation.md) · [AC nguồn](../../dev-plan/W11-e2e-evaluation/acceptance-criteria.md) · [Test Report](test-plan-report.md)

| AC | Kết luận Phase 1 |
|---|---|
| AC01 | Kiểm hash ở phạm vi E01–12 trong T00. Giữ các ô benchmark NOT RUN. Chưa nghiệm thu corpus ngoài Phase 1. |
| AC02 | **FAIL T01** do E11. Không có phát hiện draft vi phạm trong 11 ca còn lại của lượt probe03. Chưa có mẫu cho mọi strategy và E13–30. |
| AC03–05 | NOT RUN. Không suy ra hành trình, bảo mật hay khả năng chịu lỗi từ harness. |
| AC06 | Chỉ kiểm parity offline và phân bổ ô. Matched NOT VERIFIED, chưa có cap chung và bằng chứng cưỡng chế. |
| AC07 | NOT RUN. R01 đã đồng bộ. 0/12 click product NFR và 0/18 experimental được thực hiện. |
| AC08 | NOT RUN. Kiểm kê Gate A–C chưa thay thế hồi quy cuối. |

**Blocker** E11 có run được tiếp nhận trước khi worker chạy. Test đọc số run trong transaction và rollback. Không kết luận run đã commit hay draft sai đã xuất hiện.
