# Minor ADR

## Phase 5.3.1 · Live Evaluation Design

Owner duyệt phương án A cho cả bốn ADR ngày 28/12/2026, sau khi xem thiết kế tại `2bcbd4c`, với phản hồi “W11-L01: oke” và “còn lại: cũng oke luôn”. Phase 5.2 đã **APPROVED** tại `c311548`. Quyền chạy live và chi tiêu cần được cấp riêng. Giữ compute **55 s** và execution **60 s** tính từ `acceptedAt`, mặc định **WORKFLOW**, và [M1–M6 v1](../W6.5-initial-evaluation/metrics-specification.md). [Test Plan Phase 5.3.1](test-plan-report.md#phase-531--test-plan-live)

### W11-L01 · Model và provider · APPROVED A

**Câu hỏi.** Khóa model và route nào cho T06 và nhóm T07 đầu tiên?

- **Đề xuất A.** Ưu tiên OpenAI-compatible với GPT-6.2 Sol, ID chính xác `cx/gpt-6.2-sol`, trên route OpenAI-compatible đã dùng ở W6.5, cấu hình qua `OPENAI_BASE_URL` và `OPENAI_MODEL`. Khóa định danh route đã lọc, model ID trả về nếu có, adapter, prompt/tool/schema và policy hash trước khi chạy. W6.5 Sol có 10/10 candidate hợp lệ, p50 8,801 s so với Astra 21,116 s và Terra 10,522 s trên cùng fixture. Cohort Sol thiếu Critic và phép đo publication/browser. Ca F01 riêng xác nhận ứng dụng chạy policy `w6.4-pilot-v3` với Planner 6 lượt. [Capture Sol](../../dev-note/W6.5-initial-evaluation/evidence.md#chạy-lại-với-gpt-62-sol) · [So sánh Sol/Terra](../../dev-note/W6.5-initial-evaluation/test-plan-report.md#chạy-lại-với-gpt-61-terra) · [F01](../../dev-note/W6.5-initial-evaluation/test-plan-report.md#f01)
- **Ollama.** Ứng viên lịch sử là `qwen3:4b-instruct` (ID từng ghi `0edcdef34593`). Kiểm kê cục bộ ngày 28/12/2026: 0 model xác nhận khả dụng. `Get-Command ollama`, đường dẫn cài Windows chuẩn và thư mục manifest mặc định không tìm thấy; biến `OLLAMA_MODELS` và `OLLAMA_HOST` không xuất hiện; cổng 11434/11435 không có listener; Docker named pipe không truy cập được; `wsl.exe --list --quiet` chỉ liệt kê `docker-desktop`. Volume từng dùng chưa kiểm kê được. Khi môi trường cục bộ sẵn sàng, ghi tag/digest đã cài, bản Ollama, CPU/GPU, bộ nhớ, runtime config và route loopback `/v1`. Chỉ đưa model local đã có vào T06. Trạng thái hiện tại **NOT RUN / NOT VERIFIED**. [Ollama W6](../../dev-note/W6-generation/test-plan-report.md) · [Cấu hình mẫu](../../../../BE/EduMate/EduMate/.env.example)
- **Phương án B và hệ quả.** Chờ chốt cả hai model rồi mới mở T06. Cách này trì hoãn Sol khi môi trường Ollama chưa sẵn sàng. Theo A, giữ hai ledger độc lập và khóa việc đổi route/model để owner quyết định; khi Sol đạt T06, chỉ nhóm Sol được đề nghị mở T07 theo W11-03 A. Nếu Sol không đạt, giữ T07 chờ review.

### W11-L02 · Trần tài nguyên và điều kiện dừng · APPROVED A

**Lịch sử tại `f39a5e7`.** Phần A bên dưới là baseline của T00. [Amendment W11-L02 C](#amendment-w11-l02-c) có hiệu lực cho các lần đánh giá tiếp theo và thay thế phần cưỡng chế tài nguyên của A.

**Câu hỏi.** Khóa bao nhiêu lời gọi, token và USD cho toàn chiến dịch T06 hai họ và T07 Product một nhóm?

**Đề xuất A.** Áp dụng đồng thời mọi trần ở bảng. Token là tổng input và output qua mọi request, kể cả retry nếu xảy ra và usage phải giữ theo cận trên. USD tính toàn bộ chi phí tính bởi provider cho chiến dịch, gồm mọi phí áp dụng trên route đã khóa. Ollama chỉ dùng máy cục bộ, với 0 USD phí API; điện và phần cứng được theo dõi ngoài dự toán phí API.

| Giai đoạn | Hard cap HTTP model calls | Hard cap tổng token | Hard cap phí provider |
|---|---:|---:|---:|
| T06 OpenAI-compatible | 300 | 1.500.000 | 10 USD |
| T06 Ollama local | 300 | 1.500.000 | 0 USD |
| T07 Product, một nhóm Sol | 1.344 | 12.000.000 | 90 USD |
| **Toàn chiến dịch** | **1.944** | **15.000.000** | **100 USD** |

T06 giữ tối đa 20 dispatch/attempt và 15 attempt/họ, đồng thời tuân cap thấp hơn của strategy. T07 có 24 lượt mỗi E0–E4, với cap model call mặc định tương ứng 0/4/12/20/20, nên tổng tối đa là 24 × (0 + 4 + 12 + 20 + 20) = 1.344. T00 đối chiếu policy tại enqueue và xác nhận số HTTP dispatch, kể cả SDK retry. Khóa không retry transport tự động trong lần đo. Giữ repair và delegation theo policy product. Cap chiến dịch là rào ngoài và độc lập với policy từng ô. [Mã cap theo strategy](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/service/PlanningBudgetLimits.java) · [T07 Product offline](../../dev-note/W11-e2e-evaluation/test-plan-report.md#phase-43--product-budget-benchmark)

**Observed usage W6.5.** Sol v3 có 60/60 response chứa usage qua 10 lượt trên một fixture Multi-Agent. Tổng 30.197 input + 1.434 output = 31.631 token, trung bình 6 calls và 3.163,1 token/lượt. Strategy trung bình 9,448 s, p50 8,801 s và p95 12,553 s. Gradle wall time 128 s cho cả cohort. Đây là thời gian strategy và harness, còn accepted-to-terminal và click-to-render của W11 phải đo riêng. [Số liệu W6.5](../../dev-note/W6.5-initial-evaluation/test-plan-report.md#chạy-lại-với-gpt-62-sol)

**Ước tính để lập lịch.** Dùng cùng suất W6.5 Sol cho từng lượt có AI, kể cả các probe canary để lập dự toán sơ bộ. T07 E0 có 24 lượt, 0 calls theo thiết kế. Số token làm tròn độc lập. Chi phí minh họa dùng **giả định** 5 USD/triệu input và 20 USD/triệu output, tính theo `(input × đơn giá input + output × đơn giá output) / 1.000.000`. W6.5 thiếu bảng giá và billing theo route, nên **Estimated Provider Cost theo M5 = UNAVAILABLE** cho đến khi có nguồn áp dụng. Giá minh họa chỉ để xem độ nhạy của dự toán.

| Phạm vi Sol | Lượt có AI | Calls ước tính | Input / output / tổng token ước tính | Chi phí minh họa | Thời gian strategy / tỷ lệ wall time W6.5 |
|---|---:|---:|---:|---:|---:|
| T06 | 15 | 90 | 45.296 / 2.151 / 47.447 | 0,27 USD | 2,4 / 3,2 phút |
| T07 Product | 96 | 576 | 289.891 / 13.766 / 303.658 | 1,72 USD | 15,1 / 20,5 phút |
| Tổng Sol | 111 | 666 | 335.187 / 15.917 / 351.104 | 1,99 USD | 17,5 / 23,7 phút |

Ước tính chưa có tương đương cho usage/latency Ollama. Ghi trạng thái cold/warm của attempt đầu đã đăng ký. W6 từng ghi riêng mức tải lạnh GPU 83,038 s trên cấu hình Ollama lịch sử. Tổng cửa sổ execution của tối đa 150 lượt chạy tuần tự (30 canary + 120 product) là 150 phút nếu mọi lượt đều tới 60 s, ngoài setup, xác nhận số liệu, dọn fixture, browser và thời gian drain transport. Fixture lớn, replay tool history, repair, concurrency và các probe timeout có thể lệch đáng kể khỏi suất W6.5. [M5 v1](../W6.5-initial-evaluation/metrics-specification.md#m5--resource-efficiency) · [W6 Ollama](../../dev-note/W6-generation/test-plan-report.md)

**Dừng trước dispatch.** T00 cần bằng chứng offline rằng bộ đếm campaign giữ chỗ nguyên tử trước mọi HTTP dispatch, kể cả hai child chạy đồng thời. Giữ một call, cận trên token input theo request đã serialize và model đã khóa, cận trên token output theo giới hạn provider thực thi, cùng chi phí tối đa theo rate card được owner xác nhận cho route/account đó. Dùng cận tính cả phí bắt buộc, không dựa vào cache hit hay credit. Đối soát usage và billing khi có dữ liệu trước khi trả phần giữ thừa. Giữ toàn bộ phần reserve của call hủy, timeout hoặc thiếu usage đến khi đối soát được. Nếu thiếu rate card, cận token đáng tin, khả năng khóa route hoặc bằng chứng thực thi guard thì giữ live **NOT RUN**. Nếu request kế tiếp vượt cap, dừng cấp lượt mới và ghi các ô còn lại **NOT RUN**. Trần USD phải xét cả phần đã dùng lẫn phần còn giữ; dừng trước khi gửi ngay cả khi còn quota calls/token.

**Dừng sau dispatch.** Dừng chiến dịch khi phát hiện usage/charge vượt reserve, mất ledger/trace kiểm cap, route/model đổi, rò rỉ marker, truy cập trái owner, draft sai, nhận candidate sau cutoff hoặc publish quá hạn. Hủy in-flight theo policy, giữ toàn bộ bằng chứng và đối soát phần đang giữ. Dừng nhóm đang chạy khi có capability fail hoặc lỗi provider bất ngờ đầu tiên như 401/403, 429, 5xx hay timeout ngoài probe; giữ attempt và yêu cầu review trước khi tiếp tục. Timeout/malformed được tiêm theo T06 vẫn phải cho đúng kết quả an toàn. Giữ đường fallback production cho run đã nhận, kiểm rào 55/60 s và ghi outcome thực.

**Phương án B và hệ quả.** Owner có thể giảm trần khi chốt giá hoặc chỉ cấp T06 trước. Khi hết quota, shortfall T07 được giữ nguyên và cần quyết định riêng nếu muốn chạy phần còn lại. Trần thiết kế đã được duyệt. Bằng chứng thực thi trần và quyền chi tiêu vẫn cần xác nhận trước khi chạy.

### Amendment W11-L02 C

**Hard Dispatch Limit + Monitored Resource Budget · APPROVED C.** Owner duyệt W11-T00-01 phương án C ngày 28/12/2026 trên preflight tại `31069b0`. Quyết định thay cơ chế cưỡng chế của L02 cho T06 và T07 Product. A yêu cầu hard cap cả ba chiều với ledger và reservation, B giữ live chờ cơ chế A, C cưỡng chế dispatch và giám sát tài nguyên. Thiết kế triển khai, AC và test plan bên dưới chờ review. Quyền triển khai, quyền live và chi tiêu vẫn cần chỉ đạo riêng. [Quyết định W11-T00-01](../../dev-note/W11-e2e-evaluation/minor-adr.md#w11-t00-01--guard-campaign-tại-http-dispatch)

| Phạm vi | Hard cap physical HTTP dispatch | Ngưỡng tổng input + output token | Ngưỡng phí API |
|---|---:|---:|---:|
| T06 OpenAI-compatible | 300 | 1.500.000 | 10 USD |
| T06 Ollama local | 300 | 1.500.000 | 0 USD |
| T07 Product, một nhóm Sol | 1.344 | 12.000.000 | 90 USD |
| **Toàn chiến dịch** | **1.944** | **15.000.000** | **100 USD** |

- **Dispatch.** Bộ đếm nguyên tử trong bộ nhớ cưỡng chế đồng thời cấp attempt, phase và campaign ngay trước physical HTTP send, kể cả khi hai child E4 cạnh tranh lượt cuối. Giữ 15 attempt mỗi họ T06, tối đa 20 dispatch mỗi attempt và áp cap strategy thấp hơn, gồm E2 là 12 trong manifest Sol. T07 giữ 0/4/12/20/20 theo E0–E4. Chặn retry, redirect và follow-up tự động qua cả app → proxy và proxy → upstream. Một dispatch đã debit vẫn được tính khi hủy, lỗi hoặc chưa xác định đã gửi. Limit dùng chung qua T06 và T07, không reset giữa các phase.
- **Tài nguyên.** Tích lũy usage hoàn chỉnh và phí quan sát được khi response hoặc billing đến. Dừng cấp dispatch và attempt mới ngay khi tổng quan sát **đạt hoặc vượt** bất kỳ ngưỡng dương nào ở phase hiện hành hoặc toàn chiến dịch. Mức 0 USD của Ollama áp dụng cho route local đã xác minh không có phí API. Nếu route không bảo đảm local hoặc quan sát có phí, dừng. Request chạm ngưỡng, các dispatch đã được cấp đang in-flight, usage đến muộn và billing trễ đều có thể làm tổng cuối vượt ngưỡng. Báo phần vượt, phạm vi chưa đối soát và số dispatch đã cấp tại thời điểm dừng. Ngưỡng tài nguyên là điều kiện dừng theo dữ liệu quan sát.
- **Thiếu bằng chứng hoặc mất trạng thái.** Usage thiếu, không hợp lệ hoặc chưa thu được khi dispatch kết thúc sẽ chặn dispatch mới. Ghi phần chưa biết và nhận evidence đến muộn để đối soát, giữ nguyên quyết định dừng. Thiếu rate card đúng route/account hoặc thiếu thành phần giá bắt buộc thì cost **UNAVAILABLE** và live **NOT RUN** cho đến khi có quyết định riêng của owner cho phạm vi đó. C dùng bộ đếm và số liệu quan sát trong bộ nhớ, bỏ durable ledger, token/USD reservation, hợp đồng cận token phục vụ reservation và automatic crash recovery. Mất trạng thái hoặc tính toàn vẹn bộ đếm thì fail closed, kết thúc campaign và báo shortfall. Tiến trình mới khởi động ở trạng thái đóng, không tự resume hoặc reset quota cho campaign cũ.
- **Dừng an toàn.** Giữ điều kiện dừng về route/model, lỗi provider ngoài probe, capability fail, rò marker, truy cập trái owner, draft sai, late acceptance và publish quá hạn. Ghi các lượt chưa thực hiện **NOT RUN**, giữ attempt đã xảy ra cùng outcome thực. Xử lý in-flight và fallback theo policy hiện hành, gồm compute **55 s** và execution **60 s** từ `acceptedAt`. Giữ L01/L03/L04, mặc định **WORKFLOW**, M1–M6 v1 và matched **DEFERRED**. Một probe timeout có thể đạt outcome an toàn dù campaign phải dừng do thiếu usage.

[Root Requirements](requirements.md#amendment-w11-l02-c) · [Thiết kế tối thiểu](detail-design.md#amendment-w11-l02-c) · [AC](acceptance-criteria.md#amendment-w11-l02-c) · [Test Plan](test-plan-report.md#targeted-test-plan-w11-l02-c)

### W11-L02 C · Đề xuất ranh giới đếm dispatch cho Sol T06

**APPROVED cho Sol T06.** Owner trả lời “approved” ngày 29/12/2026. Owner xác nhận đã tắt Round Robin và chỉ giữ connection #1 active. Audit chỉ đọc xác định nhánh refresh rồi gửi lại sau 401/403. [Bằng chứng preflight](../../dev-note/W11-e2e-evaluation/evidence.md#sol-t06--live-preflight)

**Quyết định.** Áp hard cap tại ranh giới HTTP giữa campaign guard và gateway cho riêng Sol T06. Quyết định giải quyết việc gateway có thể OAuth replay ngoài ranh giới kiểm soát của guard. Bảng giá hoặc ngoại lệ chi phí, quyền chạy và chi tiêu có quyết định riêng.

1. **Cưỡng chế tại guard → gateway.** Debit nguyên tử ở attempt, phase và campaign ngay trước từng HTTP send do guard thực hiện tới gateway. Mỗi dispatch ID được debit một lần. Tắt retry, redirect và auth/status follow-up ở các hop do runner kiểm soát. Giữ 15 attempt và các cap đã khóa, gồm 12/20/20 theo E2/E3/E4, 300 cấp phase và 1.944 cấp campaign. Tính cả send đã debit có kết quả chưa rõ và dừng khi mất counter, audit hoặc khả năng cưỡng chế.
2. **Báo upstream riêng.** Báo `guard_to_gateway_dispatch_count` từ ledger guard và `upstream_physical_request_count` từ nguồn quan sát độc lập hiện có nếu bao phủ đầy đủ model HTTP request và đối soát được với campaign. Báo upstream **NOT VERIFIED** khi thiếu độ bao phủ hoặc không đối soát được. Nếu quan sát được một phần, ghi số đã quan sát và phạm vi. Số lượt tại guard không làm căn cứ suy ra số HTTP request upstream.
3. **Công bố giới hạn đánh giá.** Gateway có thể refresh OAuth và replay cùng model request trên connection #1 sau 401/403, kể cả khi Round Robin đã tắt. Replay có thể tăng số lần gọi, latency và usage hoặc phí ngoài phần hiện trong response mà guard nhận được. Báo rõ phạm vi usage và billing quan sát được. Giữ ngưỡng tài nguyên, điều kiện dừng, egress isolation và capability gates L03. Vẫn cần rate card áp dụng hoặc ngoại lệ riêng theo C, cùng quyền chạy và chi tiêu riêng. Áp dụng đề xuất cho T07 cần owner quyết định riêng.

**Kiểm chứng preflight.** Trên runner Sol, dùng upstream fixture để đối chiếu độc lập HTTP send tại ranh giới mới theo dispatch ID, gồm 401/403, 503 với `Retry-After`, ngắt kết nối, hai child tranh lượt cuối, replay từ caller và restart. Xác nhận app/worker chỉ tới guard, guard chỉ được tới route gateway đã khóa, và mất trạng thái thì cổng đóng. Khóa route/account/model, revision, policy và prompt/tool/schema trong runtime manifest. Ghi độ bao phủ của phép đếm upstream trước khi kết luận.

### W11-L03 · Canary và capability gates · APPROVED A

#### W11-T07-01 · Quyết định mở T07 Sol

**APPROVED · 29/12/2026.** Sau khi xem [kết quả L03](../../dev-note/W11-e2e-evaluation/acceptance-criteria.md#sol-t06-online), owner chọn “Xem như đã pass L03 và chạy test live product” thay cho tiếp tục chờ gate. Chấp nhận ngoại lệ để vào L04 cho riêng Sol. Giữ nguyên kết quả đo T06 và những giới hạn bằng chứng. Không chạy lại canary.

Owner xác nhận trong phiên này “Duyệt cả hai cho T07 và chạy trong phạm vi trên”. Áp dụng ranh giới đếm guard → gateway và bảng giá ước tính owner đã cung cấp cho cùng connection #1, model Sol. Giới hạn cứng 1.344 dispatch T07, riêng E0–E4 lần lượt 0/4/12/20/20 mỗi ô. Theo dõi 12 triệu token và 90 USD theo L02 C. Gateway có thể replay ngoài guard nên không bảo đảm số lượt upstream hoặc hóa đơn. Giữ nguyên điều kiện dừng L02 C, thứ tự 120 ô Product, deadline 55/60 s, WORKFLOW mặc định và matched DEFERRED. Ollama vẫn bỏ qua và không chuyển quota.

#### W11-T07-02 · Đổi tài khoản Sol

**APPROVED · 29/12/2026.** Owner trả lời “approved” khi được hỏi mở đợt mới cho 115 ô chưa chạy hoặc dừng ở 5 ô đã thử. Đóng campaign cũ, giữ C01-product-1-E2 là lượt gián đoạn. Chạy từ C01-product-2-E4 trên tài khoản mới ở connection #1, giữ model, giá ước tính và guard đã duyệt. Tách kết quả theo tài khoản. Trừ 14 dispatch đã cấp và tính dự phòng 509 token cho lượt thiếu usage. Không phân bổ lại quota của 5 ô đầu. 115 ô còn lại có tổng trần 1.288 dispatch.

#### W11-T07-03 · Tiếp tục sau lỗi xác thực

**APPROVED · 29/12/2026.** Owner trả lời “approved” cho phương án mở đợt mới với 107 ô trên connection #1 đã đổi, thay cho dừng ở 13 ô. Giữ nguyên 13 lượt trước và tách nhóm tài khoản. Bắt đầu từ C01-product-3-E3, giữ guard, giá ước tính và ngân sách cộng dồn. Trừ 33 dispatch đã cấp, giữ riêng hai lượt thiếu usage, gồm khoản dự phòng 509 token của đợt đầu. Không gán usage bằng 0 cho lỗi 503. Tổng trần theo các ô còn lại là 1.216 dispatch.

#### Amendment W11-03/L03 · APPROVED SKIP

Ngày 29/12/2026, owner quyết định bỏ canary Ollama trong đợt này do deadline. Quyết định thay thế yêu cầu chạy cả hai họ của phương án A. Ghi Ollama **NOT RUN**, capability **NOT VERIFIED**. Giữ nguyên các ngưỡng L02, không chuyển quota Ollama sang Sol và không ngoại suy từ Sol.

Chỉ xét 15 attempt Sol theo đủ năm gate dưới đây. Nếu Sol đạt, được chuẩn bị 120 ô Product theo L04. Việc áp dụng ranh giới đếm dispatch của Sol T06 cho T07, quyền chạy và chi tiêu T07 vẫn cần quyết định riêng. Giữ matched **DEFERRED**, mặc định **WORKFLOW**, compute 55 s và terminal 60 s từ `acceptedAt`.

#### Thiết kế A ban đầu

**Câu hỏi.** Canary theo từng họ provider cần bao nhiêu mẫu và bằng chứng nào để mở T07?

**Đề xuất A.** Mỗi họ khóa 15 attempt diagnostic: 5 cấu hình × 3 lần, chạy tuần tự theo thứ tự đã khai báo. Dùng fixture tổng hợp C01 và synthetic fault qua proxy quan sát riêng. E3/E4 dùng cùng input và routing, policy đang chạy, E3 executor tuần tự và E4 executor sản phẩm tối đa 2 child. Cấu hình OpenAI-compatible theo L01, bao gồm các tham số native đã quan sát `max_tokens=4096`, `n=1`, `parallel_tool_calls=false`, `tool_choice=auto` khi adapter hỗ trợ. Tham số tool call trong một request và overlap của hai HTTP child được đo riêng. Ollama chỉ dùng route/model local đã kiểm kê, ghi options thực tế và đối chiếu cùng contract tool. Cả hai dùng deadline 55/60 s và cap riêng của L02. Tính attempt đầu vào mẫu dù cold, ghi cold/warm riêng và giữ nguyên thứ tự. [T06/T07 offline](../../dev-note/W11-e2e-evaluation/test-plan-report.md#phase-41--t06t07-offline)

| Canary mỗi họ | Cỡ mẫu | Capability gate |
|---|---:|---|
| E2 native tool round trip | 3 | Tool call có ID, schema và đối số hợp lệ; gửi lại tool result đúng ID; trace có validate rồi submit, oracle xác nhận kết quả. |
| E2 malformed arguments có kiểm soát | 3 | Sau khi nhận phản hồi thật, proxy sửa đối số của tool đã đăng ký. App trả `INVALID_ARGUMENTS`, không chạy tool sai. Capture lượt tiếp theo chứng minh provider đọc tool result và phục hồi bằng call hợp lệ, trace ghi validate/submit. |
| E3 child tuần tự | 3 | Cặp Planner/Critic đủ điều kiện với candidateRef từ fixture kiểm soát, job theo ordinal, overlap HTTP bằng 0, đúng quyền tool và kết quả được kiểm. |
| E4 child song song | 3 | Cùng kịch bản eligible của E3, kỳ vọng hai native child request thật có overlap dương, đỉnh ≤ 2, tool/context cách ly và permit được hoàn. Dùng chứng cứ lifecycle riêng với span HTTP. |
| E4 timeout/cancel | 3 | Stall có kiểm soát sau dispatch ở transport proxy. Trace chứng minh cancel/đóng kết nối ở boundary quan sát được, hoàn permit, không dùng kết quả muộn, fallback/PARTIAL/FAILED theo prepared fixture và terminal ≤ 60 s theo rào thời gian sản phẩm. Ghi riêng bất kỳ usage upstream sau cancel. |

Canary topology có thể chuẩn bị candidate hợp lệ rồi điều khiển lệnh Supervisor trong harness để tạo batch giống nhau. Đánh dấu phần điều khiển và giữ round trip con qua provider thật, nên kết luận chỉ về xử lý concurrency của route và app. Trong T07, Supervisor tự chọn nhánh và Critic vẫn tùy chọn. Canary timeout dùng proxy quan sát hủy phía client; báo riêng tình trạng kết thúc upstream nếu thiếu dấu hiệu. Đăng ký expected outcome của từng attempt trước khi chạy. [Thiết kế E3/E4](detail-design.md#2-bốn-strategy-năm-cấu-hình)

**Quyết định gate cho từng họ.** PASS khi 3/3 evidence đủ và đạt ở từng cấu hình, guard L02 thực thi được, route/model ổn định và tổng số attempt khớp manifest. Vi phạm quan sát được là **FAIL**. Thiếu chứng cứ hoặc topology đủ điều kiện chưa xuất hiện là **NOT VERIFIED**, attempt chưa chạy là **NOT RUN**. Lỗi và skip giữ nguyên, không bổ sung lượt để thay mẫu. Canary ghi route, hash, metadata request/response theo allowlist v1, tool ID, timestamps, oracle, run/revision nếu có, usage và correlation. Báo cáo riêng cho từng họ. Kết quả canary là capability trên mẫu nhỏ, chưa xác nhận chất lượng hoặc NFR.

**Phương án B và hệ quả.** Mỗi cấu hình chạy một lượt để giảm quota, với độ lặp chưa được quan sát. A cần tối đa 30 attempt và cho biết khả năng tái lập ở từng nhóm. Chỉ chuyển sang T07 cho nhóm mục tiêu khi toàn bộ gate của nhóm đạt và owner đã cấp quyền cho T07.

### W11-L04 · Live Product 120 ô · APPROVED A

**Câu hỏi.** Phần live đầu tiên đo bao nhiêu ô và kết luận được đến đâu?

**Đề xuất A.** Chạy một nhóm Sol đạt gate L03 qua đường enqueue → worker → strategy → verifier → persistence → API, và browser thật cho C12. Dùng 8 workload `C01–C06`, `C12`, `Replan25` × 5 cấu hình E0–E4 × 3 repetition = **120 ô Product**. Giữ seed **19377** và thứ tự product đã khóa của T06/T07, so snapshot nghiệp vụ với baseline trước mỗi lượt rồi ghép theo fixture/repetition và provider/model. Manifest live riêng khóa revision, fixture, oracle, môi trường, route, policy/cap và danh sách 120 ID trước khi chạy. C12 có đúng 15 click Product, gồm **12** NFR (E0/E1/E2/E4) và **3** E3 experimental theo R01. Giữ mọi click đã thực hiện, kể cả reject, failure, timeout hay fallback, và ghi shortfall nếu chưa bấm. [Manifest gốc có SHA-256](../../dev-note/W11-e2e-evaluation/evidence.md#phase-43--product-budget-benchmark) · [Ledger manifest](../../dev-note/W11-e2e-evaluation/t06-t07/comparative-manifest.json) · [R01](#r01--approved)

Mỗi ô ghi attempted/requested và actual strategy, terminal outcome, oracle độc lập, input hash, run/revision, thời điểm publish, usage thật và bằng chứng từng metric M1–M6 v1. Tính chênh lệch Product ghép cặp theo thiết kế và đánh dấu cặp thiếu. Ghi verified full AI, partial, fallback và lỗi riêng. Giữ nguyên mẫu số v1, ghi **UNAVAILABLE** khi thiếu dữ liệu và **NOT VERIFIED** khi thiếu bằng chứng kết luận. Kiểm các điểm thiếu từ F01/F02, gồm verdict candidate đầu, lifecycle child, thời điểm mở compute và rào publish/late acceptance; kiểm marker ở tập được đăng ký trước. Giữ các run E4 không chọn song song trong mẫu và báo số batch eligible, được chọn, overlap dương.

**Hệ quả và phương án B.** A giữ 120 ô matched và 15 click C12 matched **NOT RUN**, W11-P4-01/P4-02 **DEFERRED**, matched **NOT VERIFIED**. Phạm vi live T07/R01 đã duyệt cho đợt này gồm 15/30 click trong thiết kế ban đầu, với 15 click thuộc phần hoãn. Kết quả dùng để so policy Product, còn kết luận chung về matched, Gate D hoặc đổi mặc định cần review riêng. Phương án B là hoãn T07 sau T06 để owner xem lại capability, usage và quota. Mở rộng sang Ollama hay matched cần quyết định riêng. [Amendment Phase 4.3](#w11-02-a--amendment-phase-43--approved-c) · [Giới hạn F01/F02](../../dev-note/W11-e2e-evaluation/test-plan-report.md#test-report-f02)

## W11-02 A · Amendment Phase 4.3 · APPROVED C

Owner duyệt ngày 28/12/2026 trong yêu cầu Phase 4.3, base `3c83c59`. Câu hỏi là có chạy T07 khi hợp đồng cận token theo adapter và cap matched còn bỏ ngỏ hay không. Phương án A gốc yêu cầu cùng trần calls, tổng token và deadline. Owner chọn C cho Phase 4.3, chạy product offline trước và hoãn W11-P4-01 cùng W11-P4-02. Token reservation và policy product nằm ngoài phạm vi sửa. Matched giữ **NOT VERIFIED**, 120 ô matched giữ **NOT RUN** trong manifest gốc. Live **NOT RUN**. R01 áp dụng cho 15 lượt C12 product, gồm 12 product NFR và 3 E3 experimental. [Quyết định và hệ quả](../../dev-note/W11-e2e-evaluation/minor-adr.md#phase-43--product-budget-benchmark)

[Chỉ mục W11](../W11-e2e-evaluation.md)

## Quyết định đã có

| ID | Nguồn, ngày và hệ quả |
|---|---|
| W11-PLAN · ACCEPTED | Ngày 27/12/2026, owner trả lời “approved” sau khi nhận [kế hoạch W11](../W11-e2e-evaluation.md) gồm chỉ mục và sáu tài liệu. Cùng ngày, owner yêu cầu bỏ đề xuất tuyển người đo UX và ấn định cỡ mẫu vì thiếu người và thời gian. Việc triển khai và chạy benchmark live cần chỉ đạo riêng. |
| W11-K1 · KẾ THỪA | [Owner 20/12/2026, D-14–17](../../../approved-application-docs/system-design/08-decision-register.md) giữ bốn strategy, mặc định WORKFLOW, delegation động và deadline chung. E3/E4 là hai chế độ đo. Sau W11 mới xem xét default. |
| W11-K2 · KẾ THỪA | [Owner 21/12/2026](../../dev-note/W6-generation/minor-adr.md) giữ W5 floor đã triển khai dù [bảng metric ban đầu](../../../approved-application-docs/system-design/07-evaluation-strategy.md) mô tả ngưỡng là đề xuất. [Owner 22/12/2026](../W6.5-initial-evaluation/minor-adr.md) chọn báo riêng M1–M6 cho pilot. Đề xuất W11 tái dùng v1, không tự chốt trọng số D-07. |
| W11-K3 · KẾ THỪA | [W6.5, 22/12/2026](../../dev-note/W6.5-initial-evaluation/minor-adr.md) chọn OpenAI-compatible trước. Danh sách bắt buộc Gate B vẫn mở. Phê duyệt pilot cũ không cấp ngân sách W11. |

## Quyết định W11 đã duyệt

Nguồn chung cho ba quyết định dưới đây là chỉ đạo của owner ngày 27/12/2026 trong “W11 — Fix design review findings”, mục 2.

| ID | Câu hỏi và lựa chọn | Quyết định và hệ quả |
|---|---|---|
| W11-01 · APPROVED · A | Dùng executor tuần tự riêng hay chỉ phân tích các nhánh quan sát được? | Chọn executor tuần tự riêng cho E3 theo [thiết kế](detail-design.md), kiểm parity trước T07. Chỉ quan sát có nguy cơ thiên lệch chọn mẫu và thiếu E3. |
| W11-02 · APPROVED · A | Match cả tài nguyên và thời gian hay chỉ thời gian? | Dùng chung trần model calls, tổng token và deadline cho E1–E4. T00 kiểm khả năng cưỡng chế và đối soát. Thiếu bằng chứng thì matched budget vẫn NOT VERIFIED. |
| W11-03 · APPROVED · A amended | Chạy benchmark đầy đủ theo từng nhóm hay cùng lúc cả hai họ provider? | [Amendment W11-03/L03](#amendment-w11-03l03--approved-skip) chỉ xét Sol cho T07 Product. Bỏ canary Ollama trong đợt này, báo riêng trạng thái từng họ. |

## R01 · APPROVED

Owner, yêu cầu W11 Phase 1 ngày 27/12/2026. Phạm vi PERF-01 là cả 30 click hay chỉ bốn strategy product? Chọn 12 click product E0/E1/E2/E4. Giữ 3 E3 product và 15 matched trong nhóm experimental riêng. Cả 30 vẫn bắt buộc cho so sánh. Xem [AC07](acceptance-criteria.md) và [T05/T07](test-plan-report.md).

**Điều kiện trước khi chạy live, kể cả canary T06.** Áp dụng W11-L01–L04 đã duyệt, xác nhận các điều kiện T00 và ghi nhận quyền thực thi, chi tiêu theo từng giai đoạn.
