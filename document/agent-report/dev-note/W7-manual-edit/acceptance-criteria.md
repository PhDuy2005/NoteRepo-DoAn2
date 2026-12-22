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
