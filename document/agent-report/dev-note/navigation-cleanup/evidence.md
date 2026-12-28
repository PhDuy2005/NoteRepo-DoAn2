# Evidence

- Ảnh chụp Chrome từ tài khoản và phản hồi mô phỏng được lưu cục bộ tại `.tmp/evidence/navigation-cleanup/20261228-03/`. Ảnh `calendar-desktop.png` ở 1366 px cho thấy menu 6 mục, tổng kết và liên kết tái lập lịch. Ảnh `calendar-mobile-menu.png` ở 375 px chụp sau khi menu mở hết.
- Bài kiểm tra shell xác nhận các đích chuyển hướng và nội dung Thiết lập ban đầu. Bài kiểm tra Lịch học tuần xác nhận nút tái lập lịch xuất hiện sau khi check-in cập nhật điều kiện và chỉ tải lại kế hoạch một lần. [Shell](../../../../FE/src/__tests__/apiAppShell.spec.ts) · [Lịch học tuần](../../../../FE/src/views/WeeklyCalendarPagination.spec.ts)
