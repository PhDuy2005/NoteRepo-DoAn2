# Detail Design

[Chỉ mục W6.4](../W6.4-multi-agent.md) · [Yêu cầu](requirements.md) · [Nguồn code](evidence.md) · [Quyết định](minor-adr.md)

## 1. Accept và chạy strategy

Thêm implementation `PlanningStrategy` cho `MULTI_AGENT`. Nối nhận diện native policy với route/provider/model, prompt từng role, schema tool, rules, budget và deadline trong `policy_json`. Dùng phần policy Multi-Agent có phiên bản, đọc được JSON lịch sử V9/V10 và giữ cách so khớp của ba strategy cũ. Dự kiến dùng cột JSON hiện tại, xác nhận qua round trip và kiểm thử upgrade. Claim dùng policy đã đóng băng. Nếu policy thiếu, sai phiên bản hoặc cấu hình native không khả dụng, dùng `POLICY_UNAVAILABLE` hiện hành trước lượt model đầu. Chỉ mở enqueue Multi-Agent qua cấu hình khi strategy, policy và worker đã nối đầy đủ. Giữ thứ tự replay trước kiểm tra availability cho run mới. [R1](requirements.md) · [E1–E2](evidence.md)

## 2. Quyền và giao thức từng vai trò

Giữ mẫu native loop của W6.3 cho kiểm tra envelope, ghép call/result đúng ID, phản hồi lỗi có mã và giới hạn kích thước. Tách logic chung ở mức cần dùng. Mỗi history thuộc đúng role và invocation, tách system instructions khỏi dữ liệu. Một lượt native có tối đa một tool được phép. Dùng lệnh batch điều phối typed của Supervisor để yêu cầu hai việc độc lập trong cùng một tool call. Kiểm tra đầy đủ batch trước khi giao việc. [R2, R4](requirements.md) · [E3–E5](evidence.md)

| Vai trò | Dữ liệu và quyền dự kiến |
|---|---|
| Supervisor | Đọc số liệu snapshot và tóm tắt candidate đã xác minh. Gọi `delegate` cho một Planner, một Critic hoặc cặp Planner/Critic độc lập. Dùng `submit_plan(candidateRef)` để chọn ID của run. Payload delegation/submit dùng role, action, ref và mã hướng dẫn allowlist. |
| Planner | Đọc demand, capacity, free slots và baseline theo alias. Khi sửa, nhận bản đã xác minh theo candidate ref hoặc tập lỗi theo attempt ref của cùng run, kể cả khi lần đầu chưa có candidate hợp lệ. Gọi `validate_plan(allocations)` với một bản đề xuất cho invocation. Java dựng protected sessions, kiểm tra bản ghép hoàn chỉnh rồi trả ID hoặc mã vi phạm. |
| Critic | Nhận snapshot thu gọn và tóm tắt bản đã xác minh trong input của invocation. Trả góp ý có cấu trúc qua tool riêng, dùng ref và mã quan sát hữu hạn. Supervisor có thể dùng góp ý để chọn hoặc giao Planner sửa. Java giữ quyết định hard rules và factual explanations. |

DTO kiểm tra kiểu, trường thừa, alias, candidate thuộc run, số phần tử, byte/token cap và semantic invariants. Giữ policy baseline bằng số liệu W5. Tool facts chỉ đọc snapshot. Delegation, đăng ký candidate và submit chỉ tác động state tạm của run. Cấm DB/network/write/Apply cho model và cấm subagent tự delegate. [D-13, D-16](../../../approved-application-docs/system-design/08-decision-register.md)

**Ví dụ tuần tự.** Supervisor giao Planner sinh C1. Java xác nhận C1. Supervisor có thể chọn C1 hoặc giao Critic nhận xét, sau đó giao Planner sửa và chọn C1 hay C2.

**Ví dụ song song.** C1 đã hợp lệ. Một lệnh của Supervisor giao Planner sửa C1 và Critic đánh giá C1 đồng thời. Cả hai đọc cùng bản C1 bất biến. Critic có thể hoàn tất trước hoặc sau Planner. Supervisor nhận hai kết quả theo role, rồi chọn từ các ID đã được xác minh. Ca kiểm thử phải chứng minh chính hai request provider đang thực thi có thời gian chồng nhau. [T2–T3](test-plan-report.md#test-plan)

## 3. Budget và thực thi đồng thời

Mở khoản hạn mức Multi-Agent từ policy vào Budget Planner hiện có. Các lượt model của Supervisor, Planner, Critic dùng chung một bộ đếm. Budget Planner cấp lượt tool theo invocation và turn, kể cả khi hai nhánh hoàn tất đảo thứ tự. Trần một initial và tối đa ba repair áp dụng toàn run. Đề xuất tính lượt sinh/sửa khi nhận giao việc Planner, kể cả khi lần đó không sinh được lịch hợp lệ. Giao việc bị từ chối trước khi giữ chỗ không tiêu lượt sinh/sửa. Chi tiết số lượt và quy tắc sử dụng slot nằm ở [ADR 02–03](minor-adr.md). [R3](requirements.md) · [E4, E6](evidence.md)

Dùng executor subagent giới hạn chung theo tiến trình, tách khỏi compute executor của worker. Kiểm tra atomic hạn mức run, child slot, app slot và tình trạng đóng trước khi giao việc. Với batch song song, mở quyền gọi model sau khi executor nhận cả hai task. Nếu một task bị từ chối, hủy cả batch để Supervisor có thể quyết định lại khi còn ngân sách. Ghi nhận delegation được cấp và đo model call thực sự bắt đầu riêng, với giới hạn request tại transport. Giải phóng slot đúng một lần khi client call/invocation đã thoát hoặc task bị hủy trước khi chạy. Khi đang hủy một call chưa thoát, slot vẫn được tính. Executor từ chối hoặc shutdown phải hoàn lại các slot tương ứng và chặn callback đến muộn. [D-08, D-15](../../../approved-application-docs/system-design/08-decision-register.md) · [T4–T6](test-plan-report.md#test-plan)

Compute deadline cắt model, tool, delegation, candidate registration và submit. Truyền thời gian còn lại từ `acceptedAt` đến transport, hủy future/transport khi hết hạn và bỏ kết quả từ invocation đã hủy. Đóng pool trước finalization, không đợi provider xác nhận hủy trong phần thời gian xử lý DB. Execution deadline và guard hiện có quyết định run còn được publish hay không. [R3, R6](requirements.md) · [E6–E8](evidence.md)

## 4. Chọn candidate và hoàn tất run

Lưu candidate theo run/claim, ID mờ được cấp sau verify, không sửa nội dung tại chỗ. Đồng bộ đăng ký, đóng pool và chấp nhận submit. Verifier từ chối một lần đề xuất thì Supervisor có thể giao sửa trong budget. Slot bận hoặc tool args sai có thể trả lỗi để Supervisor đưa ra quyết định khác. Lỗi điều phối phải đi qua rescue, gồm trường hợp Critic đã chạy rồi lỗi. Supervisor chỉ submit sau khi các việc đã giao kết thúc. Submit thành công ghi lại đúng candidate và trạng thái hoàn tất trước cutoff để Future hoàn tất muộn do I/O trace không làm đổi kết quả. Khi đã đánh dấu cần rescue, submit không thể chuyển lại thành `SUCCESS`. [R4–R5](requirements.md) · [E6–E7](evidence.md)

| Trạng thái khi kết thúc compute | Xử lý trong worker |
|---|---|
| Submit hợp lệ trước cutoff, orchestration hoàn tất | Publish draft `SUCCESS`, actual `MULTI_AGENT`. Critic tùy chọn có thể được bỏ qua. |
| Hết hạn/ngân sách hoặc lỗi điều phối, pool có candidate hợp lệ | Chọn bản tốt nhất theo ưu tiên BR-PLAN-006 và cách phá hòa đã version hóa. Publish `PARTIAL`, actual `MULTI_AGENT`. |
| Pool rỗng | Mở guard fallback cho Multi-Agent. Nếu W5 hợp lệ và còn hạn, publish `FALLBACK`, actual `DETERMINISTIC`. Nếu không có lịch hợp lệ hoặc hết execution budget, `FAILED`. |
| Input đã đổi hoặc claim mất hiệu lực | Dùng guard live/CAS hiện có để chặn publish. Input thay đổi đi theo `STALE`. Giữ terminal receipt đã chốt nếu claim không còn hiệu lực. |

Publish và Apply giữ hai bước revalidation, owner isolation và idempotency hiện có. Giới hạn MySQL commit acknowledgement và expiry trace của [W6.2-CLOSE-01](../../dev-note/W6-generation.md#w62-final-closure--owner-decision) vẫn áp dụng.

## 5. Bằng chứng quan sát và thứ tự giao việc

Lưu requested/actual strategy, provenance, outcome, termination, model/tool/delegation/repair counts và usage theo receipt hiện hành. Dùng JSONL có allowlist cho role, mã invocation/parent mờ theo run, trạng thái, khoảng thời gian transport và lý do cancel/deny đã chuẩn hóa. Đếm overlap từ khoảng thời gian request thật, có nguồn thời gian đơn điệu trong tiến trình. Usage thiếu giữ trạng thái chưa đủ. Giữ trace tùy chọn theo cấu hình hiện có, loại raw prompt/response, chain-of-thought, lịch chi tiết, PII và secrets. [R6–R7](requirements.md) · [E9](evidence.md)

1. Nối policy, Budget Planner và role/tool contract, kèm kiểm thử tương thích ba strategy.
2. Nối Supervisor, child executor, verifier/pool và worker finalization. Kiểm thử race và saturation trước khi mở cấu hình Multi-Agent.
3. Nối metadata/trace, chạy integration, API/SSE, smoke Planner và các canary khả dụng. Ghi lệnh, artifact và kết quả vào dev-note W6 khi có kết quả triển khai. Chuyển bằng chứng cho W6.5.
