# Minor ADR

[Chỉ mục](../W6.5-initial-evaluation.md) · [Quyết định của plan](../../dev-plan/W6.5-initial-evaluation/minor-adr.md)

Owner chọn chạy OpenAI-compatible trước trong trao đổi ngày 2026-12-22. W6.5-04 vẫn **OPEN** về danh sách provider/model bắt buộc của Gate B v2.

Owner duyệt chỉnh prompt, schema và phản hồi lỗi cho opaque reference ngày 2026-12-22. Cả ba reference chỉ có hiệu lực trong run hiện tại. Supervisor có thể chọn submit, Critic, repair hoặc song song sau khi có candidate hợp lệ. Chốt 10 lượt live mỗi phiên bản cho fixture ban đầu, cùng cap Planner 6 của canary và cửa sổ 55/60 giây. [Báo cáo kiểm thử](test-plan-report.md#độ-tin-cậy-của-reference)

## F01

`w6.4-pilot-v3` xác định policy runtime mới với mặc định 6 lượt mỗi lần giao việc Planner. Worker kiểm tra policy đã đóng băng theo cơ chế hiện hành. Run mang policy v2 còn chờ thực thi sẽ bị từ chối khi kiểm tra phiên bản. [Quyết định của owner](../../dev-plan/W6.5-initial-evaluation/minor-adr.md) · [Kiểm thử](test-plan-report.md#f01)
