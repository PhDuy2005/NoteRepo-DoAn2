# Detail Design

[Chỉ mục W6.2](../W6.2-shared-harness.md)

## 1. Accept, dispatch và lưu policy

- Thêm bốn giá trị strategy và một hợp đồng `PlanningStrategy` nhỏ dựa trên `PlanningSnapshot` và context theo run. Worker chọn bằng giá trị đã lưu trong run. Bind `edumate.planning.strategy`, mặc định WORKFLOW. Giá trị enum hợp lệ nhưng chưa hỗ trợ bị từ chối tại Generate trước khi tạo run mới, với mã lỗi có nghĩa. Replay idempotency trả bản ghi gốc. Worker cũng phòng trường hợp gặp strategy không khả dụng trong bản ghi.
- Thêm đúng một migration sau V8. Lưu requested strategy và policy bất biến gồm acceptedAt, hai deadline tuyệt đối, repair cap, định danh provider/model và cấu hình định tuyến không chứa bí mật, prompt version/hash và rules version. Tái dùng `created_at` và `deadline_at` nếu phù hợp. DETERMINISTIC có provider/model/prompt N/A. So khớp policy khi claim/chạy, ưu tiên strategy đã lưu dù mặc định đổi. Nếu policy đã chốt không còn khả dụng, kết thúc với lý do policy không khả dụng. Không tái tạo cấu hình lịch sử từ môi trường mới hoặc lưu credential.
- Migration giữ run và revision cũ. Với run cũ chưa terminal và thiếu policy, kết thúc rõ ràng theo phương án W6.2-D03. Repository giữ các truy vấn và guard của claim, expiry, finish và publication.

## 2. Compute và candidate

- DETERMINISTIC gọi W5 qua `PlanningEngine.generate` và kiểm tra `valid()`. WORKFLOW gọi đúng vai PLANNING cho lượt đầu và mỗi repair. Tái dùng transport, input alias, strict parser, protected rows, `requiredOrder` và cutoff feedback. Bổ sung feedback verifier dạng mã và alias an toàn khi có thể. Dùng summary và warning tính trong Java. Gắn prompt version/hash riêng cho contract WORKFLOW.
- Worker truyền cùng compute deadline tuyệt đối xuống transport và giới hạn thời gian đợi Future. Khi đã qua mốc compute, bỏ qua generation mới. Cho phép deterministic fallback trong cửa sổ finalization nếu còn execution budget. Giữ executor hữu hạn và hủy/loại kết quả đến muộn. Lease của run mới bao phủ đến execution deadline, do đó tiến trình khởi động lại có thể xử lý queue còn hạn và expire run đang chạy khi hết hạn mà không cấp lại repair budget.
- Giới hạn candidate pool trong bộ nhớ theo lần thực thi đã claim. Lưu bản sao bất biến của allocation đã được verifier xác nhận. Kiểm tra deadline, đăng ký candidate và đóng pool trong cùng cơ chế đồng bộ để worker vẫn nhìn thấy candidate đã xác minh khi Future timeout. WORKFLOW trả ngay khi có candidate hợp lệ. Nếu worker gặp lỗi hoặc timeout sau khi candidate đã được đăng ký và trước khi hoàn tất bình thường, chọn theo vector BR-PLAN-006 rồi dùng thứ tự đăng ký làm tie-break ổn định. Dùng fault injection để kiểm tra đường PARTIAL mà không thêm bước hậu kiểm bằng LLM.

## 3. Finalization và tương thích

| Trường hợp | Lifecycle | Outcome | Actual strategy / provenance của kết quả |
|---|---|---|---|
| W5 chủ đích hoàn tất | SUCCEEDED | SUCCESS | DETERMINISTIC / RULE_BASED |
| Workflow hoàn tất hợp lệ | SUCCEEDED | SUCCESS | WORKFLOW / AI |
| Workflow cứu được candidate đã xác minh | SUCCEEDED | PARTIAL | WORKFLOW / AI |
| Workflow không có candidate hợp lệ, W5 fallback hợp lệ | SUCCEEDED | FALLBACK | DETERMINISTIC / RULE_BASED |
| Snapshot hoặc base draft đã đổi | STALE | STALE | Ghi strategy đã chạy nếu có, không có provenance của draft mới |
| Hết execution deadline, policy/strategy không khả dụng hoặc không có kết quả có thể công bố | FAILED | FAILED | Ghi strategy đã chạy nếu có, không có provenance của draft mới |

- Giữ owner lock, kiểm tra inputVersion/base active/latest draft, live verifier và claim CAS. Kiểm tra hạn ở bước publication cuối sau các thao tác có thể chờ hoặc flush, rollback nếu đã quá hạn hoặc mất claim. Metadata terminal và revision receipt cùng transaction. Expiry cũng ghi outcome và termination, kể cả run chưa được chạy. Candidate hợp lệ rỗng vẫn đi theo lifecycle hiện có.
- Lưu lý do kết thúc và usage từ cùng context, gồm queue/compute/elapsed, số model call đã bắt đầu, repair đã dùng và candidate đã xác minh. Token count ghi khi provider có số liệu, tool/delegation bằng 0 cho hai baseline. Khi tiến trình mất dữ liệu usage đang giữ trong bộ nhớ, ghi phần biết được và đánh dấu phần thiếu là unavailable. Ghi JSONL vòng đời và usage bằng version/enum/counter an toàn. Trace terminal từ kết quả đã commit, cách ly lỗi ghi trace. Giữ nguyên dữ liệu trace lịch sử và mặc định ghi metadata theo D-13.
- Giữ shape status và SSE. Thêm `executionOutcome` vào summary của draft Generate để FE nhận diện FALLBACK và PARTIAL. Draft lịch sử thiếu trường mới tiếp tục dùng cách hiển thị dựa trên provenance. Archive và Human Apply giữ giao dịch hiện có, với live revalidation ở Apply.

Thực hiện lần lượt policy/migration → baseline và budget → publication/trace/FE → kiểm thử và cập nhật W6 dev-note.
