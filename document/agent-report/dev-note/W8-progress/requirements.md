# W8 · Root Requirements

[Chỉ mục](../W8-progress.md)

- [D-09](../../../approved-application-docs/system-design/decisions/D-09-archive-impact-and-completion-rate.md) quy định lịch theo allocation có hiệu lực lúc bắt đầu. Mã hiện tại đọc lịch sử appliedAt, chọn lần bắt đầu đầu tiên theo logical ID, rồi lọc endAt theo asOf.
- [API check-in](../../../approved-application-docs/system-design/04-api-contract.md#check-in-and-progress) quy định cách xác định actualMinutes cho cả ba outcome. Các biên giá trị đã có kiểm thử domain riêng.
- [D-04](../../../approved-application-docs/system-design/08-decision-register.md) và [Minor ADR W8](../../dev-plan/W8-progress/minor-adr.md) để mở chính sách hạch toán, ước lượng còn lại và lịch chốt tổng kết.
