# Báo cáo review nền tảng StudyFlow

Ngày kiểm chứng 13/12/2026 (Asia/Bangkok). Baseline `9f709f707c5cba63b454e6b6ffbea7530607d4f0` là HEAD của `main` khi bắt đầu. Working tree ban đầu sạch. Kết quả nằm trên nhánh `fix/frontend-foundation-review`.

## A. Tóm tắt

Frontend giữ layout, token thiết kế và các luồng demo tiếng Việt. Chế độ API bảo vệ các route học tập và xác thực phiên với Spring Boot. Chế độ mô phỏng chỉ chạy khi bật rõ ràng trên Vite dev server. Bản nháp mô phỏng thêm phiên theo tuần được chọn, giữ kế hoạch đang áp dụng qua các thao tác tạo, hủy và duyệt. Check-in tính lại Remaining Effort từ dữ liệu tiến độ. Các form chỉnh lịch và gợi ý khung thay thế dùng chung bộ kiểm tra.

## B. Kết quả từng finding

| ID | Mức | Trạng thái | Nguyên nhân đã xác nhận | Thay đổi | Bằng chứng |
|---|---|---|---|---|---|
| F01 | P1 | FIXED | Apply dựng lại kế hoạch từ các phiên hoàn thành/đã khóa và phiên mới, làm mất phiên khác. | Áp dụng nguyên tử changeset chỉ thêm, giữ toàn bộ phiên đang có, từ chối ID/khung trùng và revision cũ. Diff sinh từ danh sách phiên sẽ thêm. | `planDomain.spec.ts`, `planStore.spec.ts` |
| F02 | P1 | FIXED | Chỉ kiểm tra lịch bận định kỳ, các lựa chọn thay thế cố định. | Dùng khoảng thời gian nửa mở `[start, end)` cho lịch bận, ngoại lệ theo giờ, bận cả ngày và chồng phiên. Kiểm tra lại khi chọn gợi ý và tại store. Chỉ ghi đè lịch bận định kỳ nếu người dùng xác nhận đúng các khung đang xung đột. | `scheduleValidation.spec.ts`, `WeeklyCalendarView.spec.ts`, `planStore.spec.ts` |
| F03 | P1 | FIXED | Cộng/trừ vào Remaining Effort đã bị chặn ở 0 và giữ nhầm trạng thái hoàn thành. | Tính lại từ ước lượng, baseline và check-in mới nhất theo phiên. Check-in lặp cùng giá trị giữ nguyên tiến độ, correction có lịch sử riêng, xóa/chuyển phiên chưa học giữ nguyên effort. | `progressDomain.spec.ts`, `planStore.spec.ts` |
| F04 | P1 | FIXED | Route nghiệp vụ không kiểm tra phiên. | Khai báo route công khai/được bảo vệ, xác thực phiên trước khi truy cập, chỉ khôi phục đích nội bộ hợp lệ. UI Kit chỉ tồn tại ở môi trường phát triển và chỉ truy cập khi bật mock. | `authStore.spec.ts`, `appShell.spec.ts`, kiểm tra bundle |
| F05 | P1 | FIXED | Logout giữ lại workspace và không hủy kết quả chờ. | Xóa profile, môn học, task, lịch bận, ngoại lệ, phiên, bản nháp và lịch sử khi phiên mất hiệu lực hoặc đổi tài khoản. Bỏ qua yêu cầu cũ theo generation và token. | `authStore.spec.ts`, `planStore.spec.ts` |
| F06 | P2 | FIXED | Có token được coi như đã xác thực; lỗi mạng và 401 bị xử lý giống nhau. | Thêm trạng thái xác thực, đối chiếu DTO thành công, chuẩn hóa lỗi, giữ field errors, thử lại với lỗi mạng/5xx và thu hồi JWT qua hợp đồng hiện hành. Đăng nhập sai không làm hết phiên toàn cục. | `authApi.spec.ts`, `authStore.spec.ts`, smoke HTTP Spring Boot |
| F07 | P2 | FIXED | Một store chứa cả dữ liệu mẫu, nghiệp vụ và trạng thái màn hình. | Tách `academicStore`, `availabilityStore`, fixture, adapter và các hàm thuần. `planStore` điều phối lịch và check-in, đồng thời giữ giao diện dữ liệu cho các view hiện có. | `academicStore.ts`, `availabilityStore.ts`, `mocks/`, kiểm tra bundle |
| F08 | P2 | FIXED | Thứ nhập độc lập với ngày, giờ lỗi bị ép thành thời lượng hợp lệ. | Lấy thứ từ ngày cục bộ. Kiểm tra giờ bắt đầu/kết thúc và khoảng 30–180 phút theo BR-PLAN-003. Thời lượng mong muốn 30–120 phút vẫn là thiết lập riêng. | `scheduleValidation.spec.ts`, `localDate.spec.ts` |
| F09 | P2 | FIXED | Planner có danh sách tuần cố định, store bỏ qua lựa chọn. | Chọn tuần ISO hiện tại hoặc liền kề, tạo theo ngày của tuần đó, hỗ trợ điều hướng lịch và bỏ qua yêu cầu cũ hoặc bị hủy. | `PlannerView.spec.ts`, `planStore.spec.ts`, Chrome |
| F10 | P2 | FIXED | Baseline chủ yếu kiểm tra hiển thị và sự kiện component. | Bổ sung 34 ca unit/tích hợp cho lịch, bản nháp, tiến độ, route guard và HTTP. Giữ 13 ca baseline, cấu hình mock rõ trong test AppShell. | `npm run test`, 47/47 PASS |

## C. Kiến trúc và quyết định

- `academicStore` sở hữu hồ sơ, môn học và task. `availabilityStore` sở hữu các khoảng bận. `planStore` sở hữu phiên học, bản nháp, revision và lịch sử cục bộ. `authStore` gọi một điểm reset của `planStore` để xóa workspace khi phiên hoặc tài khoản thay đổi.
- `mocks/fixtures` chứa dữ liệu minh họa. Adapter chọn trong các giờ mẫu và kiểm tra ràng buộc theo lịch cục bộ. Phiên kết thúc trước deadline, tuân theo giới hạn ngày và khoảng nghỉ 15 phút với đề xuất tự động. Chỉnh tay cho phép hai phiên liền kề.
- Trong demo, sửa check-in thay thế giá trị hiện tại và thêm sự kiện lịch sử. Hộp thoại lịch chặn sửa/xóa phiên đã check-in vì hợp đồng chưa quy định cách sửa lịch sau khi ghi nhận tiến độ. Các ngoại lệ theo ngày và xung đột giữa phiên học được coi là ràng buộc cứng. Ngoại lệ ghi đè trong BR-USER-003 áp dụng với lịch bận định kỳ.
- Kiểm tra liên quan còn gồm bỏ ngày mặc định năm 2026 ở form, chỉ lưu hồ sơ khi submit hợp lệ, bỏ số phút rảnh mẫu khỏi lịch tuần, thêm focus/Tab/Escape cho dialog. Các cơ chế này dùng chứng cứ cục bộ và không thay đổi hợp đồng Spring Boot.

## D. Kiểm chứng

| Kiểm tra | Kết quả | Chi tiết |
|---|---|---|
| Baseline từ `FE/` | PASS | `npm ci`, `npm run type-check`, `npm run test` và `npm run build`. 3 file test, 13 ca. |
| `npm ci` | PASS | Cài được 159 package. Audit toàn cây báo 8 moderate và 2 critical, đã xuất hiện ở baseline. |
| `npm run type-check` | PASS | Kiểm tra Vue và TypeScript. |
| `npm run test` | PASS | 12 file, 47 ca, 0 fail. Một số lượt tích hợp trung gian lỗi do cấu hình mock của AppShell, kỳ vọng chuỗi UI cũ và `Array.at` ngoài target TypeScript. Đã sửa và chạy lại các cổng tương ứng. |
| `npm run build` | PASS | Build Vite. Với `VITE_STUDYFLOW_MODE=mock` khi build production, probe bundle xác nhận fixture và chunk UI Kit không được đóng gói. |
| `npm audit --omit=dev --json` | PASS | Báo 0 advisory trong dependency production tại thời điểm chạy. |
| Kiểm tra lint/format | NOT APPLICABLE | `package.json` và cấu hình frontend hiện hành không khai báo lệnh lint/format. `git diff --check` PASS. |
| Smoke HTTP thật | PASS | MySQL 8.4 kiểm thử và Spring Boot local. Health `UP` trực tiếp và qua Vite proxy. `register` 201, `login` 200, `account` 200, `logout` 204, `account` với token đã thu hồi 401. Một tài khoản ngẫu nhiên được tạo trong database kiểm thử cục bộ. |
| Chrome localhost mock | PASS một phần | Thấy nhãn mô phỏng, đổi từ tuần 07–13/12 sang 14–20/12 và tạo bản nháp mẫu. |
| Chrome áp dụng, sửa lịch, check-in và auth qua UI | NOT VERIFIED | Công cụ bị gián đoạn khi xác minh các thao tác sau tạo bản nháp. Vitest xác nhận Apply, revalidation, check-in và guard. HTTP smoke xác nhận hợp đồng auth riêng. |
| API nghiệp vụ thật, CI từ xa | NOT VERIFIED | Checkout hiện có API auth, chưa có API planning/progress tương ứng. Các commit chỉ nằm ở local. |

## E. Giới hạn còn lại

- **Demo.** Session và lịch sử trong bộ nhớ. Adapter minh họa việc duyệt và thêm phiên, với số lượng khung cố định. Các chức năng AI, tính sức chứa cả tuần và tái tối ưu lịch cần hợp đồng và triển khai backend riêng.
- **Backend.** Cần API đọc/ghi workspace, version/kiểm tra bản nháp cũ, định danh phiên và audit bền vững. Quyền trên dữ liệu và kiểm tra ràng buộc có hiệu lực phải ở server. Token hiện lưu ở `localStorage`, với giới hạn và cách thu hồi mô tả trong README.
- **Quyết định sản phẩm.** Cần thống nhất sửa/xóa phiên đã check-in, quyền sửa bản ghi tiến độ trong hệ thống thật và múi giờ chuẩn của dữ liệu lịch khi triển khai hợp đồng.
- **Kiểm chứng.** Luồng giao diện thật và phần cuối của demo chưa có smoke browser hoàn chỉnh. Các cảnh báo dependency dev được ghi nhận từ baseline và nằm ngoài phạm vi refactor.

## F. Git

- Nhánh `fix/frontend-foundation-review` được tạo từ `9f709f7`. Commit triển khai và test là `a4c89af`. Các thay đổi giới hạn trong `FE/`. Có thể xem danh sách đầy đủ bằng `git diff --name-status 9f709f7..HEAD -- FE` và các commit bằng `git log --oneline 9f709f7..HEAD`.
- Nhóm file thay đổi gồm router/app shell và luồng auth, store/fixture/adapter và ràng buộc lịch, các view/hộp thoại liên quan, test hồi quy, `.env.example` và tài liệu frontend.
- Commit cục bộ theo Conventional Commits. Nhánh `main` và trạng thái Git từ xa giữ nguyên.

## G. Kết luận

**READY WITH KNOWN LIMITATIONS.** Nền tảng demo và xác thực đã qua các cổng build, type-check và hồi quy. Chế độ API xác thực thật và hiển thị trạng thái chờ API nghiệp vụ. Tích hợp lịch và tiến độ end-to-end phụ thuộc vào hợp đồng backend và một lượt smoke browser hoàn chỉnh.
