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

## Phase 2 · [Test Report](test-plan-report.md#phase-2)

| AC | Kết luận theo phạm vi |
|---|---|
| AC01 | PASS tái tạo Phase 1 trên hai schema, 35 cặp SHA. Chưa kiểm replay mọi workload. |
| AC02 | T02–03 không phát hiện draft sai trong 29 lần đối chiếu. E11 **FAIL** cả hai schema. Chưa đủ E30 và mẫu mọi strategy. |
| AC03 | PASS phần backend Apply, replay, stale, progress, protected và D-06 đã đo. Hành trình trình duyệt NOT RUN. |
| AC04 | PASS các đường owner và marker privacy trong report. [W11-P2-02](minor-adr.md) đã chốt B. Xem [E28 sau sửa](test-plan-report.md#w11-f02). Chưa xác nhận mọi kênh live hay audit kiến trúc T09. |
| AC05 | PASS các ca fault offline đã kiểm. Riêng E15, xem [phạm vi nghiệm thu W11-F04](#w11-f04). Demo UI và canary NOT RUN. |
| AC06–08 | NOT RUN ngoài các ca tích hợp liên quan, không xác nhận gate hay so sánh chất lượng. |

Phase 2 dừng để review. Không đề nghị đóng E11 hoặc chấp nhận Gate D.

## W11-F01 · 28/12/2026

AC02 riêng E11 và E12 **PASS** sau [W11-E11 A](minor-adr.md). [Báo cáo kiểm tra lại](test-plan-report.md#w11-f01) thay kết luận E11 cho bản sửa này. Giữ nguyên lịch sử Phase 1–2 và trạng thái các phần chưa kiểm của AC02.

## W11-F04

Phạm vi E15 của AC05 theo [W11-P2-01 · APPROVED A](minor-adr.md) và [test report](test-plan-report.md#w11-f04).

| Phạm vi | Kết quả | Điều kiện đã kiểm |
|---|---|---|
| WORKFLOW candidate validation | **PASS** | Validator từ chối candidate chồng phiên từ transport; lần repair tạo candidate hợp lệ. |
| Final publication veto | **PASS** | Writer từ chối candidate chồng phiên được đưa trực tiếp vào publish, run `STALE` với `PLAN_INVALID` và 0 revision. |
| Integrated Review ACCEPT → invalid candidate → validator veto | **PARTIALLY VERIFIED** | Đã kiểm các điểm veto riêng. Bước Review ACCEPT thực tế trong cùng luồng là **NOT RUN**. Owner chấp nhận giới hạn này để đóng W11-F04. |
