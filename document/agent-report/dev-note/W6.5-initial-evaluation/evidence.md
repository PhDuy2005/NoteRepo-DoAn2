# Evidence

[Chỉ mục](../W6.5-initial-evaluation.md) · [Test Report](test-plan-report.md#test-report)

- Single Agent quan sát hai fixture độc lập hoàn tất sau 7.585 s và 7.864 s. Đối số sai bị chặn bằng `INVALID_ARGUMENTS`. Ca timeout ghi `COMPUTE_DEADLINE` ở step 1 sau 728 ms, lượt tiếp theo hoàn tất sau 8.900 s. Các số này là thời gian chẩn đoán trong harness.
- Multi Agent ghi `calls=5 critic=false submitted=false` ở lượt đầu. XML JUnit ghi skip vì Supervisor round trip chưa hoàn tất.
- Lượt chẩn đoán Multi Agent ghi lại cùng kết quả. Trace `7a9d7615-4dbf-49ea-b299-e3c1201d7489` cho thấy hai transport span Supervisor và ba span Planner đều hoàn tất. Planner gọi theo thứ tự `read_demand`, `read_capacity`, `read_baseline`, dùng hết ba lượt theo giới hạn của policy `w6.4-pilot-v2` trước khi nộp candidate. Trace kết thúc với `DELEGATION_FAILED`. [Giới hạn Planner](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/PlanningProvider.java#L107) · [Vòng lặp Planner](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/MultiAgentPlanningStrategy.java#L357)
- Log Gradle local `.tmp/w65-openai-preflight.log`. XML gốc được giữ tại `.tmp/w65-openai-preflight-xml/`. SHA-256 của XML Single Agent là `3ef6c089d30dcb4421fefa1c0874bdb833adf623e1e41d7e19ea90e368dfacb9`, của XML Multi Agent là `4636badf04bc1f62e0dff15943d7e8c3ba4dcce06da5494ea7227b9c1b4dfd66`.
- Lượt chẩn đoán ghi log tại `.tmp/w65-openai-multi-retry.log`, giữ JSONL tại `.tmp/w65-openai-retry-traces/` và XML tại `.tmp/w65-openai-multi-retry.xml`. SHA-256 XML lượt này là `e5d4cc930f9e3886bb216f533b99ed234c3d4ae9e82da91e3ba455cdad8b98ae`.

### Capture I/O theo yêu cầu owner

- Capture qua loopback cho fixture tổng hợp ghi đủ 5 request và 5 response HTTP 200, không có transport error. Body chỉ được lưu trong `.tmp/w65-multi-io/2026-12-21T19-16-20-343Z/provider-io.jsonl`. Script ghi body JSON và metadata tối thiểu, không lưu header xác thực. Đã xác nhận file được Git ignore và không chứa giá trị API key đang cấu hình.
- Request 1 cho thấy Supervisor đề nghị Planner và Critic chạy cùng lúc khi cả hai đều chưa có `candidateRef`. Request 2 nhận lại `INVALID_ARGUMENTS` trong lịch sử tool và Supervisor chuyển sang chỉ gọi Planner. [Điều kiện ghép cặp](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/MultiAgentDelegationParser.java#L185)
- Request 3–5 lần lượt trả về `read_demand`, `read_capacity`, `read_baseline`. Không có `validate_plan` trong ba lượt Planner. Trace `8bb07bb4-d18c-4417-890a-de5f31c57f4f` ghi `DELEGATION_FAILED` sau các bước trên. Capture HTTP chứa toàn bộ lịch sử tool được gửi sang model, bao gồm kết quả đọc demand/capacity. Kết quả đọc baseline ở lượt cuối không đi qua boundary HTTP vì không còn lượt model sau đó.

### Canary với cap 6 lượt Planner

- Log xác nhận `plannerTurns=6`. Capture mới có 8 request và 8 response HTTP 200. Planner gọi ba tool đọc rồi gọi `validate_plan` trong lượt thứ tư. Request kế tiếp của Supervisor trả `submit_plan`. JUnit xác nhận candidate hợp lệ và trace ghi `critic=false`.
- Capture, XML, log và trace `765692ba-9a01-4ac0-982a-4d2a3a3d98d6` nằm tại `.tmp/w65-multi-io/2026-12-22T05-57-46-504Z/`. Lượt này dùng biến opt-in trong canary. Cấu hình runtime giữ giá trị mặc định 3.

### So sánh live v2 và v3

- Baseline `.tmp/w65-multi-io/2026-12-22T06-08-00-705Z/` và bản sửa `.tmp/w65-multi-io/2026-12-22T06-12-30-267Z/` chứa `provider-io.jsonl`, `junit.xml`, `trials.jsonl`, trace và `metrics.json` theo trial. Dùng `node .tmp/w65-reference-eval.cjs <thư-mục-cohort>` để tái tính từ capture và `trials.jsonl`.
- Đối chiếu 20 request mở đầu cho thấy fixture payload và generation config trùng nhau. Mỗi cohort ghi cap Planner bằng 6 trong cả 10 trial. Các request dùng cùng model, `max_tokens=4096`, `n=1`, `parallel_tool_calls=false` và `tool_choice=auto`. HTTP 200 và token usage có đủ cho 76/76 call v2 và 75/75 call v3.
- Baseline có 39 phản hồi delegation `INVALID_ARGUMENTS` được gửi lại model. Hai lần delegation cuối có reference chưa được cấp và parser từ chối trước khi khởi chạy child. Reply nội bộ không đi qua HTTP do đã hết lượt Supervisor. Tổng số delegation sai là 41.
- Ở v3, trial 2 và 8 dừng với `PROTOCOL_ERROR` sau khi Supervisor trả `finish_reason=stop` mà không có tool call. Cohort v3 không gọi Critic. Các ca deterministic tiếp tục kiểm luồng Critic, repair và parallel hợp lệ. [Kết quả](test-plan-report.md#độ-tin-cậy-của-reference)

### Chạy lại với GPT-6.3 Astra

- Capture và số liệu từng trial nằm tại `.tmp/w65-multi-io/2026-12-22T06-22-43-542Z/`, gồm `provider-io.jsonl`, `metrics.json`, `gradle.log`, JUnit và JSONL trace.
- Kiểm request xác nhận model `cx/gpt-6.3-astra` cho cohort mới. Prompt v3, tool schema, generation options và các giá trị trong snapshot trùng với cohort Luna v3. JUnit ghi `plannerTurns=6` trong cả mười lượt. Capture không chứa API key đang cấu hình. [Kết quả](test-plan-report.md#chạy-lại-với-gpt-63-astra)

### Chạy lại với GPT-6.2 Sol

- Capture và số liệu từng trial nằm tại `.tmp/w65-multi-io/2026-12-22T06-31-19-169Z/`, gồm `provider-io.jsonl`, `metrics.json`, `gradle.log`, JUnit và JSONL trace.
- Tất cả 60 request dùng `cx/gpt-6.2-sol`. Đối chiếu với Astra xác nhận cùng prompt, schema, các giá trị snapshot, generation options và cap Planner 6. Capture không chứa API key đang cấu hình. [Kết quả](test-plan-report.md#chạy-lại-với-gpt-62-sol)

### Chạy lại với GPT-6.1 Terra

- Capture và số liệu từng trial nằm tại `.tmp/w65-multi-io/2026-12-22T06-42-47-908Z/`, gồm `provider-io.jsonl`, `metrics.json`, `gradle.log`, JUnit và JSONL trace.
- Tất cả 60 request dùng `cx/gpt-6.1-terra`. Đối chiếu với Sol xác nhận cùng prompt, schema, các giá trị snapshot, generation options và cap Planner 6. Capture không chứa API key đang cấu hình. [Kết quả](test-plan-report.md#chạy-lại-với-gpt-61-terra)

## F01

- Regression log `.tmp/w65-f01-regression-default-cache.log` và XML dưới `.tmp/w65-reference-regression-clean-build/test-results/test/`. XML của `MultiAgentPlanningStrategyTest` xác nhận ca ba lần đọc trước validate/submit. XML của `PlanningRunAcceptPolicyTest` ghi ca từ chối phiên bản policy v2.
- Canary XML tại `.tmp/w65-openai-preflight-build/test-results/test/TEST-com.uit.se.doan2.edumate.planning.provider.MultiAgentNativeCanaryTest.xml`. Log, capture và trace nằm trong `.tmp/w65-multi-io/2026-12-22T07-31-48-036Z/`. Trace `a0f791db-6070-4467-8644-3a7562c38a20` ghi chuỗi `delegate → read_demand → read_capacity → read_baseline → validate_plan → submit_plan`. Capture ghi sáu response HTTP 200. [Kết quả F01](test-plan-report.md#f01)
