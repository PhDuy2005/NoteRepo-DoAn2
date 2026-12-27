# T11 · Đối chiếu bộ B dành riêng cho owner

Chỉ gửi phiếu đọc. Nguồn mô phỏng từ `D:/e30t09/capture/`, ngày 27/12/2026. Chỉ số mảng bắt đầu từ 0. Tất cả trích nguyên văn đầu ra. Mẫu 03 và 07 đi qua SINGLE_AGENT thật với provider HTTP loopback, lần lượt là rescue PARTIAL/AI sau validate và FALLBACK/RULE_BASED sau lỗi. Các nhánh chiến lược khác dùng matrix fixture. Mẫu 10, 12, 14 từ renderer trực tiếp, 11 và 13 từ GET revision. Mẫu 12 thiếu một hạn, mẫu 14 đủ chứng cứ. Một số câu trùng nhau giữa các nguồn. Giữ riêng từng lượt đọc và không chuyển điểm từ bộ cũ.

| Mẫu | File | Vị trí |
| --- | --- | --- |
| B01 | `WORKFLOW-GENERATE-SUCCESS-corpus.json` | `reads.new-1.text` |
| B02 | `MANUAL-ADD-PATCH-REPLACE-corpus.json` | `reads.replace.text` |
| B03 | `NATIVE-RESCUE-corpus.json` | `reads.new-1.text` |
| B04 | `LEGACY-VALID-corpus.json` | `reads.origin.text` |
| B05 | `MULTI_AGENT-REPLAN-SUCCESS-corpus.json` | `reads.new-0.text` |
| B06 | `F08-MANUAL-LATE-corpus.json` | `reads.copy.text` |
| B07 | `NATIVE-FALLBACK-corpus.json` | `reads.new-0.text` |
| B08 | `SINGLE_AGENT-GENERATE-SUCCESS-corpus.json` | `reads.new-1.text` |
| B09 | `DETERMINISTIC-REPLAN-SUCCESS-corpus.json` | `reads.new-0.text` |
| B10 | `d6-bounds.json` | `[0]` |
| B11 | `SUMMARY-TIED-corpus.json` | `summary.text` |
| B12 | `d6-distribution.json` | `[2]` |
| B13 | `DETERMINISTIC-REPLAN-SUCCESS-corpus.json` | `summary.text` |
| B14 | `d6-distribution.json` | `[0]` |
