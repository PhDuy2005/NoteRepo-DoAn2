# Phase 5.3.5 · Evaluation Summary cho Chương 6

[Chỉ mục W11](../../W11-e2e-evaluation.md) · [M1–M6 v1](../../../dev-plan/W6.5-initial-evaluation/metrics-specification.md) · [Phương pháp W11](../../../dev-plan/W11-e2e-evaluation/detail-design.md) · [Lệnh kiểm tra](../test-plan-report.md#phase-535)

**Đề xuất giữ WORKFLOW (E1) làm mặc định.** Trong 24 lượt live, E1 tạo 24 lịch hợp lệ đúng chiến lược, có đủ trace và dùng một dispatch mỗi lượt. Trung vị 4,746 giây thấp nhất trong bốn cấu hình AI. E0 nhanh hơn, đạt cùng vector ưu tiên trên mẫu đo và là mốc xác định. Dữ liệu này chưa cho thấy lợi ích về số phút phân bổ khi dùng thêm tác tử. Không suy rộng sang người dùng thật hoặc ngân sách matched.

Owner duyệt **T07 tại `be8f0e8` với giới hạn** ngày 29/12/2026. Mỗi nhóm gồm C01–C06, C12 và Replan25 × E0–E4 × 3 lần lặp, seed 19377. Live dùng Sol qua gateway. Offline dùng phản hồi và token theo kịch bản với phân bổ W5. Hai nhóm có cùng ID và hash snapshot nghiệp vụ sau chuẩn hóa. Phân tích riêng từng nhóm. Không tính 240 lượt như một mẫu chung. Không gộp T06.

## Dữ liệu xuất

| Tệp | Cách dùng |
|---|---|
| [metrics.csv](metrics.csv) | 10 dòng theo nhóm và cấu hình. Các cột đếm có mẫu số n, riêng chất lượng dùng qualityN, kiểm DB dùng dbN. Các tỷ lệ từ 0 đến 1. |
| [latency.csv](latency.csv) | n, p50, p95, max theo thành phần backend và nhóm UI, đơn vị ms. |
| [paired.csv](paired.csv) · [deltas.csv](deltas.csv) | Phân vị theo cặp và đủ 240 dòng dự kiến. Mỗi chỉ số có mẫu số riêng. |
| [cells.csv](cells.csv) | 240 lượt theo ID, nhóm, fixture, cấu hình yêu cầu/thực tế, tài khoản, outcome, JUnit, trace, thời gian, usage, chất lượng và bằng chứng còn thiếu. |
| [tasks.csv](tasks.csv) | 1.856 dòng theo thứ tự ưu tiên, mã task tổng hợp, phút đủ điều kiện, protected, mutable, thiếu hụt và số phiên mới. Ghép bằng group và id. |
| [Biên nhận và HTTP child](guard-spans.csv) · [Ánh xạ task](task-map.json) | Trích xuất cục bộ cho phép tính lại từ checkout mà không cần gọi provider. |

## 1. Live Product · Sol

Mỗi dòng gồm 24 lượt đã nhận, kể cả các lượt lỗi. E3 chạy tuần tự. E4 cho phép Supervisor chọn chạy song song. Thời gian backend tính bằng giây, từ khi nhận đến terminal. Chi phí USD chỉ tính trên usage đã quan sát.

| Cấu hình | SUCCESS | PARTIAL | FALLBACK | JUnit PASS / FAIL | p50 | p95 | Max | Token vào / ra | USD ước tính |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| E0 Xác định | 24 | 0 | 0 | 24 / 0 | 0,616 | 1,015 | 1,053 | 0 / 0 | N/A |
| E1 Workflow | 24 | 0 | 0 | 24 / 0 | 4,746 | 16,205 | 18,763 | 74.256 / 4.516 | 0,416440 |
| E2 Single Agent | 20 | 0 | 4 | 21 / 3 | 14,099 | 20,613 | 25,436 | 95.740 / 5.909 | 0,537790¹ |
| E3 Multi Agent | 21 | 3 | 0 | 24 / 0 | 28,566 | 46,150 | 49,374 | 175.137 / 12.624 | 1,001925 |
| E4 Multi Agent | 20 | 4 | 0 | 24 / 0 | 27,128 | 45,446 | 46,804 | 179.762 / 12.662 | 1,025430 |

¹ Hai dispatch E2 thiếu usage. JUnit kiểm chứng cả hành vi dự phòng, nên số PASS có thể cao hơn SUCCESS.

![Phân bố kết quả live](outcomes.svg)

[Hình kết quả · SVG](outcomes.svg) · [PNG 2400 × 1320](outcomes.png)

### M1 · Tính đúng và M2 · Chất lượng lịch

- 120/120 lịch qua oracle, 0/120 lượt công bố lịch sai. Có bằng chứng giữ 45/45 allocation được bảo vệ trên 117 bộ metrics. Ba ô thiếu metrics giữ nguyên trạng thái thiếu. First-pass hợp lệ 44/44 có verdict, thiếu 52/96 lượt AI (4 E2, 24 E3, 24 E4). Không có proposal đầu sai đã xác nhận để tính tỷ lệ sửa thành công. Chưa xác minh trên phần thiếu.
- 117/120 bộ chất lượng, gồm 21/24 E2. Tổng 55.530/57.630 phút (96,36%), thiếu 2.100 phút trên 30 lịch. Có 1.800 phút protected và 53.730 phút mutable. Tổng capacity 182.520 phút. 117/117 vector bằng W5 nên không có vị trí khác đầu tiên. E2 đạt 10.890/11.310 phút. Từng cấu hình còn lại đạt 11.160/11.580 phút. Không lấy mẫu số 120 để bù ba bộ thiếu.
- 82 lượt AI có SUCCESS đúng chiến lược, lịch hợp lệ và trace PASS theo witness đạt 41.640/43.080 phút. Đây là tập có đủ bằng chứng theo phép kiểm đã ghi, có phân bố workload khác toàn bộ mẫu. 908 phiên mutable, trung bình 59,17 phút. C06 đo khung buổi tối đạt 0/2.250 phút. Các ca ANY là N/A. Số phiên theo task và trung bình theo cấu hình nằm trong bảng xuất.

### M3 · Hiệu quả tác tử và M5 · Tài nguyên

- 109 SUCCESS, 7 PARTIAL, 4 FALLBACK, 0 FAILED, 0 STALE. Trong 96 lượt AI có 85 SUCCESS đúng chiến lược và 82 có trace PASS (E1–E4 lần lượt 24, 17, 21, 20 trên 24). Bảy lượt chạm STEP_LIMIT đã có candidate được xác minh, cả 7 giữ được lịch PARTIAL. Không có bằng chứng để tính tỷ lệ Planner sửa sau khi nhận phản hồi Critic hợp lệ.
- Có HTTP Critic hoàn tất trong 6/24 lượt E3 và 6/24 lượt E4. HTTP Planner/Critic chồng lấn lần lượt 0/24 và 5/24, đỉnh HTTP child là 1 và 2. Không suy ra số batch đủ điều kiện, số batch được chọn hay đỉnh invocation từ span HTTP.
- 645 dispatch, 612 tool call, 106 delegation và 46 repair. Guard có usage cho 643/645 dispatch, tổng 524.895 token vào, 35.711 ra. Ước tính **2,981585 USD** từ biên nhận, loại khoản dự phòng 509 token. Không suy ra hóa đơn, số request vật lý upstream hoặc phí của hai lượt thiếu. Trên tập full AI có usage, số phút mutable mỗi 1.000 token (tỷ số tổng) của E1–E4 là 137,10 / 104,05 / 69,26 / 72,85.

### M4 · Hiệu năng và M6 · Độ tin cậy

PERF-01 đạt 12/12 click E0/E1/E2/E4, p50/p95/max lần lượt 16,225 / 44,757 / 47,321 giây. E3 experimental đạt 3/3, tương ứng 42,447 / 43,396 / 43,501 giây. Cả 15 đúng run và revision, có một fallback. Không có click bị từ chối, thiếu render hoặc quá 60 giây. Không có terminal thiếu draft. Không quan sát vi phạm 55/60 giây tại các điểm đo của harness.

Trace PASS 113/120, 4 INCOMPLETE_USAGE, 3 UNAVAILABLE. Trong 117 bộ kiểm DB có 234 lượt đọc chéo bị từ chối, không có stale hoặc trùng ACTIVE. Xem các giới hạn chung bên dưới.

| Tài khoản theo từng đợt | Số ô | SUCCESS / PARTIAL / FALLBACK | JUnit FAIL | Dispatch thiếu usage / tổng | USD quan sát ước tính |
|---|---:|---:|---:|---:|---:|
| A | 5 | 4 / 0 / 1 | 1 | 1 / 14 | 0,047525 |
| B | 8 | 7 / 0 / 1 | 1 | 1 / 19 | 0,077025 |
| C | 107 | 98 / 7 / 2 | 1 | 0 / 612 | 2,857035 |

**Những lượt cần giữ khi trích dẫn.** C01 lần 1 E2 bị ngắt khi đổi tài khoản. C01 lần 3 E2 gặp OAuth 401 và gateway 503. C02 lần 2 E2 gặp PROTOCOL_ERROR dù gateway trả đủ usage. Ba lượt đều FALLBACK, JUnit FAIL và thiếu bộ quality. Sau ô thứ 24, witness ghi INCOMPLETE_USAGE cho cả ba E2 C06 và E2 C12 lần 1. Lượt C12 đó FALLBACK do PROTOCOL_ERROR. Guard không đổi điều kiện dừng. [Lịch sử chạy và thay đổi runner](../test-plan-report.md#t07-live-product).

## 2. Offline Product · Kịch bản cố định

| Cấu hình | SUCCESS / PARTIAL / FALLBACK | JUnit PASS / FAIL | p50 ms | p95 ms | Max ms | HTTP | Token vào / ra mô phỏng | USD |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| E0 | 24 / 0 / 0 | 24 / 0 | 92,30 | 208,61 | 344,69 | 0 | 0 / 0 | N/A |
| E1 | 24 / 0 / 0 | 24 / 0 | 108,44 | 195,58 | 297,00 | 24 | 192 / 72 | N/A |
| E2 | 24 / 0 / 0 | 24 / 0 | 136,73 | 230,97 | 288,14 | 72 | 576 / 216 | N/A |
| E3 | 24 / 0 / 0 | 24 / 0 | 2.169,77 | 3.042,92 | 4.801,53 | 144 | 1.152 / 432 | N/A |
| E4 | 24 / 0 / 0 | 24 / 0 | 171,40 | 335,05 | 415,51 | 144 | 1.152 / 432 | N/A |

- **M1.** 120/120 lịch hợp lệ, 0/120 công bố sai, 45/45 protected. First-pass 48/48 có verdict, thiếu 48/96 ở E3/E4. Không có proposal đầu sai quan sát được để tính repair success.
- **M2.** 55.800/57.900 phút (96,37%), 1.800 protected, 54.000 mutable, thiếu 2.100 phút. Capacity 186.300 phút. 120/120 vector bằng W5. Bốn chiến lược AI mô phỏng đạt 44.640/46.320 phút. 915 phiên mutable, trung bình 59,02 phút. C06 đạt 0/2.250 phút buổi tối.
- **M3.** 120/120 SUCCESS theo kịch bản, gồm 96 lượt AI mô phỏng. Không có FAILED, STALE hoặc tình huống cần cứu candidate. Critic 24/24 mỗi cấu hình E3 và E4. HTTP child chồng lấn 0/24 và 24/24, đỉnh 1 và 2. Feedback repair NOT VERIFIED.
- **M4.** PERF-01 đạt 12/12, p50/p95/max 463,50 / 954,20 / 963 ms. E3 experimental 3/3, tương ứng 2.963 / 3.710,90 / 3.794 ms. Không có reject, thiếu draft hoặc vi phạm tại điểm đo harness.
- **M5.** 384/384 HTTP có usage giả lập, 3.072 token vào và 1.152 ra, 360 tool call, 144 delegation và 72 repair. Hiệu suất token trong CSV chỉ kiểm tra công thức trên fixture. Không áp giá Sol.
- **M6.** 120/120 receipt và trace khớp theo witness, 0 stale, 0 trùng ACTIVE, 240 lượt đọc chéo bị từ chối. Không thấy vi phạm trong bộ đếm đã đo.

![Phân vị backend](latency.svg)

[Hình độ trễ · SVG](latency.svg) · [PNG 2400 × 1320](latency.png)

## 3. Chênh lệch ghép cặp

Trừ từng cặp trước khi lấy trung vị. Dùng cùng fixture, repetition, snapshot và cùng tài khoản trong live. So với E0 theo cùng đợt chạy dù E0 không gọi model. E4−E3 đối chiếu cùng policy multi-agent. Không ghép live với offline.

| Cặp | Live n thời gian / phút / token | Live Δ ms | Live Δ token | Offline n mỗi chỉ số | Offline Δ ms | Offline Δ token |
|---|---:|---:|---:|---:|---:|---:|
| E1−E0 | 24 / 24 / 24 | +3.945,5 | +2.985,5 | 24 | +10,024 | +11 |
| E2−E0 | 24 / 21 / 22 | +13.501 | +4.031,5 | 24 | +33,073 | +33 |
| E3−E0 | 23 / 23 / 23 | +28.419 | +7.176 | 24 | +2.075,020 | +66 |
| E4−E0 | 23 / 23 / 23 | +26.525 | +7.168 | 24 | +64,533 | +66 |
| E4−E3 | 24 / 24 / 24 | −518,5 | +4 | 24 | −2.013,480 | 0 |

Trung vị chênh lệch phút phân bổ bằng 0 trên mọi cặp có dữ liệu. Hai cặp C01 lần 3 khác tài khoản bị loại ở E3−E0 và E4−E0. E4 nhanh hơn E3 trong 14/24 cặp live, khoảng chênh lệch từ −4,425 đến +14,296 giây. Offline E4 nhanh hơn ở 24/24 cặp theo kịch bản. Không đủ căn cứ gán thay đổi thời gian cho song song hóa.

![Chênh lệch theo workload](paired.svg)

[Hình ghép cặp · SVG](paired.svg) · [PNG 2400 × 1320](paired.png)

## 4. Giới hạn chung và cách đọc

- E2 dùng prompt w6.3-single-agent-v1 ở offline và w6.3-single-agent-v3 ở live. Offline có 24 lượt đối số tool sai theo kịch bản E2. Không quy chênh lệch giữa hai nhóm cho một thay đổi riêng lẻ. Cột promptVersion và trace trong bảng từng ô giúp phân biệt điều kiện đo.

- Phân vị dùng h = 1 + (n−1)p và nội suy tuyến tính. Live dùng elapsedMillis của terminal, offline dùng elapsedMs của ledger để tái lập bảng paired gốc. postCompute là phần dư sau queue và compute. Finalization theo timestamp chính xác UNAVAILABLE. UI đo từ click tới hiển thị. Không gộp E3 experimental vào PERF-01.
- Demand bằng tổng max(0, effort − actual − reserved). Capacity tính phút trống trong khung 08–22 giờ sau cutoff, busy, protected và khoảng đệm, có áp trần ngày. Vector theo deadline tăng, importance giảm rồi ID tăng. PPM tính trên phút mutable có sở thích. [Mã tính chất lượng](../../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W11ProductWitness.java).
- Cả hai nhóm chưa chứng minh đầy đủ rào transaction, mở compute, late acceptance, toàn bộ giới hạn child, truy cập trái quyền và marker rò dữ liệu. Timeout recovery và transport cancellation không được thử ở hai mẫu Product. Không suy ra 0 vi phạm từ bằng chứng thiếu. Kênh billing và số lần gửi vật lý upstream NOT VERIFIED.
- [Ngoại lệ L03 và quyết định đổi tài khoản](../../../dev-plan/W11-e2e-evaluation/minor-adr.md#w11-t07-01--quyết-định-mở-t07-sol) chỉ mở T07. T06 vẫn FAIL phục hồi ngay 0/3. Matched DEFERRED, Ollama NOT RUN, capability NOT VERIFIED, Gate D NOT VERIFIED. Không thay đổi mặc định hay deadline 55/60 giây.
