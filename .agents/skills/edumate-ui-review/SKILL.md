---
name: edumate-ui-review
description: Rà soát hoặc sửa giao diện Vue của EduMate khi người dùng yêu cầu review UI, redesign, kiểm tra responsive, khoảng cách, thẻ bị chồng hoặc popup quá chật. Kiểm tra CSS token và bố cục thực tế với Playwright. Dùng cho giao diện đang chạy và mã FE, không dùng để ghi nguồn thiết kế Figma.
---

# Review UI EduMate

Đọc AGENTS.md, kiểm tra git status và xác định route, component, trạng thái dữ liệu trong ảnh hoặc mô tả. Nếu chỉ được hỏi nhận xét, báo phát hiện và phương án. Khi được yêu cầu sửa, giữ nguyên nghiệp vụ, API và thay đổi sẵn có của người dùng.

## Đối chiếu với project

- Tìm route trong `FE/src/router/index.ts`, kiểm tra cả layout cha, `FE/src/styles/base.css`, `tokens.css` và component dùng chung trong `FE/src/components/ui`. Xác nhận chế độ API hay mock trước khi đối chiếu ảnh.
- Từ gốc repo, chạy lệnh dưới đây với các file hoặc thư mục thuộc phạm vi. Bỏ đối số để quét toàn bộ `FE/src`.

```powershell
$scripts = '.agents/skills/edumate-ui-review/scripts'
node "$scripts/check-tokens.cjs" FE/src/components/domain/AvailabilityDetailPopover.vue
```

Script so sánh các tham chiếu CSS tĩnh với khai báo toàn cục và khai báo trong cùng file. Mã thoát 1 báo tên chưa tìm thấy, 2 báo lỗi đầu vào. Kiểm tra lại biến kế thừa từ cha, thư viện, giá trị động và fallback. Khai báo có thể tồn tại ở selector khác nhưng không áp dụng cho phần tử đang xem. Đối chiếu computed style trước khi kết luận. Ưu tiên token đã có, tránh thay đổi toàn bộ theme để sửa một popup.

## Kiểm tra trên trình duyệt

Dùng Playwright của bộ test hiện có. Đặt biến môi trường `NODE_PATH` tới thư mục node_modules có playwright-core nếu cần. Với trang công khai, chạy ví dụ sau từ gốc repo. Thay selector bằng phần tử nhận diện đúng màn hình.

```powershell
$out = Join-Path $env:TEMP ("edumate-ui-" + [guid]::NewGuid())
node "$scripts/check-layout.cjs" http://localhost:5173/login form "$out"
```

CLI dùng Chromium của Playwright hoặc đường dẫn Chrome trong `W2_TEST_CHROME`. Với trang cần đăng nhập, gọi hàm trong test local sau khi có sẵn page và dữ liệu mô phỏng. Ví dụ dưới đây dùng đường dẫn tương đối từ `FE/scripts` khi popup đã mở.

```js
const { checkLayout } = require('../../.agents/skills/edumate-ui-review/scripts/check-layout.cjs');
await checkLayout(page, '.availability-detail', process.env.UI_REVIEW_DIR, {
  widths: [320, 375, 768, 1024, 1366, 1920],
  minPadding: 16,
  controls: 'footer button',
});
```

Chọn ngưỡng theo thiết kế cụ thể. Bỏ minPadding khi chưa xác định ngưỡng. Chỉ truyền controls cho nhóm nút cùng hiển thị và cần tách nhau. Dùng thư mục riêng cho từng trạng thái. Script lưu PNG và report.json, trả lỗi nếu tràn ngang trang, thiếu khoảng đệm đã yêu cầu hoặc nút giao nhau. Xem lại tràn nội bộ vì bảng và lịch có thể chủ đích cuộn. Kiểm tra ảnh thực tế trước khi kết luận, đặc biệt khi đổi breakpoint hoặc popup được Teleport ra body. Không lưu thông tin đăng nhập hoặc ảnh có dữ liệu cá nhân vào repo.

- Xem khoảng cách quanh tiêu đề, hàng dữ liệu, nút, viền và khoảng trống giữa thẻ liền nhau. Phân biệt giao nhau theo nghiệp vụ với lỗi hiển thị. Thử tên dài, dữ liệu rỗng và khoảng giờ ngắn khi liên quan.
- Thử thao tác chính bằng click, bàn phím, Escape, chạm hoặc kéo tùy màn hình. Kiểm tra focus khi đóng, trạng thái tải, lỗi, disabled và khôi phục bản nháp nếu có. Kiểm tra nhãn và thông báo tiếng Việt, độ tương phản và dấu hiệu ngoài màu sắc.
- Sau khi sửa, chạy lại cùng trạng thái và viewport, test liên quan và type-check trong FE. Báo PASS, FAIL hoặc NOT RUN theo bằng chứng, nêu route, kích thước, file sửa, kết quả đo và đường dẫn ảnh. Phân biệt kiểm tra trực quan với kiểm thử nghiệp vụ. Khi cần bàn giao QA theo ticket, dùng edumate-qa-handoff.
