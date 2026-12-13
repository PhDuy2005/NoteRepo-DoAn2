# EduMate / StudyFlow Frontend (`FE/`)

Frontend Vue 3, TypeScript, Vite, Pinia và Vue Router theo hệ thống thiết kế StudyFlow. Xem [DESIGN.md](../DESIGN.md) và [báo cáo review nền tảng](FOUNDATION-REVIEW.md).

## Chạy cục bộ

```bash
cd FE
npm ci
cp .env.example .env
npm run dev
```

`api` là chế độ mặc định. Vite chuyển tiếp `/api` đến `http://localhost:8080`. Các route nghiệp vụ yêu cầu phiên đã được xác thực. Khi đăng nhập, giao diện hiển thị trạng thái chờ tích hợp API dữ liệu học tập. Các endpoint hiện dùng là `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /api/v1/auth/account` và `POST /api/v1/auth/logout`.

Đặt `VITE_STUDYFLOW_MODE=mock` trong `FE/.env.local` rồi khởi động lại Vite để mở bản demo và `/ui-kit`. Chế độ này chỉ hoạt động trên Vite dev server. Dữ liệu mô phỏng nằm trong bộ nhớ của tab và được khởi tạo lại khi tải trang. Bản build production luôn dùng chế độ API. Máy chủ production cần chuyển tiếp `/api` đến Spring Boot và dùng SPA fallback cho route frontend. Nếu gọi trực tiếp từ một origin khác, cấu hình `CORS_ALLOWED_ORIGINS` tại backend.

## Kiến trúc

- `academicStore` sở hữu hồ sơ, môn học và công việc. `availabilityStore` sở hữu lịch bận định kỳ và ngoại lệ theo ngày. `planStore` điều phối phiên học, bản nháp, lịch sử check-in và nhật ký ghi đè cục bộ.
- `mocks/fixtures` chứa dữ liệu theo tuần hiện tại. `mocks/adapters/demoPlanner.ts` chọn trong các khung minh họa và lọc theo ràng buộc lịch. Bản nháp mô phỏng chỉ thêm phiên. `basePlanVersion` là revision cục bộ để kiểm tra thao tác đang xem đã cũ hay chưa. Backend sẽ cấp version có thẩm quyền khi có hợp đồng API lập kế hoạch.
- Ngày lịch dùng `YYYY-MM-DD`, giờ dùng `HH:mm`, tuần bắt đầu thứ Hai. Trình duyệt diễn giải ngày giờ theo múi giờ cục bộ. Backend sẽ quyết định múi giờ và giá trị nghiệp vụ khi tích hợp hợp đồng chính thức.
- `authStore` xác thực lại JWT đã lưu qua `/auth/account`. Lỗi mạng/5xx cho phép thử lại. HTTP 401 từ request có token hiện hành đưa phiên về chưa đăng nhập và xóa dữ liệu học tập. Đăng xuất xóa trạng thái cục bộ ngay và gửi yêu cầu thu hồi token đến backend.
- JWT tiếp tục được lưu trong `localStorage` theo hợp đồng hiện hành và có thể bị đọc nếu origin xảy ra XSS. Khi đăng xuất gặp lỗi mạng, token còn hiệu lực ở backend tới lúc hết hạn hoặc bị thu hồi. Backend hiện cấp access token, với TTL mặc định 15 phút. Hợp đồng hiện hành chưa có refresh token hoặc phiên cookie.

## Kiểm tra

```bash
npm run type-check
npm run test
npm run build
```
