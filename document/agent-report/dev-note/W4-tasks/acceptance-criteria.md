# Acceptance Criteria

[Index](../W4-tasks.md) · [AC nguồn](../../dev-plan/W4-tasks/acceptance-criteria.md)

**LOCAL VERIFICATION COMPLETE, có T07 DEFERRED BY OWNER.** Final backend gate và final JAR live browser PASS. Không tự thay owner acceptance hoặc nghiệm thu các module tương lai.

**W4-QA01 2026-12-15:** owner cho phép tạm hoãn T07; các mục T07 còn thiếu trong bảng là **DEFERRED BY OWNER / NOT RUN**, không bắt buộc chạy trong đợt hiện tại. AC nghiệp vụ không bị sửa, final gate/browser JAR cuối đã đối chiếu PASS trong Test Report.

| AC | Bằng chứng hiện có | Trạng thái / giới hạn |
|---|---|---|
| AC01 | TaskAccess anonymous/ADMIN-only/profile/foreign course; TaskApi owner isolation; migration FK | PASS — final gate |
| AC02 | API importance/type/null/unknown/overflow, form exact minutes, domain bounds | PASS — final gate |
| AC03 | Domain/Clock tests: effort/complete/archive; credit fixture tổng hợp, không fake production endpoint | PASS — final gate |
| AC04 | Clock trước/bằng/sau deadline, offset, overdue edit, status precedence | PASS — final gate |
| AC05 | TaskAccess filters/pagination và live archived history | PASS — final gate |
| AC06 | Live mixed real cascade, direct archive, completed/effort/history giữ nguyên; Course rỗng regression | PASS — final JAR live run f1c8e9a3 |
| AC07 | Rollback Course/Task/version; receipt absence assertion đã thêm; create-vs-create và reassign-vs-confirm | T07 bổ sung DEFERRED BY OWNER / NOT RUN; phần đã chạy PASS và final gate PASS |
| AC08 | FE183/183, type/build/token, mocked visual matrix, live3/3 | PASS — final JAR live run f1c8e9a3 |
| AC09 | Stale/uncertain retry/component coverage; A response delivery sau B; race tests | PASS — final JAR và Astra review; T07 bổ sung hoãn |
| AC10 | Fresh/upgrade có availability PASS trên8.0.45, repository-only review, independent review/EXPLAIN | PASS local full gate; CI/MySQL8.4 NOT RUN |

## Cập nhật review độc lập

Terra review độc lập đã đọc TaskService, Course cascade/receipt, repository/controller/tests, chưa xác nhận lỗi backend cụ thể. Gap validation/security/Clock/filter/migration đã được bổ sung và có report tương ứng; T07 mở rộng chưa làm. Không dùng “chưa tìm thấy bug” hay XML0 failures thay terminal full gate.

FE findings đã sửa và retest PASS trước chỉ thị phân vai mới. Astra từ đây chỉ điều phối/review; Terra/Luna thực thi. Gate D-09 liên module Session/revision/check-in/summary vẫn OUTSIDE W4 / NOT VERIFIED; không đóng W3 AC09/T08 tổng thể.
