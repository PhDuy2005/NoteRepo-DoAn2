# T11 · Đánh giá của người đọc · 27/12/2026

[Báo cáo W10](../test-plan-report.md) · [Rubric M11](../../../dev-plan/W10-explanation/test-plan-report.md) · [Nội dung mẫu](phieu-doc-mu.md) · [Đối chiếu fixture cho owner](mapping-rieng.md)

**COMPLETED_WITH_LIMITATIONS.** Đã tổng hợp hai phiếu, chỉ Hikari là người đánh giá độc lập. M11 là chỉ số mô tả. Kết quả không xác nhận độ chính xác của lịch hay thay thế đối chứng M01/M06.

## Kết quả M11

Mỗi ô điểm ghi tổng / số điểm hợp lệ = trung bình trên thang 1–5. Tính riêng từng tiêu chí, bỏ trống không tính, không sao chép điểm từ mẫu được nhắc lại. Dòng gộp tính theo lượt chấm nên người chấm nhiều mẫu hơn có trọng số lớn hơn.

| Người đọc | Nhóm | Độ rõ | Hữu ích | Đủ hai điểm / số mẫu | Thiếu rõ / hữu ích | Phân bố rõ 1→5 | Phân bố hữu ích 1→5 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| User 001 (nội bộ) | Phiên 01–07 | 15/3 = 5.00 | 11/3 = 3.67 | 3/7 (42.9%) | 4 / 4 | 0, 0, 0, 0, 3 | 0, 0, 2, 0, 1 |
| User 001 (nội bộ) | Tuần 08–10 | 10/3 = 3.33 | 10/3 = 3.33 | 3/3 (100.0%) | 0 / 0 | 0, 0, 2, 1, 0 | 0, 0, 2, 1, 0 |
| User 001 (nội bộ) | Tất cả | 25/6 = 4.17 | 21/6 = 3.50 | 6/10 (60.0%) | 4 / 4 | 0, 0, 2, 1, 3 | 0, 0, 4, 1, 1 |
| Hikari (độc lập) | Phiên 01–07 | 10/3 = 3.33 | 11/3 = 3.67 | 3/7 (42.9%) | 4 / 4 | 0, 1, 1, 0, 1 | 0, 0, 2, 0, 1 |
| Hikari (độc lập) | Tuần 08–10 | 4/2 = 2.00 | 5/2 = 2.50 | 2/3 (66.7%) | 1 / 1 | 1, 0, 1, 0, 0 | 0, 1, 1, 0, 0 |
| Hikari (độc lập) | Tất cả | 14/5 = 2.80 | 16/5 = 3.20 | 5/10 (50.0%) | 5 / 5 | 1, 1, 2, 0, 1 | 0, 1, 3, 0, 1 |
| Gộp | Phiên 01–07 | 25/6 = 4.17 | 22/6 = 3.67 | 6/14 (42.9%) | 8 / 8 | 0, 1, 1, 0, 4 | 0, 0, 4, 0, 2 |
| Gộp | Tuần 08–10 | 14/5 = 2.80 | 15/5 = 3.00 | 5/6 (83.3%) | 1 / 1 | 1, 0, 3, 1, 0 | 0, 1, 3, 1, 0 |
| Gộp | Tất cả | 39/11 = 3.55 | 37/11 = 3.36 | 11/20 (55.0%) | 9 / 9 | 1, 1, 4, 1, 4 | 0, 1, 7, 1, 2 |

Hai tiêu chí cùng thiếu ở các dòng bỏ điểm, nên tỷ lệ hoàn thành từng tiêu chí cũng bằng tỷ lệ đủ hai điểm. Tổng cộng có 22/40 ô điểm (55%). Cả hai phiếu đều có phản hồi ở 10/10 dòng nếu tính bất kỳ ô nào có nội dung.

| Người đọc | Có chữ ở ô diễn giải | Có diễn giải và đủ hai điểm |
| --- | --- | --- |
| User 001 | 8/10 (80%) | 4/10 (40%) |
| Hikari | 9/10 (90%) | 4/10 (40%) |
| Gộp | 17/20 (85%) | 8/20 (40%) |

Đây là tỷ lệ điền ô. Câu dẫn lại mẫu khác hoặc phản ứng ngắn vẫn tính là có chữ, chưa chứng minh hiểu đúng. Nhận xét là tùy chọn. Cả hai bỏ điểm 03, 05–07 và Hikari bỏ thêm 10. Không có lý do bỏ điểm ghi riêng ở các dòng này.

## Phiếu gốc và bản chép

Đối chiếu các ghi chú PDF với hình hiển thị trên cả hai trang mỗi phiếu (01–05 trang 1, 06–10 trang 2). Dấu — chỉ ô trống. Giữ lời người đọc và vị trí từng ô, chuẩn hóa xuống dòng. Tên tệp và SHA-256 dưới đây nhận diện bản gốc lưu ngoài repo. Kiểm tra nguồn bằng `Get-FileHash ~/Downloads/W10_T11*`.

### User 001 (nội bộ)

Mã KD-001, ngày 26/12/2026 trên trang 1, trang 2 để trống mã và ngày. Người phát triển dự án.

`W10_T11_Phieu_danh_gia_doc_lap.pdf` · `4c9a5fc29eb422480c89c82dc5b084142b1ab66d3493c39d8e45f939883e1810`

| Mẫu | Diễn giải | Rõ | Hữu ích | Nhận xét hoặc lý do bỏ trống |
| --- | --- | --- | --- | --- |
| 01 | Okey, tôi sẽ học trong 60 phút<br>Hạn nộp là... wtf? | 5 | 3 | Số phút quá nhiều<br>Tôi cần biết còn n ngày, m giờ, t phút |
| 02 | Tôi đã update session mission<br>Tôi còn dư dả thời gian<br>Tôi được học trong tgian tôi thích | 5 | 3 | Như trên |
| 03 | Giống Mẫu 01 | — | — | — |
| 04 | Shietttt, tôi chỉ có thể trì hoãn tối đa 2 tiếng | 5 | 5 | Với deadline cận, có thể thêm thông báo nhấn mạnh hơn, in đậm các thứ |
| 05 | Giống mẫu 01 | — | — | — |
| 06 | Giống mẫu 01 | — | — | — |
| 07 | Giống mẫu 01 | — | — | — |
| 08 | Tôi cần làm việc 120 phút, chia ra làm 2 lần làm độc lập | 3 | 4 | Tôi cần thông tin cụ thể hơn |
| 09 | — | 3 | 3 | Đây là thông tin khá quan trọng, tôi cần biết task nào/ngày nào cần được ưu tiên nhiều nhất |
| 10 | — | 4 | 3 | Hai câu nói bị trùng ý với nhau |

### Hikari (độc lập)

Mã codename:Hikari trên cả hai trang, không ghi ngày. Người đọc bên ngoài dự án.

`W10_T11_Phieu_danh_gia_doc_lap (1).pdf` · `392fb56aafb2090372064aff9c0962fc87fa5828e23bec264de161f037035c12`

| Mẫu | Diễn giải | Rõ | Hữu ích | Nhận xét hoặc lý do bỏ trống |
| --- | --- | --- | --- | --- |
| 01 | Tôi sẽ học trong 60 phút và hạn nộp<br>là cái gì cơ ._____. | 2 | 3 | Tính ra x ngày, y giờ |
| 02 | Tôi đổi nhiệm vụ hệ thống. Nhưng tôi <br>học bao lâu cơ? | 3 | 3 | Như trên |
| 03 | Nó là cái 1 | — | — | — |
| 04 | Tôi có thêm 120 phút (2 tiếng) để nộp<br>bài sau buổi học | 5 | 5 | — |
| 05 | Nó vẫn là cái 1 | — | — | — |
| 06 | Sao 1 nhiều thế | — | — | — |
| 07 | Plz stop | — | — | — |
| 08 | 2 phiên làm việc 1 ngày, mỗi phiên 120<br>phút | 3 | 3 | Chưa cụ thể giờ |
| 09 | — | 1 | 2 | Rối quá, chả hiểu gì cả .____. |
| 10 | Như cái 8 | — | — | — |

## Phát hiện và đề xuất UX

| Bằng chứng | Cải tiến để xem xét sau W10 |
| --- | --- |
| 01–02 · Cả hai khó đọc khoảng cách tới hạn tính bằng hàng nghìn phút. User 001 còn đề nghị nhấn mạnh hạn gần ở 04. | Hiển thị theo ngày, giờ và phút, phân biệt khoảng cách tới hạn với thời lượng học. |
| 08 · User 001 hiểu 120 phút là tổng, Hikari hiểu mỗi phiên kéo dài 120 phút. | Ghi rõ “Tổng thời gian học cả tuần là 120 phút, chia thành 2 phiên”. Không suy ra hai phiên dài bằng nhau. |
| 09 · Hikari chấm độ rõ 1/5 khi cả ngày và công việc đều đồng hạng. User 001 muốn biết ngày và việc nào cần ưu tiên. | Tách hai thống kê, nói rõ các bên bằng nhau về thời lượng. Không suy ưu tiên từ thời lượng. |
| 02 · Sau đổi nhiệm vụ, Hikari hỏi học bao lâu. Câu chỉ nêu khoảng cách tới hạn và buổi ưu tiên. | Nêu thời lượng phiên khi có dữ kiện đã xác minh. |
| 03, 05–07 · Hai người nhiều lần dẫn về 01. Theo mapping, 01/06/07 trùng nguyên văn, 03/05 trùng nhau và chỉ khác 01 ở số phút. User 001 cũng thấy hai câu trong 10 lặp ý. | Gộp nội dung trùng trong phiếu tương lai, giữ liên kết tới từng fixture. Rút gọn câu tóm tắt lặp ý. |

## Giới hạn

Chỉ có hai người, trong đó một người phát triển có thể thiên lệch do đã biết hệ thống. Không khái quát cho người dùng hoặc coi 11 lượt chấm là 11 người độc lập. Có 9/20 dòng thiếu điểm, tập được chấm khác nhau và mẫu lặp làm giảm độ đa dạng. Không thể kết luận nguyên nhân bỏ điểm hoặc so sánh hiệu quả giữa chiến lược.

Phiếu dùng fixture mô phỏng, các nhánh matrix dùng strategy double. Chưa chứng minh bộ đọc bao phủ native fallback/rescue và mọi dạng tóm tắt. Các đề xuất trên chưa triển khai và không thay đổi yêu cầu hay trạng thái AC.
