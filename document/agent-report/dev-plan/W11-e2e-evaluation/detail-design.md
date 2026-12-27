# Detail Design · Thiết kế đề xuất

[Chỉ mục W11](../W11-e2e-evaluation.md)

Căn cứ [chiến lược đánh giá](../../../approved-application-docs/system-design/07-evaluation-strategy.md), [D-14–17](../../../approved-application-docs/system-design/08-decision-register.md), [corpus W6.5](../W6.5-initial-evaluation/detail-design.md) và [baseline](evidence.md). Các lựa chọn riêng W11 chờ [ADR](minor-adr.md).

## 1. Khóa đầu vào

- Manifest có SHA, trạng thái tree, schema/migration, hash fixture và expected properties, múi giờ, Clock, seed, phiên bản rule/prompt/tool/schema, provider/model và tham số, policy hash, cap, máy, DB, mạng, trình duyệt. Dùng dữ liệu tổng hợp, hai owner độc lập. Seed bằng API, dựng lịch sử qua Apply, edit và check-in. Tách DB test với dữ liệu thật.
- Tách ba tập. **Correctness** dùng E01–E30 và tích hợp, gồm fault có kiểm soát. **So sánh** đề xuất lấy biến thể hợp lệ C01–C06 và hai workload 10 môn/25 task, một Generate có nhiều lịch bận lặp và deadline khác nhau, một Replan có thêm pin, actual, lịch sử và reservation tuần khác. **Capability** tách theo provider. Kiểm tra hash nghiệp vụ trước từng lượt sau khôi phục dữ liệu, gồm thứ tự ID phá hòa. Sai hash thì ghi lỗi ghép cặp.
- Chạy đường enqueue → worker → strategy → verifier → persistence → đọc lại bằng API và đối chiếu UI khi đo NFR. Dùng đồng hồ đơn điệu đo thời lượng, cố định thời gian nghiệp vụ cho fixture mà vẫn cho deadline trôi thực. Oracle khác mã production tính lại khoảng, cap, remaining, vector và tập protected từ đầu vào gốc. So sánh cả candidate được chấp nhận lẫn draft đã hiển thị. Đưa lỗi có chủ ý vào từng rule để chứng minh oracle bắt được.

## 2. Bốn strategy, năm cấu hình

| Nhánh | Bằng chứng tối thiểu |
|---|---|
| E0 DETERMINISTIC | W5 trực tiếp, 0 model call, giữ cả vector tham chiếu |
| E1 WORKFLOW | Các bước điều phối do code chọn, đề xuất và repair nếu có |
| E2 SINGLE_AGENT | Chuỗi chọn tool, kết quả, submit của agent thật |
| E3 MULTI_AGENT tuần tự | Supervisor chọn việc động. Thực thi từng job theo ordinal trong batch, không giao thời gian transport |
| E4 MULTI_AGENT cho phép song song | Dùng scheduler sản phẩm, tối đa hai child đồng thời. Ghi quyết định, job, candidateRef giả danh và thời điểm gửi/kết thúc |

Đề xuất E3 chỉ thay executor trong harness, một worker có hàng đợi đủ chứa batch và submit bất đồng bộ. Giữ admission cả batch, quota, snapshot, context riêng, timeout và thứ tự gom kết quả. [Mã submit và latch](../../../../BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/provider/MultiAgentPlanningStrategy.java#L249) mở latch sau submit, nên tránh chạy inline. Kiểm tra parity bằng cùng script hai job trên cùng candidate, gồm cancel, reject, hoàn permit và late result. Nếu chưa chứng minh tương đương, không kết luận chênh lệch do song song.

Với hai transport Planner/Critic cùng batch, overlap = max(0, min(end) − max(start)). Lưu cả số batch đủ điều kiện, được chọn và overlap dương. E4 không chọn song song vẫn nằm trong mẫu E4. Critic tùy chọn. Chỉ kết luận có chạy song song khi có trace chứng minh. Không ép nhánh live, không phân nhóm lại sau khi thấy kết quả.

## 3. Ghép cặp và ngân sách

- Khóa block theo fixture hash, repetition, provider/model, budget và phiên bản đo. Xoay thứ tự E0–E4 theo seed, chạy từng lượt riêng, giữ cùng môi trường, tách warm-up. Báo chênh lệch từng cặp so với E0 và E4 so với E3, số cặp đủ/thiếu và lý do. Kết quả chỉ mô tả mẫu đã đo.
- **Product** dùng cap thực tại enqueue của từng strategy. **Matched** đề xuất cùng trần model calls và tổng token cho E1–E4, giữ giới hạn an toàn từng vai trò, ghi riêng tool và delegation. Chọn cap chung khả thi qua dry-run offline trước khi xem điểm live. Kiểm tra reserve nguyên tử trước dispatch và đối soát usage. Không thể cưỡng chế hoặc đối soát thì đánh dấu thiếu bằng chứng matched. E0 luôn 0 call. Không dùng budget nghiên cứu online.
- Cả hai dùng mốc acceptedAt, queue và retry chung 55s compute, 5s cuối dành cho kết thúc, cấm publish sau 60s. Đề xuất 8 fixture × 2 budget × 3 lượt × 5 cấu hình = **240 lượt mỗi nhóm provider/model**, gồm 192 lượt gọi kiến trúc AI và 48 đối chứng E0. Đây là số run dự kiến, chưa gồm warm-up, canary và lượt đo UI bổ sung. Số request tính phí phụ thuộc từng run. Dừng theo trần đã duyệt và giữ ô thiếu.

## 4. Sổ đo và cách đọc

Áp dụng [M1–M6 v1](../W6.5-initial-evaluation/metrics-specification.md) với [quyết định W6.5](../W6.5-initial-evaluation/minor-adr.md). Khóa công thức, thứ tự báo cáo và cách làm tròn trước T07. Không tính điểm tổng.

1. Mỗi attempt có ID, block, requested/actual, admission, run ID nếu có, timeline, first candidate, verdict theo rule, repair theo vòng, provenance, terminal, publication, revision, Oracle và đường dẫn capture đã lọc. Đối soát planned → attempted → accepted → terminal → published → rendered. Ghi riêng reject trước enqueue, mất trace và timeout.
2. **Raw AI** báo valid lần đầu trên số lượt có first candidate cùng tỷ lệ thiếu candidate trên run AI accepted. **Sản phẩm** báo draft hợp lệ kể cả rescue/fallback. **Kiến trúc** chỉ đếm SUCCESS đúng strategy, đủ trace và draft hợp lệ trên mọi accepted tương ứng. Báo SUCCESS/PARTIAL/FALLBACK/FAILED/STALE riêng, để lộ run chưa terminal. E0 không có raw AI.
3. Xuất phút phân bổ và demand đủ điều kiện, capacity, phút thiếu, vector đầy đủ theo deadline tăng, importance giảm, ID tăng, vị trí khác đầu tiên so với W5, tỷ lệ phút trong sở thích và fragmentation. Giữ ngưỡng W5 đã chốt. Không suy tối ưu từ heuristic. Chỉ đo chất lượng draft khi có draft và công bố số thiếu.
4. Báo calls, tool, delegation, token vào/ra và chi phí khi có dữ liệu tính phí. Thiếu usage/cost ghi UNKNOWN. Với latency dùng nearest rank ceil(p × n), p50/p95/max từng nhóm, n và số vượt ngưỡng. Tách accepted→terminal mọi outcome, click→render thành công và click→lỗi/timeout. Ghi thời gian đã chờ của lượt bị cắt, không gán thành render thành công. Mẫu số 0 cho gate là NOT VERIFIED, chỉ dùng N/A khi không áp dụng.
