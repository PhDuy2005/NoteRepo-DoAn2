# Mapping riêng cho owner — không gửi người đọc

Nguồn: `.tmp/w10-e30-freeze-20261226/capture/`; fixture mô phỏng, output thực của test, không phải dữ liệu người dùng thực. Các nhánh matrix dùng strategy double. PARTIAL chưa chứng minh native rescue; FALLBACK matrix chưa chứng minh native fallback. Không suy các nhóm còn thiếu đã đủ. Khóa thuộc JSON được đặt tên theo case.

| Mẫu | Nhóm / nguồn | Khóa | Nội dung đối chiếu |
|---|---|---|---|
| 01 | `DETERMINISTIC-GENERATE-SUCCESS` | `reads.new-1` | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 14265 phút. |
| 02 | `MANUAL-ADD-PATCH-REPLACE` | `reads.replace` | Bạn đã đổi nhiệm vụ của phiên học này. Theo thông tin được ghi trong lịch đã lưu, phiên học kết thúc trước hạn nộp 9810 phút, giờ bắt đầu nằm trong buổi tối bạn ưu tiên. |
| 03 | `WORKFLOW-GENERATE-FALLBACK` | `reads.new-0` | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 14340 phút. |
| 04 | `LEGACY-VALID` | `reads.origin` | Dựa trên thời điểm được ghi lại trong dữ liệu đã lưu khi xếp lịch, phiên học này kết thúc trước hạn nộp 120 phút. |
| 05 | `SINGLE_AGENT-GENERATE-SUCCESS` | `reads.new-0` | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 14340 phút. |
| 06 | `MULTI_AGENT-GENERATE-PARTIAL` | `reads.new-1` | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 14265 phút. |
| 07 | `WORKFLOW-GENERATE-SUCCESS` | `reads.new-1` | Theo dữ liệu đã được ghi lại khi xếp lịch, phiên học này kéo dài 60 phút và kết thúc trước hạn nộp 14265 phút. |
| 08 | `DETERMINISTIC-GENERATE-SUCCESS` | `summary` | Tuần này bạn có 120 phút học trong 2 phiên trải trên 1 ngày. Công việc này được chia thành 2 phiên. |
| 09 | `SUMMARY-TIED` | `summary` | Tuần này bạn có 120 phút học trong 2 phiên trải trên 2 ngày. Có 2 ngày cùng có nhiều giờ học nhất, mỗi ngày 60 phút. Có 2 công việc cùng nhiều thời gian nhất, mỗi công việc 60 phút. |
| 10 | `DETERMINISTIC-REPLAN-SUCCESS` | `summary` | Tuần này bạn có 180 phút học trong 3 phiên trải trên 1 ngày. Công việc này được chia thành 3 phiên. |
