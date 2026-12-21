# Detail Design

[Chỉ mục W6.3](../W6.3-single-agent.md) · [Yêu cầu R1–R9](requirements.md) · [Bằng chứng E1–E11](evidence.md) · [ADR](minor-adr.md)

Kế hoạch đã duyệt theo [W6.3-01–06](minor-adr.md). Cách tổ chức Budget Planner và ngưỡng phát hiện lặp dưới đây là đề xuất triển khai cho hai yêu cầu mới. Chỉ bật đường nhận run mới ở bước 5 sau khi đã nối worker, policy, trace và kiểm thử đường lỗi.

## 1. Budget Planner dùng chung cho bốn strategy

Theo [R3, R8–R9](requirements.md) và [E2, E4, E11](evidence.md), Budget Planner tính ngân sách từ policy đã nhận và phân bổ phần còn lại cho mỗi thao tác. Thành phần này chạy bằng Java, không gọi model để lập ngân sách và không chọn strategy.

| Strategy | Hạn mức và cách sử dụng |
|---|---|
| DETERMINISTIC | Một lần tính W5, không cấp model, tool, repair hay delegation. Giữ kiểm tra hạn và đăng ký kết quả. W5 chạy dự phòng cho đường AI chỉ dùng thời gian còn lại của run gốc. |
| WORKFLOW | Mỗi lượt PLANNING dùng đồng thời một lần gọi model và một lần đề xuất. Một lần sinh, tối đa ba lần sửa theo policy. Không cấp tool hoặc delegation. |
| SINGLE_AGENT | Tối đa 12 bước. Một bước bắt đầu khi gọi model và bao gồm tối đa một callback của phản hồi đó. Chỉ `validate_plan` tiêu lượt đề xuất. Giữ giới hạn sửa độc lập với số bước. |
| MULTI_AGENT | W6.3 kiểm thử hợp đồng bằng các nhánh giả lập. Supervisor và các nhánh dùng chung deadline cùng hạn mức toàn run. Chỉ Planner được dùng lượt sinh hoặc sửa, tối đa hai subagent đồng thời theo [D-15](../../../approved-application-docs/system-design/08-decision-register.md#d-15---bounded-supervisor-and-subagents---accepted). Giới hạn số call và delegation riêng còn mở cho W6.4, không kế thừa 12 bước của SINGLE_AGENT. |

### Lập ngân sách và cấp lượt

1. **Khi nhận run**, tính deadline tuyệt đối từ `acceptedAt`, chốt các giới hạn theo strategy và phiên bản quy tắc. Giữ hạn compute +55 giây, execution +60 giây. Không đưa 5 giây dành cho kết thúc vào thời gian chờ model.
2. **Khi claim**, khởi tạo trạng thái ngân sách trong `PlanningExecutionContext` từ policy đã lưu. Ví dụ queue và snapshot đã dùng 52 giây thì model và tool còn tối đa 3 giây. Không chia cứng 55 giây thành 12 phần. Khi replay, dùng receipt gốc. Không tạo thêm ngân sách khi đổi mặc định hoặc khi worker khởi động lại.
3. **Trước mỗi thao tác**, lấy thời gian còn lại bằng `max(0, computeDeadline - now)`. Budget Planner trả quyền thực hiện, các hạn mức còn lại và hạn kết thúc thao tác hoặc lý do từ chối. Timeout không vượt phần còn lại, kiểm tra lại trước khi chạy callback và nhận kết quả. Cấp lượt cùng lúc cho các giới hạn liên quan, ví dụ tool và lượt đề xuất ở `validate_plan`. Từ chối thì không trừ dở một hạn mức.
4. **Khi có nhiều nhánh**, dùng chung bộ đếm theo run. Cấp chỗ đồng thời và trừ hạn mức nguyên tử. Hoàn trả chỗ đúng một lần khi nhánh thực sự kết thúc, không hoàn lại lượt đã chạy vì lỗi hoặc hủy. Không cho nhánh con tự mở ngân sách. Nhiều run độc lập không dùng chung bộ đếm lượt.
5. **Khi dừng**, chốt số liệu và đóng quyền tính toán cùng pool. Worker chỉ dùng thời gian còn lại đến `executionDeadline` để cứu kết quả, chạy fallback, kiểm tra live và ghi DB. Giữ watchdog và các chốt hạn ở transaction, kể cả khi Budget Planner đã cho phép bắt đầu.

### Tích hợp với worker và policy

Theo [R1, R3](requirements.md) và [E1–E4](evidence.md), thêm `SingleAgentPlanningStrategy` vào danh sách `PlanningStrategy`. Dùng provider đã cấu hình, provenance `AI`, cho phép worker xử lý fallback. Giữ luồng riêng của WORKFLOW và DETERMINISTIC. Không tạo worker, queue hay transaction mới cho agent.

- Trong `PlanningProvider.currentPolicy`, chốt strategy, provider, model, định danh route đã băm, prompt version riêng, hash chỉ dẫn và schema tool chuẩn hóa, rules version, repair cap và hai deadline từ lúc nhận run. Thêm `agentPolicy` có phiên bản chứa các giới hạn SINGLE_AGENT và cấu hình phát hiện lặp. Hai baseline dùng các trường policy đã có. Không lưu URL thô hay khóa.
- Dùng policy của run để chạy. Đổi mặc định chỉ tác động run mới. Kiểm tra lại khả năng thực thi policy khi claim. Nếu không khớp phiên bản, model, route, quy tắc hay giới hạn thì `FAILED / POLICY_UNAVAILABLE` trước khi gọi model. Phân biệt với lỗi kết nối lúc thực thi được xử lý tại bước 4. Giữ đường đọc policy cũ thiếu `agentPolicy` cho hai baseline.
- Mở rộng `PlanningExecutionContext` theo từng claim. Kiểm tra còn hạn, còn lượt, chưa đóng và đặt chỗ cho từng thao tác dưới cùng cơ chế đồng bộ với `close`. Nhả khóa trước I/O và tính verifier. Khi nhận kết quả, kiểm tra lại hạn và trạng thái ngay lúc đăng ký hay submit. Không để callback muộn sửa pool, bộ đếm đã chốt hoặc receipt.

| Đại lượng | Quy tắc cho SINGLE_AGENT |
|---|---|
| `modelCalls` | Mỗi lần thực gọi SDK tiêu một bước, kể cả lỗi hoặc timeout. Tắt retry ẩn. Cho phép xử lý phản hồi của bước 12 trong hạn, kể cả submit. Không khởi động bước 13. |
| `toolCalls` | Tăng khi bắt đầu callback được phép, kể cả khi callback trả lỗi schema. Lệnh bị từ chối trước dispatch chỉ ghi sự kiện từ chối. Tối đa 12 callback gắn với 12 bước. Delegation bằng 0. |
| `generationAttempts` và `repairs` | Đặt chỗ một lần khi vào `validate_plan`, trước khi phân tích đối số. Lần đầu là sinh, sau đó mỗi lần thêm một repair, tối đa `1 + min(repairCap, 3)` lần đề xuất. Đọc, submit và live revalidation không tiêu repair. Hết lượt đề xuất vẫn được submit mã hợp lệ nếu còn ngân sách. |
| Dữ liệu | Thử 4.096 token đầu ra mỗi lượt, 64 KiB UTF-8 cho đối số hay kết quả một tool, 256 KiB cho lịch sử gửi đi mỗi lượt, tối đa 336 hàng mới và 4 candidate đã xác minh. Áp giới hạn cả response transport trước khi đưa vào lịch sử, giới hạn 256 KiB mỗi response. Quá giới hạn thì loại toàn bộ, không cắt lịch để hợp thức hóa. Đo lại trước khi chốt theo [kiến trúc §3](../../../approved-application-docs/system-design/05-agent-architecture.md#3-roles-and-contracts). |

Đếm lượt sửa của agent trực tiếp tại `validate_plan`. Giữ cách tính WORKFLOW theo lượt sinh của đường đó. W5 có 0 model, 0 tool và 0 repair. Các giới hạn thử nghiệm không thay thế deadline 55/60 giây.

## 2. Tạo bộ tool chỉ dùng snapshot

Theo [R2, R4, R6](requirements.md) và [E5–E7](evidence.md), tạo callback theo claim với snapshot bất biến và bảng alias riêng. Dùng mốc phút nguyên từ thứ Hai 00:00 theo múi giờ lịch. Chỉ Java biết ID thật. Giữ giới hạn snapshot hiện có, chặn trường lạ, khóa JSON trùng, dữ liệu nối đuôi, sai kiểu, alias lạ, số ngoài miền và hàng trùng. Không truyền service, repository hay client mạng vào tool.

| Tool và đầu vào | Kết quả cho model và ràng buộc |
|---|---|
| `read_demand({})` | Trả alias task, deadline, độ quan trọng, phút còn lại, phần đã giữ ở tuần khác, phần được bảo vệ và thứ tự ưu tiên. Tính nhất quán với W5, tránh trừ hai lần. |
| `read_capacity({})` | Trả khoảng rảnh theo ngày, phần giới hạn ngày còn lại và sức chứa ước lượng có nhãn `UPPER_BOUND`. Tách helper thuần từ W5 cho cutoff làm tròn lên, lịch bận, phiên được bảo vệ và buffer. Không hứa xếp được toàn bộ số phút này. |
| `read_baseline({})` | Tính W5 có kiểm tra trên cùng snapshot, trả vector phút theo alias khi hợp lệ. Nếu lỗi chỉ trả mã. Không đăng ký candidate AI và không đổi outcome. |
| `validate_plan({allocations})` | Mỗi hàng chỉ có `task`, `start`, `end`. Tái dùng `PlanningProviderRows.parse` để ghép protected từ snapshot. Gọi `PlanningEngine.validate` trên lịch đầy đủ, kể cả kiểm tra `PRIORITY_BELOW_FALLBACK`. Nếu sai, trả mã rule và chi tiết an toàn như cutoff tối thiểu. Nếu đúng, đăng ký bản sao bất biến rồi trả `candidateRef` riêng của claim. |
| `submit_plan({candidateRef})` | Chỉ nhận mã do claim này cấp và còn trong pool đang mở. Không nhận lại allocations. Chốt đúng phương án được chọn và kết thúc reasoning. Không ghi DB, không đổi ACTIVE. |

Không đưa nội dung tự do, tên, ghi chú, ID tài khoản, ID bản ghi, dữ liệu xác thực hoặc DTO `PlanningSummary` nguyên bản ra ngoài. Không có tool delegation, Apply hay override. Chưa thêm chấm điểm mềm khi chưa có công thức được duyệt. Giải phóng hội thoại, alias và pool khi kết thúc. Không phục hồi lượt sửa bằng cách chạy lại claim đã hết lease.

## 3. Vòng lặp native do ứng dụng kiểm soát

Theo [R2, R3, R6](requirements.md) và [E5](evidence.md), tách adapter trả `ChatResponse` khỏi đường text WORKFLOW. Dùng Spring AI `ToolCallback` và schema allowlist trên OpenAiChatModel cho cả hai provider. Giữ cấu hình route, không tự chuyển provider. Tạo `SystemMessage` chứa quy tắc và hợp đồng tool, `UserMessage` chỉ chứa ngữ cảnh số cần thiết như cutoff, giới hạn ngày và sở thích dạng enum.

1. Kiểm tra ngân sách, tính timeout từ phần còn lại tới `computeDeadline`. Gửi đúng một request cho lượt model. Giữ nguyên `AssistantMessage` có tool call. Chứng minh bằng HTTP giả rằng SDK không tự chạy thêm vòng hoặc gọi callback lần hai.
2. Kiểm tra toàn bộ phản hồi trước khi gọi tool. Yêu cầu một lệnh trong allowlist, ID hợp lệ và chưa dùng trong hội thoại. Từ chối phản hồi chỉ có text, JSON giả làm tool, kết quả bị cắt, tool lạ, nhiều lệnh hoặc ID thiếu/trùng. Dừng qua bước 4 nếu không thể tiếp tục an toàn.
3. Callback đọc JSON nghiêm ngặt trong giới hạn. Nếu sai đối số hoặc verifier từ chối, chỉ trả mã lỗi an toàn để model chọn hành động kế. Ghép `ToolResponseMessage` đúng ID và tên với assistant message trước đó. Không đưa exception hay dữ liệu nội bộ vào phản hồi. Chỉ gửi tiếp khi còn thời gian và lượt.
4. Submit hợp lệ kết thúc ngay, không cần model viết kết luận. Chỉ khi đó strategy mới trả kết quả thành công cho worker. Cấp mã candidate không tự động submit. Ghi nguyên nhân dừng riêng cho lỗi giao thức, giới hạn lượt, provider và deadline, tránh dùng `null` chung cho mọi lỗi.

**Ví dụ fixture.** Một task `t1` cần 60 phút, cutoff 540, còn chỗ 540–600, không có phiên được bảo vệ. Model có thể chọn chuỗi sau. Java không lập sẵn chuỗi gọi.

| Lượt | Model chọn | Phản hồi |
|---|---|---|
| 1 | `read_demand({})` | `t1` cần 60 phút |
| 2 | `read_capacity({})` | Có chỗ từ phút 540 |
| 3 | `validate_plan` với `t1` từ 510 đến 570 | `CUTOFF`, chưa cấp mã |
| 4 | `validate_plan` với `t1` từ 540 đến 600 | Đạt, cấp mã minh họa `c1` |
| 5 | `submit_plan` với `c1` | Kết thúc với 5 lần gọi model, 5 lần gọi tool, 1 repair và 1 candidate |

Nếu dừng sau lượt 4 vì timeout thì worker có thể cứu `c1`. Nếu dừng sau lượt 3 thì chưa có phương án AI được xác minh. Test thêm một chuỗi khác bỏ qua `read_capacity` và dùng `read_baseline` để chứng minh quyền chọn của model.

### Phát hiện khả năng lặp

Theo [W6.3-05](minor-adr.md), kiểm tra sau mỗi callback chưa kết thúc run, trước khi xin lượt model kế tiếp. Đề xuất cơ chế sau cho SINGLE_AGENT.

- Giữ trong bộ nhớ theo claim tối đa 12 dấu hiệu hành động, gồm tên tool, đối số đã chuẩn hóa và kết quả nghiệp vụ. Bỏ qua ID cuộc gọi, khoảng trắng, thứ tự khóa JSON và mã candidate mới cấp cho cùng một lịch. Chuẩn hóa hàng phân bổ theo alias và khoảng phút. Nếu không đọc được đối số, dùng loại lỗi và dấu vết cục bộ của dữ liệu đã giới hạn kích thước. Không lưu đối số, dấu vết hay lịch sử này vào DB hoặc trace.
- Xem lần đầu nhận thông tin mới, lịch đã thay đổi hoặc phản hồi kiểm tra mới là tiến triển. Cùng một lịch được cấp mã khác không phải tiến triển. Không kết luận lặp chỉ vì dùng lại tên tool hoặc nhận cùng mã lỗi cho hai lịch khác nhau.
- Đề xuất dừng sớm với `POSSIBLE_LOOP` nếu ba hành động liên tiếp giống nhau (`A A A`) hoặc một cặp khác nhau lặp hai lần (`A B A B`) và chu kỳ sau không có tiến triển. Ví dụ đọc nhu cầu và sức chứa xen kẽ hai lần trên cùng snapshot. Một lần đọc lại đơn lẻ vẫn được phép.
- Submit hợp lệ kết thúc ngay. Nếu hết hạn, ưu tiên chốt deadline và bỏ kết quả muộn. Nếu hết 12 bước mà chưa submit và không phát hiện lặp, ghi `STEP_LIMIT`. Các mã này là lý do dừng, không thêm trạng thái SSE. Đóng pool và đi qua bước 4, không tự sinh thêm lượt để hỏi lại model.

## 4. Kết thúc, xuất bản và truy vết

Theo [R3–R7](requirements.md) và [E3, E7–E10](evidence.md), dùng lại `PlanningWorker.compute/decide`. Lúc hết 55 giây, đóng pool, hủy Future và bỏ kết quả tới muộn. Không khởi động thêm model hoặc tool. Chỉ xử lý kết thúc trong thời gian còn lại. Phân biệt lỗi provider với policy không thể thực thi. Giữ hành vi shutdown, watchdog và mất claim của worker.

| Điều kiện khi yêu cầu SINGLE_AGENT | Lifecycle / outcome | Chiến lược và nguồn bản nháp |
|---|---|---|
| Model submit đúng mã trước hạn | SUCCEEDED / SUCCESS | SINGLE_AGENT / AI, dùng đúng mã được chọn |
| Lỗi hoặc hết ngân sách trước submit, còn candidate đã xác minh | SUCCEEDED / PARTIAL | SINGLE_AGENT / AI, so vector BR-PLAN-006 rồi ưu tiên đăng ký trước khi hòa |
| Không có candidate AI, W5 fallback hợp lệ trong hạn | SUCCEEDED / FALLBACK | DETERMINISTIC / RULE_BASED |
| Snapshot, base active hoặc draft thay đổi, hoặc live verifier từ chối | STALE / STALE | Không có draft mới, không thử vượt kiểm tra bằng fallback |
| Fallback không hợp lệ, policy không khả dụng hoặc hết hạn thực thi | FAILED / FAILED | Không có draft mới, giữ nguyên terminal nếu đã mất claim |

Ba dòng đầu chỉ thành công nếu còn claim và qua toàn bộ kiểm tra publish. Giữ owner lock, inputVersion, base active, latest draft, kiểm tra lại lịch hiện hành, flush, CAS và chốt hạn trước commit. Không ghi đè terminal, không thay ACTIVE. Giữ điều kiện Apply, bao gồm chặn Apply lịch rỗng thông thường và ngoại lệ archive đã xác nhận theo [W6-06](../../dev-note/W6-generation/minor-adr.md).

- Ghi requested strategy ở policy, actual strategy đã thực thi nếu biết, outcome, lý do dừng, usage và provenance khi có draft trong receipt. Lấy prompt version/hash cho AI từ policy của claim tại `storeDraft`. RULE_BASED tiếp tục bỏ metadata model/prompt. Giữ overload archive và lịch sử.
- Mở allowlist trace cho `SINGLE_AGENT`, vai trò, `tool_call`, chỉ số bước, số lượt còn lại, lý do dừng do ngân sách hoặc lặp, tên tool cố định, thứ tự, thời lượng, trạng thái và mã lỗi an toàn. Không ghi raw ID do model đưa, arguments, output, prompt, hội thoại, suy luận hay thông báo lỗi gốc. Không đếm lệnh bị chặn thành callback. Usage token thiếu thì ghi thiếu và đánh dấu không đầy đủ. Gắn trace với cùng correlation, giữ terminal sau commit và cách ly lỗi ghi log. Giữ cấu hình retention hiện hành theo [D-13](../../../approved-application-docs/system-design/decisions/D-13-data-privacy-lifecycle.md).

## 5. Mở Generate và bàn giao

Theo [E1, E10](evidence.md), giữ replay và conflict theo owner trước khi kiểm tra strategy. Trong bốn strategy, chỉ `MULTI_AGENT` tiếp tục trả `STRATEGY_UNAVAILABLE` trước enqueue. Không đổi contract FE/SSE. Kiểm tra [AC và test](acceptance-criteria.md) trên source cuối, báo cáo riêng provider chưa xác minh. Khi cần ngừng nhận run agent, đặt mặc định về `WORKFLOW`, giữ policy của run đã nhận. Dừng ở W6.3.
