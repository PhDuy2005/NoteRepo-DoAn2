# AC · Điều kiện nghiệm thu đề xuất

## Amendment W11-L02 C

| ID | Điều kiện nghiệm thu đề xuất |
|---|---|
| L02-C1 · Admission | Upstream loopback quan sát count ≤ cap chịu hiệu lực ở attempt, phase và campaign. E4 tranh cùng lượt cuối chỉ một child được gửi. Counter tăng đồng thời ở ba cấp, lượt đã debit được giữ sau lỗi/cancel. E0 gửi 0 request. |
| L02-C2 · Follow-up | Mỗi lượt model hợp lệ phát tối đa một physical dispatch tại upstream. Probe 503 có `Retry-After: 0`, 429, redirect, auth challenge, disconnect và ID lặp đều có số request thực nhận theo contract. Egress trực tiếp bị chặn. Repair/delegation hợp lệ dùng ID mới. |
| L02-C3 · Monitoring | Usage/chi phí hợp lệ được cộng một lần, guard khóa dispatch mới khi đạt hoặc vượt ngưỡng phase/campaign. Các phép đo tại thời điểm dừng và sau drain cho biết overshoot và usage/billing chưa đối soát. Ollama chỉ áp 0 USD trên route local đã xác minh. |
| L02-C4 · Thiếu dữ liệu | Missing/invalid usage hoặc cancel/timeout thiếu usage sau dispatch kích hoạt stop. Số chưa biết không bị tính 0, usage đến muộn không mở lại cổng. Thiếu rate card áp dụng làm cost **UNAVAILABLE** và cổng live giữ đóng khi thiếu quyết định owner riêng. |
| L02-C5 · Fail closed | Route/model lệch, lỗi counter/trace và mất tiến trình khiến cổng đóng. Chuyển phase giữ tổng campaign. Restart không tiếp tục campaign cũ. Lượt đã chạy giữ outcome thực, lượt còn lại **NOT RUN**. |
| L02-C6 · Parity và scope | E3/E4 giữ snapshot, route, policy và oracle tương đương. E3 overlap 0, E4 có overlap dương và đỉnh ≤ 2 khi eligible và đủ quota. Fallback, cutoff 55 s, terminal 60 s, WORKFLOW mặc định và phạm vi L01/L03/L04 được kiểm lại. |

[Nguồn yêu cầu](minor-adr.md#amendment-w11-l02-c) · [Phép kiểm](test-plan-report.md#targeted-test-plan-w11-l02-c)

## Phase 4.3 · Phạm vi phương án C

- **AC06** kiểm 120 ô product offline theo manifest, gồm 8 workload × 5 cấu hình × 3 lượt. Đối chiếu policy tại enqueue, M1–M6, oracle và run/revision theo từng ô. Phần trần chung matched tiếp tục **NOT VERIFIED**.
- **AC07 PERF-01** áp dụng R01 cho 12 click product E0/E1/E2/E4. Báo ba click E3 product trong cohort experimental riêng. Mười lăm ô C12 matched giữ **NOT RUN**. Kết quả được giới hạn ở môi trường offline đã khóa.
- [Kết quả kiểm chứng](../../dev-note/W11-e2e-evaluation/acceptance-criteria.md#phase-43--product-budget-benchmark) · [Amendment](minor-adr.md#w11-02-a--amendment-phase-43--approved-c)

[Chỉ mục W11](../W11-e2e-evaluation.md)

Đối chiếu [phạm vi](requirements.md), [oracle và metric gốc](../../../approved-application-docs/system-design/07-evaluation-strategy.md), [thiết kế](detail-design.md) và [các bước T00–T09](test-plan-report.md).

| ID | Điều kiện để kết luận đạt | Kiểm tra |
|---|---|---|
| AC01 | Manifest khóa trước chạy. Dựng lại cùng hash và expected properties ở DB sạch. Mọi ô dự kiến có trạng thái, kể cả skipped và lần chạy lại. | T00–01 |
| AC02 | Toàn bộ E01–30 và ca tích hợp bắt buộc có kết quả đối chiếu độc lập. 100% draft tự động công bố hợp lệ trên mẫu khác rỗng ở từng strategy. Số draft sai lộ ra trên tất cả attempts bằng 0. Oracle phát hiện từng mutation sai. | T01–04, T07 |
| AC03 | Hành trình thật đi từ hồ sơ đến Apply sau Replan, reload khớp revision. Không có Apply ngầm, ghi trùng hoặc mất dữ liệu. 100% protected cần giữ trên replan thành công giữ nguyên. Mọi ca progress khớp số phút và số check-in. | T02–04 |
| AC04 | Không có truy cập trái owner thành công hoặc lộ ID, PII hay prompt thô trong các kênh đã định. Tất cả kênh bắt buộc có capture. Không có truy vấn trực tiếp từ service. | T03, T09 |
| AC05 | Các tình huống fault cho kết quả đúng loại, không nhận late result, không vượt giới hạn hoặc publish quá hạn. Có demo offline qua UI, nguồn hiển thị đúng và Apply riêng. | T02, T06, T08 |
| AC06 | E3 đạt parity trước benchmark. Canary cả hai họ, chạy đủ một nhóm đạt capability trước, ba lượt mỗi ô E0–E4 cho product và matched theo [ADR](minor-adr.md). Kiểm trần model calls, tổng token và deadline chung của matched, delegation thật và overlap dương ở ca song song. Đối soát từng run, tách raw AI, sản phẩm và kiến trúc. | T00/06–07 |
| AC07 | Đối chiếu từng NFR theo T05. Ghi mọi vi phạm, thiếu mẫu và kênh chưa đo. USAB-01 cần thời gian thực của sinh viên. Kiểm phân vị nội suy M4 v1 và hai điều kiện AC07 dưới bảng. | T03–09 |
| AC08 | Ma trận cuối truy được từng MUST, SHOULD, BR, NFR, gate và quyết định đến run, artifact, expected/actual cùng kết luận. Hồi quy trên bản cuối, ghi rõ skip và lỗi tồn. | T09 |

**AC07 · PERF-01.** Áp dụng [C12 normal](detail-design.md) theo [R01](minor-adr.md). Giữ 30 lượt mỗi nhóm cho AC06. PERF-01 chỉ xét 12 lượt product (E0, E1, E2, E4 × 3). Báo riêng mọi lỗi và thiếu mẫu trong 18 lượt experimental (3 E3 product và 15 matched), không bù hoặc gộp vào NFR. PASS khi đủ 12/12 click product mỗi nhóm, đúng phân bổ, tất cả có bằng chứng draft hợp lệ đúng run/revision hiển thị ≤60s và backend tuân thủ 55/60s. FAIL ngay khi thấy draft trễ, sai hoặc invalid, reject trước admission, terminal không draft, quá 60s chưa render hoặc vi phạm invariant deadline. Nếu chưa thấy vi phạm nhưng thiếu lượt, timestamp hoặc quan sát cần thiết thì NOT VERIFIED. Không dùng p95 hoặc kết quả chạy lại để xóa vi phạm.

**AC07 · EXPL-01.** Theo [rubric T04/T09](test-plan-report.md), chỉ PASS khi đủ bằng chứng cho toàn bộ mẫu bắt buộc, đúng độ dài, đạt cả năm tiêu chí và 100% mệnh đề có căn cứ. Vi phạm xác nhận được là FAIL. Thiếu bằng chứng hoặc chưa giải quyết được mâu thuẫn thì NOT VERIFIED nếu chưa thấy vi phạm. Điểm M11 mô tả và kết quả tự động riêng lẻ không đủ để kết luận PASS.

**Quy tắc kết luận.** [Gate D](../../../approved-application-docs/system-design/06-implementation-roadmap.md) chỉ đề nghị PASS khi Gate A, B v2, C có bằng chứng phù hợp, mọi MUST và 10 NFR đạt, SHOULD thiếu đã ghi và xử lý theo quyết định owner. Có vi phạm bắt buộc thì FAIL. Nếu chưa thấy vi phạm nhưng thiếu bằng chứng cần thiết thì NOT VERIFIED. Dừng lượt chạy có nguy cơ lộ dữ liệu hoặc publish sai, giữ bản tái hiện đã lọc và kiểm lại sau sửa. Hoàn thành báo cáo vẫn có thể kết luận Gate D chưa đạt.
