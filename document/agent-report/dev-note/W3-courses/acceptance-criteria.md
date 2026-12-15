# W3 — Trạng thái tiêu chí chấp nhận

[Chỉ mục kết quả](../W3-courses.md) · [Tiêu chí trong kế hoạch](../../dev-plan/W3-courses/acceptance-criteria.md) · [Kết quả kiểm thử](test-plan-report.md#test-report)

| ID | Kết quả kỹ thuật và bằng chứng |
|---|---|
| AC01 | PASS · Browser cuối kiểm màu mặc định, mã trống, sửa và xóa giá trị tùy chọn. |
| AC02 | PASS · HTTP phân trang, thứ tự ổn định với tên trùng, tổng số và lọc theo owner. Browser kiểm lùi trang cuối. |
| AC03 | PASS · JUnit và HTTP kiểm biên, màu sai, owner giả và trọng số. HTTP xác nhận version ổn định khi từ chối tên trắng. |
| AC04 | PASS · T04 kiểm quyền, cách ly owner, replay chéo và đối chiếu MySQL. |
| AC05 | PASS · JUnit rollback receipt và QA kiểm cạnh tranh phiên bản với W1, stale, thay payload và replay. |
| AC06 | PASS · Preview, hủy, xác nhận, replay và giữ bản ghi trong API và browser cuối. |
| AC07 | PASS · V1–V5 trên schema trống, nâng V4 có fixture. Rà source chỉ thấy truy vấn runtime W3 trong repository. |
| AC08 | PASS · Browser cuối kiểm hai banner tiếng Việt, cách ly tài khoản và hồi quy mock. Vitest kiểm trực tiếp phản hồi muộn khi đổi danh tính. Browser chưa quan sát được phản hồi đó tới UI sau điều hướng. |
| AC09 | **NOT VERIFIED / pending W4–W9** · Policy D-09 đã approved; chờ provider Task/Session và real workflow/evidence theo các milestone. T08 real integration chưa chạy. Test doubles không đủ để PASS. |

### Finding Archive Impact

| Gate | Trạng thái hiện tại |
|---|---|
| AI01 lifecycle/fail closed/rollback contract | **PASS ở mức contract W3** · `ProviderCourseArchiveImpactReaderTest` và MySQL Course API rollback/replay tests trong full copy gate; không khẳng định module Task/Session thật. |
| AI02 provider thật, owner isolation | **NOT RUN**; Task/Session chưa tích hợp. |
| AI03 mutation lock/version/confirmation concurrency | **NOT RUN** với database/provider thật; test double không đủ. |
| AI04 archive linked entity/history theo D-09 | **NOT RUN**; policy đã approved, chờ module và real integration evidence. |

Chủ dự án chưa xác nhận nghiệm thu triển khai.
