---
name: edumate-component-development
description: Tạo, tách, tái sử dụng hoặc refactor component Vue 3 và triển khai redesign trong FE EduMate theo quy ước StudyFlow. Dùng khi cần sửa mã giao diện, bao gồm form, drawer, popup, lịch và test component. Khi chỉ cần nhận xét UI, dùng edumate-ui-review.
---

# Phát triển component EduMate

Đọc AGENTS.md và kiểm tra git status, kể cả file chưa được theo dõi. Xác định route trong `FE/src/router/index.ts`, layout cha trong `FE/src/App.vue` và nhánh API hoặc mock trong `FE/src/config/runtimeMode.ts`. Theo dõi luồng dữ liệu từ View tới store, service và test hiện hữu. Khi redesign, giữ nghiệp vụ, hợp đồng API và các thay đổi sẵn có ngoài phạm vi.

## Chọn nơi triển khai

| Trách nhiệm | Nơi kiểm tra trước |
| --- | --- |
| Điều khiển dùng chung, trạng thái hiển thị, xác nhận | `FE/src/components/ui/index.ts`, `BaseButton`, `BaseTextField`, `BaseSelect`, `FeedbackBanner`, `StateView`, `ConfirmationDialog` |
| Nội dung và tương tác riêng của nghiệp vụ | Tìm cả file trực tiếp trong `FE/src/components/domain/` vì index chỉ xuất một phần. Xem `CourseForm.vue` cho form có model do cha quản lý. |
| Điều phối chọn bản ghi, tải dữ liệu, gọi action và xử lý kết quả | `FE/src/views/` và store Pinia liên quan. Tái sử dụng service đang có. |

Tìm các nơi đang dùng component trước khi sửa props hoặc CSS dùng chung. Chỉ mở rộng component chung khi các nơi sử dụng có cùng ngữ nghĩa. Nếu thay đổi chỉ dành cho một màn hình, ưu tiên slot, variant có sẵn hoặc component nghiệp vụ. Theo cách import và tổ chức test của các file gần nhất.

Khi một màn hình có cả thao tác tạo/sửa và xem chi tiết bản ghi, tham khảo pattern Availability: form mở trong drawer trượt từ bên phải (`AvailabilityFormDrawer.vue`), chi tiết mở trong popup riêng (`AvailabilityDetailPopover.vue`). Giữ danh sách phía sau drawer/popup và giữ focus, Escape, nút đóng, click backdrop theo component tương ứng; không đặt form tạo hoặc nội dung chi tiết dài trực tiếp trong thẻ danh sách.

## Hợp đồng và tương tác

- Dùng Vue SFC với `<script setup lang="ts">`, props và emits có kiểu. Với model dạng object, emit bản mới qua `update:modelValue`. Nếu cần bản nháp riêng, xác định rõ lúc mở, đổi bản ghi, hủy, đóng tạm và lưu. Tránh reset khi cha render lại. Không để dữ liệu của tài khoản trước xuất hiện sau khi chuyển tài khoản.
- Kiểm tra kiểu thực tế tại ranh giới form. `BaseSelect` nhận option có value số hoặc chuỗi nhưng emit chuỗi. Chuyển kiểu theo DTO trước khi gửi. `BaseButton` mặc định là button, đặt `type="submit"` cho nút lưu và dùng một đường submit. Dùng prop loading khi đang gửi và slot icon cho `AppIcon`.
- Dùng token có thật trong `FE/src/styles/tokens.css`, kiểm tra reset trong `base.css`. Tránh selector rộng ghi đè style nút con. Giữ tiếng Việt nhất quán ở nhãn, lỗi, xác nhận và accessible name.
- Với dialog, xem `FE/src/composables/useDialogFocus.ts`. Kiểm tra focus ban đầu, Tab, Escape, trả focus và vị trí Teleport. Khi lỗi hoặc mất phản hồi, bảo đảm người dùng thao tác được với nút phục hồi. Giữ cơ chế retry, xác nhận xung đột và chống gửi lặp nếu luồng hiện tại có hỗ trợ.

## Kiểm chứng

Giữ các tình huống hồi quy cũ khi đổi selector. Dùng Vue Test Utils thao tác qua điều khiển thật để kiểm tra nhập liệu, thông báo lỗi, payload, trạng thái disabled, hủy và lưu. Khi stub Teleport, kiểm tra lại popup trên trình duyệt. Với component dùng chung, chạy cả test của các nơi sử dụng bị ảnh hưởng.

Ví dụ từ gốc repo, thay đường dẫn bằng component và spec đang sửa.

```powershell
node .agents/skills/edumate-ui-review/scripts/check-tokens.cjs FE/src/components/domain/AvailabilityFormDrawer.vue
Push-Location FE
try {
  npm.cmd test -- src/components/domain/AvailabilityFormDrawer.spec.ts
  npm.cmd run type-check
} finally { Pop-Location }
```

Với thay đổi rộng, chạy riêng `npm.cmd test` và `npm.cmd run build` trong FE. Kiểm tra giao diện đã render theo [edumate-browser-visual-test](../edumate-browser-visual-test/SKILL.md) khi có thay đổi bố cục hoặc tương tác. Báo file, lý do, lệnh thực sự chạy, kết quả và phần chưa xác minh.
