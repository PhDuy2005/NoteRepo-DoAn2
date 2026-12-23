# W7 · AC

[Chỉ mục](../W7-manual-edit.md) · [Tiêu chí gốc](../../dev-plan/W7-manual-edit/acceptance-criteria.md)

| AC | Trạng thái | Bằng chứng và phần còn thiếu |
| --- | --- | --- |
| AC1 | PASS | QA có vòng đời Active/Draft và kiểm inputVersion. Ca W7-01 trong MySQL kiểm phiên vừa kết thúc giữ nguyên allocation cũ và remaining. |
| AC2 | PASS | Matrices trên API và kiểm tra validator có kết quả trong Test Report. |
| AC3 | PASS cho luồng T3 đã chạy | QA kiểm fingerprint, replay, Apply và đếm đúng một audit ở revision retest. |
| AC4 | PASS cho W7 | QA có một winner khi hai lệnh cạnh tranh và rollback hoàn toàn khi insert receipt lỗi sau ghi audit. Ca W7-01 kiểm mốc bắt đầu và chặn dời/xóa khi ghim. |
| AC5 | PASS | Ghim, reload, lịch sử, Draft sửa và Apply bằng bàn phím và giữ dữ liệu nhập khi 409 đã kiểm qua browser. Generate giữ đúng ghim có audit hoặc dừng khi dữ liệu bận mới làm ghim bất hợp lệ. |
| AC-X | PASS | Ca W7 kiểm nâng V2 → V10 → V13 cùng lịch và audit cũ. Ca W8 kiểm chuỗi đến V14. Đã kiểm precondition, cách ly owner và cạnh tranh với ghi check-in theo cả hai thứ tự. [Migration](test-plan-report.md#test-report) |

## F02–F05 · Nghiệm thu remediation

- **F03 · PASS có phạm vi:** W7-01 giữ revision gốc và logical ID khi dời phiên đã kết thúc; W8 từ chối check-in sai allocation và không thêm credit. [AC W8 và trade-off](../W8-progress/acceptance-criteria.md#f03--kiểm-tra-phân-bổ-lịch-sử).
- **F04 · PASS ở kiểm thử frontend:** phân trang task active và archived độc lập, kể cả active rỗng; test kiểm nhiều trang, số trang khác nhau, cả hai rỗng, trùng ID và ánh xạ tên task/course của phiên lịch sử. Kết quả suite cuối được ghi trong test report khi nhận đủ bằng chứng.
- **F05 · OPEN:** quyết định bắt buộc key cho PATCH/DELETE và chính sách ngoại lệ vẫn chờ owner; [đối chiếu mã, contract, đề xuất và hệ quả](minor-adr.md#f05--đối-chiếu-quyết-định-còn-mở-2026-12-23).
- Cạnh tranh một winner và rollback: chờ kết quả gate cuối; không suy ra PASS từ baseline.

## Final Remediation · owner duyệt 2026-12-23

| Mục | Kết quả | Kiểm chứng |
|---|---|---|
| F03 / W7-01 amendment | PASS trên MySQL | Ca tích hợp kiểm allocation gốc bất biến, ID mới cho replacement và ID cũ cho move tương lai cùng task. W8 kiểm eligibility, ledger, replay, remaining và D-09. [AC W8](../W8-progress/acceptance-criteria.md#final-remediation--owner-duyệt-2026-12-23). |
| W7-02 | PASS | API thật bảo toàn envelope khi thiếu/sai key trên ba route. MySQL kiểm replay sau commit, conflict theo payload/If-Match/method và rollback sau flush receipt. API thật kiểm chính xác một revision, receipt và audit dưới cạnh tranh. |
| W7-03 | PASS | Unit kiểm nghỉ 14/15 phút và vi phạm cứng dù có override. API thật kiểm busy challenge và xác nhận bằng fingerprint có audit. |

[Lệnh và bằng chứng](test-plan-report.md#final-remediation--owner-duyệt-2026-12-23)
