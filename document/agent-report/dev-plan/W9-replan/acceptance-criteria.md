# W9 · Acceptance Criteria

[Chỉ mục](../W9-replan.md) · [Test Plan](test-plan-report.md#test-plan)

| AC | Điều kiện nghiệm thu | Kiểm tra |
|---|---|---|
| W9-AC01 | Sinh viên đúng owner có thể tạo REPLAN cho tuần Active thuộc scope đã chốt; request Generate cũ còn dùng được. Replay đúng run; key trùng khác mode bị từ chối. | T01 |
| W9-AC02 | 100% logical ID/task/giờ/pin/provenance của phiên quá khứ, đang diễn ra, đã check-in và ghim được bảo vệ; ghim xung đột chặn đề xuất hoặc Apply với thông báo cụ thể. | T02, T04 |
| W9-AC03 | Phiên mới nằm trong slot hợp lệ sau cutoff và trước khi sang tuần; còn effort theo W8 và giới hạn reservation W5; thiếu thời gian ưu tiên deadline gần và hiện số phút chưa xếp. | T02, T03 |
| W9-AC04 | Nháp và diff có base revision chính xác. Xem nháp, hủy hoặc lỗi giữ nguyên Active. Diff đọc được sau tải lại. Apply xác nhận tạo đúng một revision Active và replay kết quả. | T01, T04, T06 |
| W9-AC05 | Check-in/lịch bận/task/pin/Active thay đổi hoặc clock vượt biên phiên giữa submit, compute, publish và Apply khiến nháp lỗi thời bị chặn. Không mất ledger, revision hoặc receipt khi thao tác cạnh tranh. | T04, T05 |
| W9-AC06 | Phiên lịch sử vẫn trỏ allocation đúng lúc bắt đầu. Phiên bù có ID mới, vào mẫu số ở endAt riêng. Check-in và snapshot đã chốt được bảo toàn; Apply không tự ghi credit. | T05, T07 |
| W9-AC07 · SHOULD | Banner hiện khi từ hai Missed hoặc có ONE_OFF mới trong tuần theo vòng đời đã chốt. Nhấn banner mở luồng replan do sinh viên điều khiển. | T06 |
| W9-AC08 | Bốn chiến lược W6 đi qua verifier chung; lỗi provider giữ fallback/cảnh báo hiện hữu. Migration giữ run/revision cũ. Truy vấn mới thuộc repository interfaces. | T01, T03, T07 |

Nguồn truy vết từng điều kiện ở [Root Requirements](requirements.md), [Detail Design](detail-design.md) và [ma trận UC-09](../../../approved-application-docs/system-design/07-evaluation-strategy.md). Toàn bộ AC W9 đang chờ triển khai và kiểm chứng.
