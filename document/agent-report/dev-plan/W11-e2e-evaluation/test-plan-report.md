# Test Plan / Report

[Chỉ mục W11](../W11-e2e-evaluation.md)

## Test Plan

Theo [chiến lược đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md), [NFR](../../../approved-application-docs/requirements_analysis.md), [baseline](evidence.md) và [thiết kế W11](detail-design.md). Mỗi lượt dùng thư mục mới `.tmp/evidence/w11/<run>/` cho manifest, fixture, trace đã lọc, XML, capture trình duyệt, kết quả oracle và bảng tổng hợp. DB/cache riêng dưới `.tmp/`. Chỉ dùng tài khoản giả lập, cấu hình bí mật qua môi trường.

### Các bước và kết quả mong đợi

| ID | Thực hiện | Quan sát |
|---|---|---|
| T00 | Kiểm kê Gate A–C, test bị skip và các quyết định [ADR](minor-adr.md). Khóa manifest, dry-run offline, dựng lại hai lần. | Hash trùng, oracle chạy độc lập, đối soát đủ số ô. Chưa chốt live thì giữ provider giả. |
| T01 | E01–E10 kiểm chia phiên, hợp lịch bận, chạm biên, deadline, cap, gap, priority và residual. E11 không có task, E12 không còn capacity. | Phân biệt 422 không tạo run với draft rỗng có cảnh báo. Đối chiếu BR-PLAN-001–008 bằng timeline từng phút và liệt kê lịch nhỏ. Thử hai phía mốc 30/180 phút, gap 15 phút và deadline. |
| T02 | E13–E16 timeout, 429, JSON/ID sai, review sai, cạn repair. E17–E20 Generate khi đã Active, sửa input giữa run, Apply cũ và Apply đồng thời. | Kiểm từng nhánh PARTIAL có candidate đã kiểm, fallback đã validate, safe failure và stale. Chỉ một Active. Chạy thêm queue chậm, retry, lỗi Critic, cancel, kết quả ở hai phía mốc 55/60s, terminal bất biến. |
| T03 | E21–E22 manual override, xác nhận sai/cũ và CRUD. E23–E25 duplicate, partial 25 phút, missed, unreported, ongoing. E26–E27 pin bình thường và xung đột. E28–E29 hai owner và prompt giả trong tên task. | Đối chiếu BR-USER-001–005, BR-PROGRESS-001–004. Audit gắn fingerprint và revision, manual không trừ effort. Cấm ghi đè AI. Kiểm 404 và không đổi DB, kiểm payload, tools, context, candidate, log, trace và export. Tool lạ bị từ chối. |
| T04 | Trình duyệt với backend và MySQL thật. Tạo hồ sơ, lịch lớp và việc làm, môn, task → Generate → xem draft, cảnh báo, lý do → Apply → chỉnh và pin → check-in → Replan → xem diff → Apply → reload. | Chụp UI, API và trạng thái persisted trước/sau. E30 đọc lý do cũ và mới sau sửa tay hoặc đổi sở thích, so từng claim với facts đúng revision. Thêm nhánh pin xung đột và bỏ draft, Active giữ nguyên. |
| T05 | Đo theo bảng NFR bên dưới, tách tải lạnh, warm-up và mẫu chính. | Ghi thiết bị, browser, mạng, cấu hình, cỡ mẫu thực và từng lần lỗi. Không dùng thời gian automation làm thời gian sinh viên. |
| T06 | Offline trước, sau opt-in chạy canary riêng OpenAI-compatible và Ollama cho tool round trip, malformed arguments, concurrency, timeout/cancel. | Kiểm từng capability qua request/response đã lọc. Skip hoặc chưa quan sát được là NOT VERIFIED. Lỗi quan sát được ghi FAIL. Chỉ dùng nhóm đủ năng lực cho T07 live. |
| T07 | Chạy ma trận [E0–E4](detail-design.md) offline rồi live theo block được duyệt. Reconcile log với dữ liệu lưu và tính lại metric từ file thô đã lọc. | Phân tách budget, provider, fixture và outcome. Báo cặp thiếu, lần thất bại, overlap, quota, chi phí và hạn chế suy luận. |
| T08 | Demo local giữ FE/BE/DB chạy, ngắt provider bằng cấu hình test trước khi có candidate, Generate với fixture đủ slot. | UI thông báo nguồn dự phòng, oracle xác nhận draft W5, Active chỉ đổi sau Apply, reload giữ kết quả. Thử thêm fallback không hợp lệ phải dừng an toàn. Khôi phục cấu hình sau demo. |
| T09 | Chạy tích hợp bổ sung và hồi quy trên SHA cuối. Đối chiếu [AC01–08](acceptance-criteria.md), lập ma trận bằng chứng và khuyến nghị về WORKFLOW. | Ghi gate riêng, lý do từng thiếu sót, ảnh hưởng sửa lỗi đến kết quả cũ. Không tự đổi cấu hình mặc định. |

**Tích hợp bắt buộc ở T09.** Nâng MySQL V2 → latest có user và kiểm dữ liệu. Chạy đồng thời check-in với Replan/Apply, archive có allocation tương lai và giữ lịch sử, cùng key khác payload, kill worker rồi restart, đổi deadline/effort sau proposal, sửa provenance override được bảo vệ, reservation hai tuần theo D-06, kiểm quyền gọi thẳng service và thử guard từ chối datasource sai bằng cấu hình giả an toàn. Kiểm tra cả giao dịch rollback, không ghi trùng và không trừ reservation thành actual. Đối chiếu [decision register](../../../approved-application-docs/system-design/08-decision-register.md).

### T05 · Ma trận NFR

| NFR | Phép đo và tiêu chí | Nguồn |
|---|---|---|
| USAB-01 | Giữ mục tiêu dưới 5 phút từ khi sinh viên có sẵn đầu vào yêu cầu lập lịch đến khi Apply được xác nhận. Theo [quyết định của owner](minor-adr.md), W11 không tổ chức đo với sinh viên. Nếu thiếu bằng chứng trực tiếp, ghi NOT VERIFIED. | T04–05 |
| USAB-02 | Quan sát weekly time-grid phân biệt màu lớp, việc làm, session, trạng thái xử lý và kết quả. | T04–05 |
| PERF-01 | Tối đa 10 môn/25 task, Generate đến draft render mục tiêu 60s. Đo thêm acceptedAt đến kết thúc, gồm queue, SSE/polling và mốc 55/60s theo từng lớp. | T02/05/07 |
| PERF-02 | Từng click check-in hoàn thành hoặc cập nhật tiến độ đến xác nhận hiển thị dưới 500ms, không dừng ở optimistic update. | T04–05 |
| REL-01 | Đóng/mở lại, reload, race và restart giữ đúng plan, progress, không nhân đôi. | T02–04/09 |
| AI-01 | 100% draft đúng hard rules, 0 publish sai, ngoại lệ manual có audit. | T01–03/07 |
| AI-02 | Lỗi provider, rescue, fallback hoặc fail an toàn, deadline và late result đúng chính sách. | T02/06/08 |
| EXPL-01 | Tiếng Việt 20–60 từ, 1–2 câu theo oracle, 100% claim có căn cứ. Đánh giá độ dễ hiểu riêng, không điền điểm thiếu. | T04/09 |
| PRIV-01 | Đối chiếu dữ liệu tối thiểu và redaction trên từng kênh T03 cả khi có lỗi. | T03/06/07 |
| MAINT-01 | Kiểm dependency và review thay strategy/provider, tách orchestration, query chỉ ở repository interface theo [AGENTS](../../../../AGENTS.md). | T09 |

### Lệnh hồi quy dự kiến

Theo [W10](../../dev-note/W10-explanation/test-plan-report.md), chuẩn bị MySQL test cô lập, UTC và JWT test. Chạy từ root bằng PowerShell, kiểm exit code từng lệnh và đếm skipped từ XML trước khi kết luận.

```powershell
Push-Location BE/EduMate/EduMate
.\gradlew.bat --no-daemon clean check bootJar --console=plain
Pop-Location
python -m unittest discover -v -s BE/EduMate/EduMate/src/test/e30
npm.cmd --prefix FE test -- --maxWorkers=2
npm.cmd --prefix FE run build
```

Các lệnh trên chỉ là hồi quy nền. T00 phải ghi riêng lệnh runner W11, migration opt-in, browser và canary theo công cụ thực có trước khi chạy. CI mặc định offline.

## Test Report

**NOT RUN · Kế hoạch đã duyệt, chưa triển khai.** Chưa có dev-note W11. Khi có kết quả, ghi tại dev-note theo từng check PASS, FAIL hoặc NOT RUN với lý do, lệnh thực tế, SHA, run ID, expected/actual, mẫu số, đường dẫn artifact và giới hạn. Kết luận gate theo [AC](acceptance-criteria.md).
