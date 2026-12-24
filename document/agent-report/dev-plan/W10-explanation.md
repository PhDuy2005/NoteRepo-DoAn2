# W10 · Giải thích quyết định xếp lịch

**Implementation readiness · PENDING FINAL DESIGN REVIEW** · Phase 0 · 25/12/2026

Chủ dự án duyệt [W10-04 · APPROVED A](W10-explanation/minor-adr.md) tại `df8d886`. [W9 §4](W9-replan/detail-design.md) chỉ sửa cách ghi và kiểm tra nguồn audit trên bản sao. W10-01–03 giữ APPROVED A. Review tại `497d182` chấp nhận F01–F06 và yêu cầu sửa F07–F10.

### Yêu cầu review thiết kế độc lập

Đề nghị reviewer độc lập đánh giá commit Phase 0 trên `w10` so với `df8d886` theo [ma trận F01–F10](W10-explanation/evidence.md). Kiểm tra hồi quy F01–F06, đối chiếu F07 với W9 §4 và W7, F08 với hạn gốc qua DST, F09 với điều kiện GENERATE/REPLAN và F10 với factors trên cả hai màn hình. Xin ghi SHA, kết luận từng finding, vị trí cần sửa và verdict chung.

Theo chỉ thị owner *W10 — Mandatory Design Review Gate* ngày 25/12/2026, Phase 0 dừng sau khi gửi yêu cầu review. Chỉ được bắt đầu Phase 1 khi review độc lập trả **APPROVED** và sau đó owner cho phép triển khai rõ ràng.

[W10 trong roadmap](../../approved-application-docs/system-design/06-implementation-roadmap.md) bao gồm UC-10, popup “Tại sao?” và tóm tắt chiến lược tuần trên Planner và Calendar. Java dựng câu từ dữ kiện lưu lúc xếp phiên. Khi lịch cũ thiếu bằng chứng, người học thấy thông báo thiếu dữ liệu. Mỗi lần xếp mới phải có lời giải thích đạt yêu cầu.

| Tài liệu | Nội dung |
| --- | --- |
| [Root Requirements](W10-explanation/requirements.md) | R1–R7 và giới hạn W6–W9 |
| [Detail Design](W10-explanation/detail-design.md) | D1–D6, ma trận thao tác, JSON, API và UI |
| [Evidence](W10-explanation/evidence.md) | B1–B8 và truy vết F01–F10 |
| [AC](W10-explanation/acceptance-criteria.md) | AC01–AC08 |
| [Test Plan / Report](W10-explanation/test-plan-report.md) | T01–T12 và cách đo E30 |
| [Minor ADR](W10-explanation/minor-adr.md) | W10-01–04 APPROVED A |

**NOT RUN** cho toàn bộ kiểm thử triển khai W10. Đợt này dừng ở review thiết kế W10.
