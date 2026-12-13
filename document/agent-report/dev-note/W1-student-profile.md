# W1 — Ghi nhận triển khai hồ sơ sinh viên

**Cập nhật:** 2026-12-14 · **Trạng thái:** Kiến trúc repository-interface đã được áp dụng và backend/MySQL verification sau refactor PASS; acceptance implementation của user vẫn **PENDING** review cuối. Kết quả chạy trước repository refactor được giữ lại với nhãn lịch sử, không đại diện cho code hiện hành.

## Chỉ mục W1 dev-note

- [Root Requirements](W1-student-profile/requirements.md)
- [DD — Detail Design](W1-student-profile/detail-design.md)
- [Evidence](W1-student-profile/evidence.md)
- [AC — Acceptance Criteria](W1-student-profile/acceptance-criteria.md)
- [Test Plan/Report](W1-student-profile/test-plan-report.md) — báo cáo kết quả thực tế duy nhất.
- [Minor ADR](W1-student-profile/minor-adr.md)

Nguồn kế hoạch: [W1 dev-plan](../dev-plan/W1-student-profile.md). Test Plan gốc ở [plan Test Plan/Report](../dev-plan/W1-student-profile/test-plan-report.md); kết quả cập nhật chỉ ghi ở note này.

## Acceptance boundary

`ProfileService` ban đầu bị user từ chối do truy vấn DB trực tiếp. Code hiện tại đã chuyển query qua `StudentProfileRepository` và `CommandReceiptRepository`; static scan và post-refactor backend/MySQL checks PASS. User acceptance vẫn **PENDING** review cuối.
