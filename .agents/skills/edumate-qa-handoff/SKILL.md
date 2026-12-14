---
name: edumate-qa-handoff
description: Kiểm chứng và bàn giao một ticket EduMate trong NoteRepo. Dùng khi người dùng giao chạy QA tích hợp, kiểm thử API hoặc browser với MySQL, đối chiếu AC, hay lập dev-note từ kết quả thực thi. Lấy phạm vi và kịch bản từ dev-plan của ticket hiện hành.
---

# EduMate QA và bàn giao

Ví dụ kích hoạt: “Kiểm thử và bàn giao W3”. Đọc `AGENTS.md` và dev-plan của ticket để chọn acceptance criteria (AC), kịch bản, lớp kiểm thử và điều kiện hoàn tất. Đối chiếu `git status` và ghi SHA hoặc phạm vi diff của cây sẽ kiểm thử. Chỉ chạy các lớp kiểm chứng cần cho phạm vi được giao.

## Môi trường và lệnh chạy

- Đối chiếu cấu hình hiện hành ở [backend CI](../../../.github/workflows/backend-ci.yml), [backend README](../../../BE/EduMate/EduMate/README.md) và [FE package.json](../../../FE/package.json). Với full gate trên Windows, chạy `.\gradlew.bat --no-daemon clean check bootJar` từ `BE/EduMate/EduMate`. Từ `FE`, dùng `npm.cmd ci`, `npm.cmd run type-check`, `npm.cmd test` và `npm.cmd run build`. Ghi lệnh thực tế nếu CI, hệ điều hành hoặc phạm vi ticket dùng lệnh khác.
- Trước suite có dọn fixture, xác minh host, port và catalog từ **kết nối datasource Spring thực tế**, so với đích DB kiểm thử dự kiến. `DB_URL` trong shell chưa đủ vì cấu hình Spring có thể bị ghi đè. Kiểm tra guard hiện hành của repo. Nếu chưa xác nhận được DB cô lập hoặc đích không khớp, dừng phần có ghi hay dọn dữ liệu và ghi blocker cụ thể.
- Tách schema suite có cleanup khỏi schema app browser. Khi kiểm tra Flyway upgrade, dùng schema thử nghiệm riêng có migration và fixture ở phiên bản cũ. Theo phạm vi ticket, kiểm tra cả schema trống và đường nâng cấp có dữ liệu. Tạo dữ liệu qua API thật khi phù hợp. Dùng tài khoản giả lập, email `example.invalid` nếu API nhận email, credential lấy từ môi trường.
- Browser E2E chỉ được ghi PASS khi browser thực sự đi qua frontend và backend của cây đang kiểm tra, với datasource đã xác minh. Kiểm tra health, base URL và chế độ API trước khi chạy. Tách kết quả component/mock khỏi browser/API thực tế. Với phản hồi muộn, ghi rõ browser đã nhận phản hồi hay route đã hủy request.

## Bằng chứng và tiêu chí bàn giao

1. Lập bảng theo test ID và AC. Với mỗi ca, ghi môi trường, lệnh hoặc bước thực hiện, đầu vào, kỳ vọng, kết quả thực tế, `PASS` / `FAIL` / `NOT RUN` và đường dẫn bằng chứng. Ghi lý do cho `NOT RUN`. Tách unit, integration, HTTP, DB trực tiếp, browser và source review. Giữ số đếm theo từng suite khi nhiều suite kiểm tra cùng hành vi.
2. Ghi trạng thái từng quality gate và exit code của lệnh tổng. Bộ test có thể PASS trong khi full gate FAIL ở Checkstyle hoặc PMD. Với Java, kiểm tra truy vấn runtime và khóa nằm trong repository interface theo `AGENTS.md`. Giữ AC liên quan ở trạng thái chờ nếu boundary này đang vi phạm.
3. Gắn kết quả với cây code đã chạy. Khi phát hiện lỗi, ghi bằng chứng ban đầu, tác động, bản sửa và lượt retest. Chạy lại phần bị ảnh hưởng trên cây sau sửa. Ghi nhận rõ khi một lần chạy dùng artifact cũ hoặc chỉ tái kiểm một phần.
4. Giữ báo cáo máy, log và screenshot đủ để đối chiếu kết quả. Chỉ đưa bản đã loại credential, token và dữ liệu cá nhân vào bằng chứng chia sẻ. Ghi rõ test harness, phiên bản runtime và nơi lưu artifact khi cần tái hiện.
5. Khi có bằng chứng mới, ghi kết quả vào `document/agent-report/dev-note/` theo cấu trúc và liên kết trong `AGENTS.md`. Để dev-plan giữ phạm vi và kịch bản dự kiến, dẫn tới Test Report thực tế. Báo riêng thiếu sót, quyết định owner còn mở và trạng thái nghiệm thu của người dùng.
