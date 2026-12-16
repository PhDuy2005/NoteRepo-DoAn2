# AC — trạng thái thực thi

[Chỉ mục](../W5-planning-foundation.md) · [AC gốc](../../dev-plan/W5-planning-foundation/acceptance-criteria.md) · [Test Report](test-plan-report.md).

| AC | Trạng thái | Bằng chứng / giới hạn |
|---|---|---|
| AC01 | PASS — nền W5 | MySQL fresh schema và upgrade V6→V7; unique owner/week/revision/logical allocation, owner/task/pointer FKs; immutable JPA content. Production transaction ghi draft/lifecycle/pointers thuộc W6, chưa được chứng minh ở W5. |
| AC02 | PASS | MySQL + MockMvc: owner/foreign owner có ADMIN, anonymous, revision sai plan, headers, envelope và JSON snapshots/diff/warning |
| AC03 | PASS | 12 engine tests gồm duration 30/180/181, alignment/day/week, half-open, deadline equality, cap, break14/15, owner/demand, protected/pin, DST và corpus |
| AC04 | PASS | Snapshot unit + MySQL: protected history/ongoing, outstanding other-week reservation, input/base revision provenance; owner-lock cạnh tranh có reservation thật; effort giữ nguyên |
| AC05 | PASS | Deterministic/revalidated fallback, split/residual, priority deadline/importance/ID, no tasks/no capacity, adversarial corpus |
| AC06 | PASS — giới hạn W5 | Provider runtime đọc active sessions thật, giữ history, chặn ongoing/future và recheck Clock/fingerprint; cấu hình INTEGRATED bị từ chối. Chưa có ledger check-in W8 hoặc atomic Apply W6. |
| AC07 | PASS — với SKIP đã nêu | Query chỉ trong repository interfaces; Checkstyle/PMD main/test PASS, 173 regression/W5 tests PASS. W4 upgrade test SKIP vì thiếu DB URL riêng. |

Trạng thái kiểm chứng khác với nghiệm thu của người dùng. Không đóng W6 hoặc các phần check-in của D-09 bằng test W5.
