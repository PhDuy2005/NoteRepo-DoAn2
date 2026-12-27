# W10 · Giải thích quyết định xếp lịch

**Thiết kế đã duyệt · chờ nghiệm thu W10** · 27/12/2026 · [Trạng thái và kiểm chứng cuối](../dev-note/W10-explanation.md)

Chủ dự án duyệt [W10-04 · APPROVED A](W10-explanation/minor-adr.md) tại `df8d886`. [W9 §4](W9-replan/detail-design.md) chỉ sửa cách ghi và kiểm tra nguồn audit trên bản sao. W10-01–03 giữ APPROVED A. Review tại `497d182` chấp nhận F01–F06 và yêu cầu sửa F07–F10.

### Kết quả review thiết kế độc lập

Review độc lập tại `853ee819af3148c8cfd10f6b91978acaacfe9c0f` yêu cầu thay đổi duy nhất ở D3 cho F03/F08. Owner đã duyệt tài liệu và finding này. Ngày 25/12/2026, reviewer độc lập trả **APPROVED** sau khi đọc trực tiếp bản sửa working tree từ `853ee819`, đối chiếu F03/F08 và hồi quy trực tiếp liên quan; đây không phải review lại toàn bộ thiết kế. Nguồn: kết quả reviewer và chỉ thị owner trong phiên làm việc này; xem [evidence](W10-explanation/evidence.md).

Theo chỉ thị owner *W10 — Mandatory Design Review Gate* ngày 25/12/2026, Phase 1 chỉ bắt đầu sau khi owner cho phép triển khai rõ ràng. Owner đã cho phép triển khai W10 trong phiên làm việc ngày 25/12/2026. Việc này không sửa yêu cầu sản phẩm đã duyệt.
[W10 trong roadmap](../../approved-application-docs/system-design/06-implementation-roadmap.md) bao gồm UC-10, popup “Tại sao?” và tóm tắt chiến lược tuần trên Planner và Calendar. Java dựng câu từ dữ kiện lưu lúc xếp phiên. Khi lịch cũ thiếu bằng chứng, người học thấy thông báo thiếu dữ liệu. Mỗi lần xếp mới phải có lời giải thích đạt yêu cầu.

| Tài liệu | Nội dung |
| --- | --- |
| [Root Requirements](W10-explanation/requirements.md) | R1–R7 và giới hạn W6–W9 |
| [Detail Design](W10-explanation/detail-design.md) | D1–D6, ma trận thao tác, JSON, API và UI |
| [Evidence](W10-explanation/evidence.md) | B1–B8 và truy vết F01–F10 |
| [AC](W10-explanation/acceptance-criteria.md) | AC01–AC08 |
| [Test Plan / Report](W10-explanation/test-plan-report.md) | T01–T12 và cách đo E30 |
| [Minor ADR](W10-explanation/minor-adr.md) | W10-01–04 APPROVED A |

Trạng thái triển khai, kết quả kiểm tra thực tế và các phần còn chờ nằm tại [dev-note W10](../dev-note/W10-explanation.md).
