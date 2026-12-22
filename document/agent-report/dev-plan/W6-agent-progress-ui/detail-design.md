# Theo dõi agent tạo lịch · Detail Design

[Chỉ mục](../W6-agent-progress-ui.md)

## 1. Trải nghiệm đề xuất · R1, R3

Theo [UI-01](minor-adr.md), PlanningRunProgress hiển thị trong hộp thoại nổi che lịch. Giữ StateView cho tải dữ liệu ban đầu và Apply.

### Đóng và mở lại · chi tiết tương tác đề xuất

- Khi sinh viên bấm tạo lịch, mở hộp thoại ngay ở trạng thái gửi yêu cầu. Luôn có nút “Đóng” và dòng “Bạn có thể đóng cửa sổ này. Hệ thống vẫn tiếp tục tạo lịch.”
- Nút “Đóng”, Escape hoặc bấm nền chỉ ẩn hộp thoại. PlannerView giữ runId, snapshot và kết nối SSE độc lập với vòng đời hộp thoại. Khóa tạo trùng trong lúc chờ. Người dùng có thể xem lịch đang áp dụng.
- Khi đóng, hiển thị tuần, bước hiện tại và nút “Xem tiến trình” cạnh nút tạo lịch. Mở lại đọc trạng thái mới nhất từ view, không gửi lại POST hoặc tạo thêm kết nối. Sau reload, khôi phục lượt ở trạng thái đóng.
- Nếu lượt kết thúc khi hộp thoại đang đóng, cập nhật ngay dòng trạng thái và hành động xem nháp hoặc phục hồi. Không tự bật lại hộp thoại. Nếu đang mở, giữ hộp thoại cho tới khi người dùng đóng hoặc chọn xem nháp.
- Dùng [useDialogFocus](../../../../FE/src/composables/useDialogFocus.ts), role=dialog, aria-modal=true, aria-labelledby và tabindex=-1. Chặn tương tác nền khi mở, giữ Tab/Shift+Tab trong hộp thoại. Khi đóng trả focus về nút mở hoặc hành động hiện có nếu nút cũ bị khóa. Khi chọn xem nháp chuyển focus đến tiêu đề bản nháp.

### Wireframe khi hai agent cùng làm việc

```text
Đang xếp lịch cho tuần 21–27/12                 [Đóng]
Đang điều chỉnh phương án và rà soát xung đột

 ✓  Chuẩn bị dữ liệu                            Đã xong
 ●  Xây dựng phương án                          Đang làm
    ├ Lập lịch     Đang điều chỉnh các phiên học
    └ Rà soát      Đang kiểm tra phương án trước đó
 ○  Kiểm tra kết quả                            Chờ
 ○  Lưu bản nháp                                Chờ

Tiếp theo, hệ thống sẽ kiểm tra lịch trước khi lưu.
Lịch đang áp dụng vẫn giữ nguyên.
```

Ví dụ chỉ hiện hai dòng con khi cả hai công việc thực sự chạy. Khi đóng vẫn báo tình trạng kết nối cạnh nút “Xem tiến trình”. Trên mobile xếp nhãn trạng thái dưới tiêu đề bước, không cuộn ngang. Dùng danh sách có thứ tự, aria-current=step, một vùng role=status thông báo khi đổi bước. Không đọc heartbeat, không dùng riêng màu hoặc chuyển động để biểu đạt. Tôn trọng prefers-reduced-motion.

### Nội dung theo trạng thái

| Tín hiệu | Tiêu đề hoặc hành động |
|---|---|
| Đang gửi POST | “Đang gửi yêu cầu tạo lịch…” Chưa đánh dấu bước nào xong. |
| QUEUED | “Đang chờ hệ thống bắt đầu”. Không đoán vị trí hàng đợi. |
| RUNNING thiếu chi tiết | “Đang tạo bản nháp”. Ẩn các mốc chưa xác minh. |
| Chuyển dự phòng | “Đang xếp lịch theo quy tắc”. Khi thành công giữ nhãn nguồn thực ở phần xem lại. |
| Luồng gián đoạn | “Đang kết nối lại” cùng bước cuối đã nhận. Hết lượt nối lại thì cho “Tiếp tục theo dõi” cùng run. |
| STALE | “Dữ liệu đã thay đổi”. Cho tải lại dữ liệu rồi chủ động tạo lại. |
| FAILED | “Chưa tạo được bản nháp”. Hiện nguyên nhân an toàn và nút phục hồi tương ứng, không tự gửi POST. |
| SUCCEEDED | “Đã lưu bản nháp. Đang tải để bạn xem lại.” Khi tải đúng revision, hiển thị “Bản nháp đã sẵn sàng” và nút “Xem bản nháp” đóng hộp thoại và đưa tới vùng review. Giữ Apply riêng. |

Nếu tải bản nháp thất bại sau SUCCEEDED, cho “Tải lại bản nháp”. Nếu pointer đã đổi, thông báo có bản mới hơn và tải lịch hiện hành. Không gắn kết quả cũ vào bản khác.

## 2. Mốc backend · R1, R2

Theo [baseline](evidence.md), thêm snapshot progress tùy chọn vào cùng View của POST, GET và SSE event status. Ví dụ minh họa phần bổ sung cho RUNNING:

```json
{"progress":{"seq":7,"phase":"BUILD","completed":["PREPARE"],"activeRoles":["PLANNER","CRITIC"],"activity":"REFINE","fallback":false}}
```

| Mốc | Điểm ghi nhận thực | Điều kiện chuyển |
|---|---|---|
| PREPARE | Claim thành công, bắt đầu capture | Capture và kiểm policy thành công |
| BUILD | Chiến lược bắt đầu execute | Đã có kết quả để đánh giá, hoặc chuyển sang xử lý dự phòng |
| CHECK | Bắt đầu decide | Chỉ đánh dấu xong khi có kết quả hợp lệ. Nếu decide cần dự phòng, quay về BUILD rồi kiểm lại |
| SAVE | Trước publish | Chỉ SUCCEEDED sau commit mới cho phép hiện đã lưu |

Đặt hook tại nhánh thực tế của decide. Nếu không tách được lần kiểm riêng cho dự phòng, gộp BUILD và CHECK của nhánh đó thành “Xếp và kiểm tra lịch theo quy tắc”. Khi quay lại, bỏ dấu hoàn tất của bước đang làm lại. Không phát lại các bước bằng bộ đếm giờ. Không hiển thị phần trăm hoặc ETA.

Chỉ hiện vai trò sau khi job bắt đầu. Supervisor → “Điều phối”, Planner → “Lập lịch”, Critic → “Rà soát”. Gộp các job đang chạy theo vai trò, gỡ từng job khi kết thúc kể cả timeout. REFINE cần có lượt sửa thật. Single Agent hiển thị hoạt động đã xác nhận của một tác nhân. Workflow và thuật toán theo quy tắc dùng nhãn nghiệp vụ, không gán vai trò giả. Chỉ dùng mã enum được phép, không gửi lời suy luận, prompt, tham số tool, nội dung task, token, lỗi thô hoặc tham chiếu nội bộ.

## 3. Lưu trạng thái và đồng bộ · R2, R3

Đề xuất migration bổ sung snapshot mới nhất và seq cho planning_run, cho phép null với run cũ. Chốt số migration sau khi đối chiếu W7/W8. Ghi có điều kiện qua repository interface theo run, owner, quyền xử lý của worker và trạng thái RUNNING. Tuần tự hóa cập nhật cho mỗi run, tăng seq khi thay đổi có nghĩa. Dùng transaction ngắn, không giữ khóa qua cuộc gọi model, không tăng inputVersion. Giới hạn dữ liệu theo số pha và vai trò, không lưu từng token. Lỗi ghi tiến trình không làm thất bại việc tạo lịch. Ghi terminal cùng giao dịch kết thúc, chặn callback muộn.

Sau commit thông báo qua PlanningRunEvents hiện có. Snapshot tự đủ để bỏ qua mốc trung gian bị mất. Trên FE, parse progress riêng, bỏ phần mở rộng sai định dạng nhưng giữ kiểm tra chặt View gốc. Thêm callback nhận từng snapshot vào waitForRun và streamRun, kể cả sau reconnect. Chỉ cập nhật đúng tài khoản, epoch, tuần, runId. Bỏ seq cũ/trùng, terminal luôn ưu tiên, không quay lại RUNNING. Heartbeat chỉ báo kết nối. Khi đổi tài khoản hoặc tuần, abort và xóa trạng thái hiển thị cũ. Giữ cơ chế khôi phục runId hiện có, không thêm polling.

## 4. Trình tự thực hiện sau phê duyệt

1. Chuẩn bị fixture hợp đồng theo [ADR đã duyệt](minor-adr.md). Nối các trạng thái hiện có vào PlannerView để có thể phát hành với BE cũ.
2. Thêm snapshot và kiểm thử vòng đời worker, dự phòng, job song song, GET và SSE trên MySQL. Kiểm tra không thay đổi kết quả hoặc ngân sách tính toán.
3. Nối component Vue có props kiểu hóa và emits cho đóng, mở lại, phục hồi, xem bản nháp. Tái sử dụng BaseButton, AppIcon, FeedbackBanner và token hiện có. View quản lý request và focus.
4. Chạy [ma trận nghiệm thu](test-plan-report.md). Nếu tắt phần chi tiết, giữ nguyên theo dõi trạng thái W6 và quyền Apply.
