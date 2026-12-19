# EduMate / StudyFlow Frontend (`FE/`)

Frontend Vue 3, TypeScript, Vite, Pinia và Vue Router theo hệ thống thiết kế StudyFlow. Xem [DESIGN.md](../DESIGN.md) và [báo cáo review nền tảng](FOUNDATION-REVIEW.md).

## Chạy cục bộ

```bash
cd FE
npm ci
cp .env.example .env
npm run dev
```

`api` là chế độ mặc định. Vite chuyển tiếp `/api` đến `http://localhost:8080`. Các route nghiệp vụ yêu cầu phiên đã được xác thực. Các endpoint xác thực dùng tiền tố `/api/v1/auth` với `POST /register`, `POST /login`, `GET /account`, `POST /refresh` và `POST /logout`.

Đặt `VITE_STUDYFLOW_MODE=mock` trong `FE/.env.local` rồi khởi động lại Vite để mở bản demo và `/ui-kit`. Chế độ này chỉ hoạt động trên Vite dev server. Dữ liệu mô phỏng nằm trong bộ nhớ của tab và được khởi tạo lại khi tải trang. Bản build production luôn dùng chế độ API. Máy chủ production cần chuyển tiếp `/api` đến Spring Boot và dùng SPA fallback cho route frontend. Nếu gọi trực tiếp từ một origin khác, cấu hình `CORS_ALLOWED_ORIGINS` tại backend.

## Kiến trúc

- `academicStore` sở hữu hồ sơ, môn học và công việc. `availabilityStore` sở hữu lịch bận định kỳ và ngoại lệ theo ngày. `planStore` điều phối phiên học, bản nháp, lịch sử check-in và nhật ký ghi đè cục bộ.
- `mocks/fixtures` chứa dữ liệu theo tuần hiện tại. `mocks/adapters/demoPlanner.ts` chọn trong các khung minh họa và lọc theo ràng buộc lịch. Bản nháp mô phỏng chỉ thêm phiên. `basePlanVersion` là revision cục bộ để kiểm tra thao tác đang xem đã cũ hay chưa. Backend sẽ cấp version có thẩm quyền khi có hợp đồng API lập kế hoạch.
- Ngày lịch dùng `YYYY-MM-DD`, giờ dùng `HH:mm`, tuần bắt đầu thứ Hai. Trình duyệt diễn giải ngày giờ theo múi giờ cục bộ. Backend sẽ quyết định múi giờ và giá trị nghiệp vụ khi tích hợp hợp đồng chính thức.
- `authStore` xác thực lại JWT đã lưu qua `/auth/account`. Khi lớp xác thực từ chối access token, HTTP client gọi `POST /auth/refresh` một lần cho các request đang chờ và gửi lại từng request một lần. Một lần gia hạn giữ nguyên trạng thái nhập liệu. Nếu refresh bị từ chối, frontend xóa phiên và đưa người dùng về đăng nhập. Lỗi mạng hoặc 5xx khi refresh cho phép thử lại.
- Access token vẫn được lưu trong `localStorage` và có thể bị đọc nếu origin xảy ra XSS. Refresh token nằm trong cookie `HttpOnly` do backend cấp. Phiên được gia hạn tối đa đến thời hạn ban đầu, mặc định 7 ngày. Phiên cũ trước khi triển khai cần đăng nhập lại khi access token hết hạn. Đăng xuất xóa trạng thái cục bộ và thu hồi phiên ở backend khi request đến được máy chủ.

## Kiểm tra

```bash
npm run type-check
npm run test
npm run build
```
