# Detail Design

[Chỉ mục W6.5](../W6.5-initial-evaluation.md) · [AC](acceptance-criteria.md) · [Test Plan](test-plan-report.md)

## Corpus đề xuất

Fixture khai báo trước input, Clock/timezone, seed nếu có, điều kiện quan sát và oracle. Các ca chung dùng cùng snapshot logic cho bốn strategy, tài khoản/schema thử nghiệm tách biệt khi cần để Apply hay idempotency ở lượt trước không ảnh hưởng lượt sau. Giữ ID/quan hệ, thứ tự ưu tiên và thời điểm quy chiếu tương đương. Các ca lỗi theo vai trò chỉ chạy với strategy có nhánh tương ứng, ghi N/A kèm lý do cho từng ô. [Corpus chuẩn và phạm vi W6](../../../approved-application-docs/system-design/07-evaluation-strategy.md)

| ID | Fixture | Điều kiện đối chiếu |
|---|---|---|
| C01–C02 | Một task đủ chỗ; nhiều task đủ capacity | Phân bổ đúng demand khả thi, không quá effort; mỗi strategy thực thi đúng đường đã chọn |
| C03 | Thiếu capacity, deadline cạnh tranh và đồng hạng deadline | So vector priority với W5, kiểm tra tie theo importance và cảnh báo thiếu capacity |
| C04 | Slot cắt qua deadline, chạm busy endpoint, phần dư dưới 30 phút | Chấp nhận biên hợp lệ; từ chối phần vượt deadline hoặc session quá ngắn |
| C05 | Protected rows, gồm ca xung đột theo chính sách hiện hành | Giữ nguyên ID/task/thời gian hoặc chặn với lý do phù hợp |
| C06 | Preference xung đột, slot phân mảnh | Giữ hard rules; báo preferred minutes và phân mảnh theo định nghĩa đã khóa |
| C07–C08 | Malformed output/arguments, task ID ngoài snapshot; timeout trước candidate | Từ chối đúng lý do; repair có giới hạn hoặc fallback được xác minh; không xuất draft sai |
| C09 | Critic lỗi sau candidate hợp lệ; đối chứng Supervisor bỏ qua Critic tùy chọn | PARTIAL có candidate đã xác minh và nguyên nhân lỗi; ca đối chứng có thể SUCCESS |
| C10 | Planner/Critic độc lập, budget/slot contention, kết quả muộn | Quan sát overlap thực trên transport cùng run, cap đồng thời và reservation; bỏ kết quả muộn |
| C11 | Snapshot đổi giữa run; Apply stale, Apply cạnh tranh, truy cập chéo owner | Không xuất proposal stale hoặc tạo hai ACTIVE; kiểm tra active pointer và state phía DB/API |
| C12 | 10 môn, 25 task, busy định kỳ, nhiều deadline và protected rows khi fixture hỗ trợ | Đo queue, compute, finalization và từ Generate tới draft hiển thị; phân loại cả lượt lỗi và timeout |

## Thu thập và quy kết kết quả

1. Khóa manifest trước lượt đo gồm commit, fingerprint BE/FE và dataset, config strategy, hash prompt/rules/policy, model/provider, Clock, ngân sách, concurrency, số lần lặp và điều kiện warm-up. Dùng cùng provider/model ở nhóm AI trong một lượt đối chiếu. Nếu đổi cấu hình, tạo nhóm kết quả mới. [Quy tắc tái lập](../../../approved-application-docs/system-design/07-evaluation-strategy.md#test-pyramid-and-reproducibility)
2. Chạy oracle ngoài đường sinh lịch, dùng fixture expectations và phép kiểm tra interval/effort độc lập cho draft thực tế. Thêm đối chứng invalid để xác nhận oracle bắt được lỗi; đối chiếu vector priority với W5 đã khóa. Tách lỗi bị verifier chặn trong nội bộ khỏi draft sai xuất qua API. [Oracle](../../../approved-application-docs/system-design/07-evaluation-strategy.md#rule-traceability--invariant-oracle) · [Nguồn W5 hiện hành](evidence.md)
3. Mỗi lượt ghi fixture/repetition, strategy yêu cầu và strategy thực thi, provider/model hoặc fixture mode, first-pass validity, outcome/reason, candidate/provenance, thời điểm accepted/terminal/render, mức dùng budget, số repair, allocation/eligible demand/capacity, vector priority, preference và phân mảnh. Ghép transport span, JSONL, API receipt và DB bằng run ID/correlation ID; chỉ lưu trường cho phép. [Bằng chứng trace W6.4](../../dev-note/W6-generation/test-plan-report.md#w64-review-remediation)
4. Báo riêng full AI, PARTIAL rescue, fallback, deterministic và lỗi/stale. Báo p50/p95/max từ lượt đo được, công bố phương pháp tính và nhóm mẫu, phân biệt time-to-terminal của ca lỗi với time-to-draft của ca có draft. Có tokens/cost thì ghi nguồn, thiếu thì ghi unavailable. Không gán điểm tổng hợp khi D-07 còn mở. [Metrics](../../../approved-application-docs/system-design/07-evaluation-strategy.md#metrics-and-gates) · [ADR đo lường](minor-adr.md)

## Trình tự triển khai sau khi duyệt

Khóa fixture và môi trường → chạy corpus offline và fault/race → chạy live canary theo từng provider đủ điều kiện → chạy so sánh ban đầu và workload C12 → làm mới full regression trên artifact cuối → đối chiếu AC và bàn giao Gate B. Nếu phát hiện hồi quy, lưu lượt đỏ, sửa trong phạm vi đã duyệt, chạy lại ca xanh và các gate bị ảnh hưởng. Nếu thiếu môi trường/provider, hoàn thành nhóm độc lập và để AC liên quan **NOT VERIFIED**. [Test Plan](test-plan-report.md) · [Điều kiện Gate B](acceptance-criteria.md)
