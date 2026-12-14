---
name: edumate-browser-visual-test
description: Chạy Playwright trên EduMate để kiểm tra responsive, chụp screenshot trước và sau khi sửa UI, đo overflow, padding, viền, phát hiện nút chồng nhau và xác minh thao tác desktop hoặc mobile. Dùng khi cần bằng chứng từ trình duyệt thực tế, kể cả popup hoặc trang đã đăng nhập.
---

# Kiểm thử giao diện EduMate trên trình duyệt

Đọc AGENTS.md. Chốt route, chế độ API hay mock, trạng thái dữ liệu và thao tác cần kiểm tra. Xác định selector duy nhất cho nội dung đích. Kiểm tra URL cuối và nội dung nhận diện để tránh chụp nhầm trang đăng nhập, màn hình tải hoặc lỗi. Ưu tiên server và fixture test đang có. Không dùng tài khoản thật để tạo dữ liệu thử.

## Chạy nhanh với trang công khai

Từ gốc repo, dùng script dùng chung của [edumate-ui-review](../edumate-ui-review/SKILL.md). CLI cần Node và playwright-core. Nếu module nằm ngoài repo, đặt `NODE_PATH` tới thư mục node_modules tương ứng. Dùng Chromium đã cài cho Playwright hoặc đặt `W2_TEST_CHROME` tới chrome.exe. Không cần thêm dependency vào FE để chạy skill.

```powershell
node -p "require.resolve('playwright-core')"
$out = Join-Path $env:TEMP ("edumate-visual-" + [guid]::NewGuid())
node .agents/skills/edumate-ui-review/scripts/check-layout.cjs http://localhost:5173/login .sf-auth-form "$out"
```

Đổi URL theo server thực tế. Script chụp vùng nhìn thấy ở 320, 375, 768, 1024, 1366 và 1920 px. Mở PNG và đọc `report.json`. Các mảng padding và borders theo thứ tự trên, phải, dưới, trái. Kiểm tra cả innerOverflow dù lệnh thành công. Phân biệt cuộn có chủ đích bên trong lịch hoặc bảng với tràn ngang toàn trang.

## Trang cần đăng nhập hoặc phải thao tác mới thấy

Tái sử dụng page của test local đã đăng nhập bằng dữ liệu mô phỏng. Xem cách tạo context trong `FE/scripts/w2-availability-browser.test.cjs`. Không ghi token, mật khẩu hay storage state vào bằng chứng. Ví dụ dưới đây chạy trong test CommonJS tại `FE/scripts`, với `UI_REVIEW_DIR` trỏ tới thư mục kết quả mới và popup đã mở.

```js
const { checkLayout } = require('../../.agents/skills/edumate-ui-review/scripts/check-layout.cjs');
const assert = require('node:assert/strict');
assert.equal(new URL(page.url()).pathname, '/availability');
const popup = page.locator('.availability-detail');
await popup.waitFor({ state: 'visible' });
const rows = await checkLayout(page, '.availability-detail', process.env.UI_REVIEW_DIR, {
  minPadding: 16,
  controls: 'footer button',
});
assert.equal(rows.length, 6);
assert.ok(rows.every(row => row.controls === 3 && row.innerOverflow === 0));
await page.keyboard.press('Escape');
await popup.waitFor({ state: 'hidden' });
```

Chọn ngưỡng và số nút theo thiết kế đang kiểm tra. `minPadding` áp dụng cho cả bốn cạnh. `controls` là selector tương đối trong phần tử đích, dùng khi có ít nhất hai nút cùng hiển thị. Hàm đo các hình chữ nhật giao nhau, không chứng minh nút bấm được. Dùng click thật hoặc `click({ trial: true })` để phát hiện lớp che. Với Teleport, tìm popup từ page.

Nếu chuyển breakpoint làm mất trạng thái, thiết lập viewport trước rồi mở lại đúng trạng thái ở từng chiều rộng. Truyền `widths: [width]` và thư mục riêng cho từng lần. Khi cần kiểm tra chạm, tạo context với `hasTouch: true` và dùng `tap()`. Ghi rõ mô phỏng viewport hoặc touch, không suy ra kết quả trên thiết bị vật lý.

## Đọc bằng chứng

- Chụp trước và sau với cùng dữ liệu, tuần, mức cuộn, kích thước và trạng thái. Xem bằng mắt các ảnh ở breakpoint có thay đổi. Chụp thêm `locator.screenshot()` khi cần xem cận cảnh. Đối chiếu tên dài, khoảng cách, focus, tương phản và nội dung bị cắt.
- Với thẻ lịch liền nhau, đo `next.top - previous.bottom` trong cùng cột. Với lịch trùng giờ, kiểm tra phân cột theo trục ngang. Lấy ngưỡng từ yêu cầu cụ thể. Kiểm tra riêng khoảng rất ngắn và mốc 24:00 nếu liên quan.
- Với drawer hoặc popup, thử mở, Tab, Escape, khôi phục focus, lỗi nhập liệu và khả năng bấm nút khi có thông báo. Thử kéo hai chiều, đổi ngày hoặc cuộn nếu thuộc phạm vi. Tránh thao tác ghi ngoài fixture được phép.
- Báo PASS, FAIL hoặc NOT RUN cho từng trường hợp, kèm lệnh, route, viewport, số đo, đường dẫn ảnh và giới hạn. Nếu script dừng giữa chừng, kiểm tra số dòng report trước khi kết luận. Không suy rộng visual test thành kiểm chứng API hoặc nghiệp vụ. Chỉ lưu bằng chứng đã lọc dữ liệu cá nhân vào repo khi phù hợp quy trình bàn giao.
