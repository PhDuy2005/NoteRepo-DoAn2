# Test Plan / Report

[Chỉ mục](../W6.5-initial-evaluation.md)

## Test Plan

Thực hiện preflight bằng hai suite T3 hiện có. [Ma trận T3 đầy đủ](../../dev-plan/W6.5-initial-evaluation/test-plan-report.md#t3--ma-trận-live)

## Test Report

Các lệnh trong phần lịch sử ghi lại harness tại thời điểm thu thập. Biến override lượt Planner dùng trong các cohort chẩn đoán đã được gỡ khỏi harness hiện tại. [Lượt chạy với policy runtime](#f01)

Lệnh chạy từ `BE/EduMate/EduMate`, với cả hai biến `W63_NATIVE_CANARY_PROVIDER` và `W64_NATIVE_CANARY_PROVIDER` bằng `openai`.

```powershell
.\gradlew.bat -I D:/CodeLearning/NoteRepo/.tmp/w65-openai-preflight.init.gradle test --rerun-tasks --tests '*PlanningNativeToolCanaryTest' --tests '*MultiAgentNativeCanaryTest' --max-workers=2 --offline --no-daemon --console=plain
```

| Kiểm tra | Kết quả |
|---|---|
| Single Agent `requestsConcurrentlyReadValidateAndSubmit` | **PASS**, hai lượt độc lập tạo proposal hợp lệ |
| Single Agent `observesInvalidArgumentsIfProviderLetsModelSendThem` | **PASS**, tool từ chối đối số sai |
| Single Agent `boundedRequestTimesOutAndAdapterAcceptsNextRequest` | **PASS**, adapter ghi timeout, yêu cầu độc lập kế tiếp hoàn tất |
| Multi Agent `observesSupervisorRoundTrip` | **NOT VERIFIED**, lượt chạy chưa nộp được candidate, JUnit đánh dấu skip |
| Multi Agent chạy riêng, giữ trace | **NOT VERIFIED**, kết quả lặp lại và trace ghi `DELEGATION_FAILED` sau ba lượt Planner |
| Các ô còn lại của T3 và T1–T2, T4–T9 | **NOT RUN** trong lượt preflight |

Lượt đầu có Gradle exit code 0 trong 1m27s. JUnit ghi 3 PASS, 0 FAIL, 1 skip. Lệnh chạy lại riêng Multi Agent dùng cùng provider và policy, thêm init script để giữ trace sau khi JUnit thoát.

```powershell
.\gradlew.bat -I D:/CodeLearning/NoteRepo/.tmp/w65-openai-preflight.init.gradle -I D:/CodeLearning/NoteRepo/.tmp/w65-openai-retain-trace.init.gradle test --tests '*MultiAgentNativeCanaryTest' --max-workers=2 --offline --no-daemon --console=plain
```

Lượt chẩn đoán có Gradle exit code 0 trong 47s và JUnit ghi 1 skip. [Evidence](evidence.md)

### Capture I/O theo yêu cầu owner

Từ repo root, chạy `node --check .tmp/w65-multi-io.cjs` và `node .tmp/w65-multi-io.cjs`. Script chạy lại `test --tests '*MultiAgentNativeCanaryTest' --max-workers=2 --offline --no-daemon --console=plain` qua proxy loopback và giữ trace trong thư mục capture.

- **PASS** kiểm cú pháp Node, chạy Gradle thực tế exit 0 trong 43s và xác nhận 5 request ghép đủ 5 response, tất cả HTTP 200. Hai lần khởi động trước đó tạo capture trống do lệnh Gradle bị quote sai trên Windows và Gradle dùng lại kết quả cũ. Cả hai được xử lý trước lượt có dữ liệu.
- Multi Agent **NOT VERIFIED**. JUnit ghi 1 skip vì không có candidate. Lượt này chỉ dùng để chẩn đoán bằng fixture tổng hợp.

Xem [bằng chứng I/O](evidence.md#capture-io-theo-yêu-cầu-owner).

### Canary chẩn đoán với cap 6 lượt Planner

Từ repo root:

```powershell
$env:W64_NATIVE_CANARY_PLANNER_TURNS = '6'
node .tmp/w65-multi-io.cjs
```

**PASS** 1/1, không skip. Gradle exit code 0 trong 59s. Planner tới `validate_plan` ở lượt thứ tư và Supervisor nộp candidate hợp lệ. Critic và luồng song song **NOT VERIFIED** ở lượt này. [Trace và capture](evidence.md#canary-với-cap-6-lượt-planner)

### Độ tin cậy của reference

Lệnh live từ repo root. Mỗi phiên bản chạy một cohort theo thứ tự 1–10. Baseline chạy prompt v2 trước khi sửa mã runtime, sau đó chạy prompt v3. Dùng cùng một snapshot tổng hợp UTC cần 60 phút, model và cấu hình generation hiện có, cap 6 lượt Planner mỗi delegation, cap 8 lượt Supervisor và rào 55/60 giây.

```powershell
$env:W65_MULTI_TRIALS = '10'
$env:W64_NATIVE_CANARY_PLANNER_TURNS = '6'
node .tmp/w65-multi-io.cjs
```

Lượt delegation hợp lệ đầu tiên là lượt Supervisor mà trace cho thấy child được khởi chạy. Đếm từng lần xuất hiện của một reference chưa được cấp trong đối số tool, kể cả giá trị do model tự đặt. Đếm delegation sai từ phản hồi tool và đối chiếu riêng lượt cuối nếu reply chưa được gửi tới model. Token lấy từ trường usage của provider. Latency đo từ lúc bắt đầu strategy đến khi strategy trả kết quả, gồm cả các lượt tool và model của canary. Demand và verifier warnings tính trên candidate được nộp. Lượt thiếu candidate đóng góp 0 phút được đáp ứng vào tỷ lệ trên toàn bộ cohort.

| Chỉ số live | Trước · v2 | Sau · v3 |
|---|---:|---:|
| Lượt delegation hợp lệ đầu tiên theo trial | ∅, ∅, ∅, ∅, ∅, ∅, 2, 2, 2, 2 | 1 ở cả 10 trial |
| Delegation thành công ngay lần đầu | 0/10 (0%) | 10/10 (100%) |
| Delegation sai | 41 | 0 |
| Lần xuất hiện reference chưa được cấp | 61 Supervisor, 0 child | 0 Supervisor, 0 child |
| Tổng model call | 76 | 75 |
| Input token | 36.518 | 38.662 |
| Output token | 5.460 | 3.607 |
| Tổng token | 41.978 | 42.269 |
| Latency trung bình / p50 / p95 | 17,821 / 16,049 / 27,659 s | 14,898 / 12,545 / 28,845 s |
| Candidate hợp lệ / không có candidate nộp | 3 / 7 | 8 / 2 |
| Demand đáp ứng trên cả cohort | 180/600 phút | 480/600 phút |
| Demand đáp ứng trong các candidate nộp | 180/180 phút | 480/480 phút |
| Candidate nộp có verifier warning | 0/3 | 0/8 |

Hai cohort live hoàn tất, Gradle exit 0. Đây là so sánh trên một fixture, theo thứ tự v2 trước v3. Số lần delegation sai giảm, tổng model call giảm một và tổng token tăng 291. Kết quả đo chưa mở rộng sang publication, browser, fixture khác hay provider khác. [Evidence](evidence.md#so-sánh-live-v2-và-v3)

Lệnh hồi quy deterministic từ `BE/EduMate/EduMate` trên source cuối.

```powershell
.\gradlew.bat -I D:/CodeLearning/NoteRepo/.tmp/w65-reference-regression-clean.init.gradle --project-cache-dir D:/CodeLearning/NoteRepo/.tmp/w65-reference-regression-project-cache test --tests '*MultiAgent*Test' --tests '*SingleAgent*Test' checkstyleMain checkstyleTest pmdMain pmdTest --continue --max-workers=2 --offline --no-daemon --console=plain
```

**PASS** 51 ca, 0 lỗi, 1 canary opt-in **NOT RUN** trong lượt deterministic. Checkstyle và PMD main/test đều **PASS**. Log `.tmp/w65-reference-regression-pass.log`, XML `.tmp/w65-reference-regression-clean-build/test-results/test/`. Test kiểm initial Planner không reference, reference tự tạo và khác run, Critic và repair hợp lệ, parallel với cùng candidate, nộp candidate, quota và cancellation.

### Chạy lại với GPT-6.3 Astra

Đổi `OPENAI_MODEL=cx/gpt-6.3-astra` trong `.env` cục bộ và chạy lại lệnh live phía trên. Cohort giữ prompt v3, cùng snapshot, tool schema, generation options, cap Planner 6 và cửa sổ 55/60 giây. Các trường trong JSON của snapshot có cùng giá trị, với thứ tự serialization khác giữa hai JVM.

| Chỉ số | Luna v3 | Astra v3 |
|---|---:|---:|
| Delegation hợp lệ ngay lượt đầu | 10/10 | 10/10 |
| Candidate hợp lệ được nộp | 8/10 | 10/10 |
| Delegation sai / reference chưa được cấp | 0 / 0 | 0 / 0 |
| Tổng model call | 75 | 60 |
| Input / output / tổng token | 38.662 / 3.607 / 42.269 | 30.183 / 1.435 / 31.618 |
| Latency trung bình / p50 / p95 | 14,898 / 12,545 / 28,845 s | 21,342 / 21,116 / 25,709 s |
| Demand đáp ứng trên cả cohort | 480/600 phút | 600/600 phút |
| Candidate nộp có verifier warning | 0/8 | 0/10 |

Cohort Astra **PASS** 10/10, mỗi lượt 6 model call. Gradle exit 0 trong 4m11s, đủ 60 response HTTP 200 và 60 bản ghi token usage. Astra không gọi Critic trong fixture này. [Evidence](evidence.md#chạy-lại-với-gpt-63-astra)

### Chạy lại với GPT-6.2 Sol

Đổi `OPENAI_MODEL=cx/gpt-6.2-sol` trong `.env` cục bộ và chạy lại lệnh live phía trên. Đối chiếu payload thấy prompt v3, tool schema, các giá trị snapshot và generation options trùng với Astra. Cả hai cohort dùng cap Planner 6 và cửa sổ 55/60 giây.

| Chỉ số | Astra v3 | Sol v3 |
|---|---:|---:|
| Delegation hợp lệ ngay lượt đầu | 10/10 | 10/10 |
| Candidate hợp lệ được nộp | 10/10 | 10/10 |
| Delegation sai / reference chưa được cấp | 0 / 0 | 0 / 0 |
| Tổng model call | 60 | 60 |
| Input / output / tổng token | 30.183 / 1.435 / 31.618 | 30.197 / 1.434 / 31.631 |
| Latency trung bình / p50 / p95 | 21,342 / 21,116 / 25,709 s | 9,448 / 8,801 / 12,553 s |
| Demand đáp ứng trên cả cohort | 600/600 phút | 600/600 phút |
| Candidate nộp có verifier warning | 0/10 | 0/10 |

Cohort Sol **PASS** 10/10, mỗi lượt 6 model call. Gradle exit 0 trong 2m08s. Có đủ 60 response HTTP 200 và 60 bản ghi token usage. Sol không gọi Critic trong fixture này. [Evidence](evidence.md#chạy-lại-với-gpt-62-sol)

### Chạy lại với GPT-6.1 Terra

Đổi `OPENAI_MODEL=cx/gpt-6.1-terra` trong `.env` cục bộ và chạy lại lệnh live phía trên. Đối chiếu payload xác nhận cùng prompt v3, schema, các giá trị snapshot và generation options với Sol. Cả hai cohort dùng cap Planner 6 và cửa sổ 55/60 giây.

| Chỉ số | Sol v3 | Terra v3 |
|---|---:|---:|
| Delegation hợp lệ ngay lượt đầu | 10/10 | 10/10 |
| Candidate hợp lệ được nộp | 10/10 | 10/10 |
| Delegation sai / reference chưa được cấp | 0 / 0 | 0 / 0 |
| Tổng model call | 60 | 60 |
| Input / output / tổng token | 30.197 / 1.434 / 31.631 | 30.188 / 1.534 / 31.722 |
| Latency trung bình / p50 / p95 | 9,448 / 8,801 / 12,553 s | 11,241 / 10,522 / 14,512 s |
| Demand đáp ứng trên cả cohort | 600/600 phút | 600/600 phút |
| Candidate nộp có verifier warning | 0/10 | 0/10 |

Cohort Terra **PASS** 10/10, mỗi lượt 6 model call. Gradle exit 0 trong 2m31s. Có đủ 60 response HTTP 200 và 60 bản ghi token usage. Terra không gọi Critic trong fixture này. [Evidence](evidence.md#chạy-lại-với-gpt-61-terra)

### F01

Regression chạy từ `BE/EduMate/EduMate` bằng cache Gradle mặc định trên máy.

```powershell
Remove-Item Env:W63_NATIVE_CANARY_PROVIDER,Env:W64_NATIVE_CANARY_PROVIDER -ErrorAction SilentlyContinue
.\gradlew.bat -I D:/CodeLearning/NoteRepo/.tmp/w65-reference-regression-clean.init.gradle --project-cache-dir D:/CodeLearning/NoteRepo/.tmp/w65-reference-regression-project-cache test --tests '*planning*' checkstyleMain checkstyleTest pmdMain pmdTest --continue --max-workers=2 --offline --no-daemon --console=plain
```

Live canary chạy từ repo root, dùng model GPT-6.2 Sol đã cấu hình trong `.env` cục bộ.

```powershell
Remove-Item Env:W65_MULTI_TRIALS,Env:W64_NATIVE_CANARY_PLANNER_TURNS -ErrorAction SilentlyContinue
node .tmp/w65-multi-io.cjs
```

| Kiểm tra | Kết quả |
|---|---|
| Regression package planning | **PASS** 157 ca, 0 lỗi, 6 ca live opt-in **NOT RUN**. Ca ba lần đọc trước validate/submit và kiểm tra từ chối policy v2 đều đạt. Gradle exit 0. |
| Checkstyle và PMD main/test | **PASS**, cả bốn task hoàn tất. |
| Multi Agent native canary với policy runtime | **PASS** 1/1, không skip, Gradle exit 0. Policy `w6.4-pilot-v3`, Planner 6 lượt, compute 55 giây, execution 60 giây. Planner gọi `validate_plan` ở lượt thứ tư. Supervisor nộp candidate hợp lệ sau 12,576 giây với 60/60 phút demand và không có verifier warning. |
| Ma trận live đầy đủ, Critic/topology song song và Generate/Apply qua browser | **NOT RUN** trong F01. Gate B v2 **NOT VERIFIED**. |

Lượt đầu dùng cache `.gradle-user` dừng khi cấu hình Gradle do thiếu dependency ở chế độ offline. Cả hai lượt xác minh lại hoàn tất với cache Gradle mặc định. [Log, XML và trace](evidence.md#f01)
