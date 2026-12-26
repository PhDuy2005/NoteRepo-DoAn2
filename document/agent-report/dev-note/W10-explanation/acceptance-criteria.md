# AC · W10

[Index](../W10-explanation.md) · [Plan AC](../../dev-plan/W10-explanation/acceptance-criteria.md) · [Report](test-plan-report.md)

**W10 IN PROGRESS · T10 PASS · 27/12/2026.** [Capture cuối](test-plan-report.md#t10-final) và [JSON theo case](e30/report.json) là nguồn kết luận E30. Không cộng các lượt focused trước đây.

| Tiêu chí | Bằng chứng từ T10 | Phần chưa kết luận |
| --- | --- | --- |
| AC01, AC04 | M01–M04 và M06 PASS. Đủ 74 quyết định mới và 60 bản sao. Đã đối chiếu 499 mệnh đề gồm cả summary. F08 đủ 6 case. | Điểm người đọc chỉ dùng cho M11. Các yêu cầu ngoài corpus vẫn theo plan. |
| AC02, AC03 | M05 PASS 130/130 cặp. Có đối chứng T03, T04 và F07. | Chưa kết luận toàn bộ hành vi công bố, audit và hồi quy T12. |
| AC05 | M07–M09 PASS trên hai endpoint. Không thiếu kênh đo trong capture. | Chưa kiểm lại toàn bộ OpenAPI và client ở lượt này. |
| AC06, AC07 | D6 PASS 7/7 nhóm backend. | Hai view và browser không chạy lại. |
| AC08 | Phần T10 đạt M01–M09, báo riêng M10, M11 và các giới hạn. | Kiểm tra tĩnh còn lỗi ở 5 file. Full regression gate W6–W9 chưa chạy lại. |

## Checklist hoàn tất T11 · 27/12/2026

- [x] Đối chiếu [hai phiếu](t11/ket-qua.md), tách người phát triển và người đọc độc lập.
- [x] Báo cáo M11 theo nhóm và người đọc, giữ ô thiếu, ghi giới hạn và đề xuất UX.
- [x] Đóng T11 với trạng thái **COMPLETED_WITH_LIMITATIONS**.
