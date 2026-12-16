# W5 — Nền tảng kế hoạch

**Status: ĐƯỢC YÊU CẦU TRIỂN KHAI.** Ngày 2026-12-16; baseline khảo sát `31223e5`. Owner yêu cầu triển khai W5 với tối đa 5 subagent Terra/Luna sau lượt lập plan; W5-01–05 đã ghi APPROVED trong ADR. Quyền triển khai không sửa approved requirements hay cấp quyền commit. [Kết quả và kiểm chứng thực tế](../dev-note/W5-planning-foundation.md).

Persistence, immutable revision/session, validator thuần, fallback và query; chuẩn bị tích hợp archive Session.

## Chỉ mục

- [Root Requirements](W5-planning-foundation/requirements.md)
- [Detail Design](W5-planning-foundation/detail-design.md)
- [Evidence baseline](W5-planning-foundation/evidence.md)
- [AC](W5-planning-foundation/acceptance-criteria.md)
- [Test Plan / Report](W5-planning-foundation/test-plan-report.md)
- [Minor ADR](W5-planning-foundation/minor-adr.md)

**Test state:** baseline của lượt lập plan là khảo sát tĩnh. Kết quả triển khai, test thực chạy và các gate hiện tại chỉ ghi trong [dev-note / Test Report](../dev-note/W5-planning-foundation/test-plan-report.md).

Dependency: W2/W4 và các quyết định W5; [W6](W6-generation.md) chỉ đi tiếp sau cổng W5. Không commit nếu chưa được yêu cầu.
