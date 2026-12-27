# AC · Điều kiện nghiệm thu đề xuất

[Chỉ mục W11](../W11-e2e-evaluation.md)

Đối chiếu [phạm vi](requirements.md), [oracle và metric gốc](../../../approved-application-docs/system-design/07-evaluation-strategy.md), [thiết kế](detail-design.md) và [các bước T00–T09](test-plan-report.md).

| ID | Điều kiện để kết luận đạt | Kiểm tra |
|---|---|---|
| AC01 | Manifest khóa trước chạy. Dựng lại cùng hash và expected properties ở DB sạch. Mọi ô dự kiến có trạng thái, kể cả skipped và lần chạy lại. | T00–01 |
| AC02 | Toàn bộ E01–30 và ca tích hợp bắt buộc có kết quả đối chiếu độc lập. 100% draft tự động công bố hợp lệ trên mẫu khác rỗng ở từng strategy. Số draft sai lộ ra trên tất cả attempts bằng 0. Oracle phát hiện từng mutation sai. | T01–04, T07 |
| AC03 | Hành trình thật đi từ hồ sơ đến Apply sau Replan, reload khớp revision. Không có Apply ngầm, ghi trùng hoặc mất dữ liệu. 100% protected cần giữ trên replan thành công giữ nguyên. Mọi ca progress khớp số phút và số check-in. | T02–04 |
| AC04 | Không có truy cập trái owner thành công hoặc lộ ID, PII hay prompt thô trong các kênh đã định. Tất cả kênh bắt buộc có capture. Không có truy vấn trực tiếp từ service. | T03, T09 |
| AC05 | Các tình huống fault cho kết quả đúng loại, không nhận late result, không vượt giới hạn hoặc publish quá hạn. Có demo offline qua UI, nguồn hiển thị đúng và Apply riêng. | T02, T06, T08 |
| AC06 | Đủ E0–E4 theo từng budget đã chốt, ít nhất ba lượt mỗi ô live bắt buộc, có delegation thật và overlap dương ở ca song song. Đối soát từng run, phân biệt raw AI, sản phẩm và kiến trúc. Không đòi E4 thắng E3. | T06–07 |
| AC07 | Đối chiếu từng NFR theo bảng T05, gồm thời gian click→render, lý do đã lọc và dữ kiện làm căn cứ. Ghi mọi vi phạm, thiếu mẫu hoặc kênh chưa đo. USAB-01 cần bằng chứng trực tiếp về thời gian của sinh viên để kết luận PASS. | T03–09 |
| AC08 | Ma trận cuối truy được từng MUST, SHOULD, BR, NFR, gate và quyết định đến run, artifact, expected/actual cùng kết luận. Hồi quy trên bản cuối, ghi rõ skip và lỗi tồn. | T09 |

**Quy tắc kết luận.** [Gate D](../../../approved-application-docs/system-design/06-implementation-roadmap.md) chỉ đề nghị PASS khi Gate A, B v2, C có bằng chứng phù hợp, mọi MUST và 10 NFR đạt, SHOULD thiếu đã ghi và xử lý theo quyết định owner. Có vi phạm bắt buộc thì FAIL. Nếu chưa thấy vi phạm nhưng thiếu bằng chứng cần thiết thì NOT VERIFIED. Dừng lượt chạy có nguy cơ lộ dữ liệu hoặc publish sai, giữ bản tái hiện đã lọc và kiểm lại sau sửa. Hoàn thành báo cáo vẫn có thể kết luận Gate D chưa đạt.
