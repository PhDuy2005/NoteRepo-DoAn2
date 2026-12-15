# Evidence

Final documentation check:15 Markdown resource-link sets PASS, `git diff --check` exit0 (có LF/CRLF warnings);37 source hashes vẫn khớp sau hoàn thiện Markdown. Một script sửa Markdown từng làm hỏng ký tự ở4 file requirements/detail-design; đã viết lại đúng nội dung theo scope/decisions được duyệt và kiểm link lần nữa. Không đụng application source hoặc thay evidence runtime trong bước sửa tài liệu.

**Hiện hành:** local verification complete, T07 bổ sung owner cho hoãn. [Test Report](test-plan-report.md), [source manifest](source-sha256.txt) và [EXPLAIN](explain-mysql-8f39e97902.txt) là bằng chứng cuối. Root đã đối chiếu JAR SHA,142-test XML,4 lint reports0 finding và final live report `f1c8e9a3`;37 source hashes không đổi sau gate. Các PAUSED/pending terminal bên dưới giữ lịch sử.

Thay đổi bổ trợ: backend .gitignore bỏ qua build-w4-verify sinh bởi alternate clean gate; local .env.w4 được ignore, không đưa credential vào source/evidence. Baseline fixture cleanup thêm academic_task trước course/users; Course failure injection chuyển sang command port; fake Task provider trong test chuyển sang SESSION để không trùng provider Task thật. Đây là sửa integration tests cho kiến trúc W4, không thay requirement.

**PAUSED checkpoint:** xem [Test Report](test-plan-report.md) để phân biệt từng report và terminal full gate chưa thu. Evidence cũ giữ lịch sử; chưa có final JAR E2E hay nghiệm thu toàn bộ.

Sau cập nhật pause/phân vai: kiểm relative links cả14 Markdown file **PASS**; `git diff --check -- document/agent-report/dev-plan document/agent-report/dev-note` exit0. Không chạy build/test mới trong bước chốt Markdown.

[Index](../W4-tasks.md) · [Test Report](test-plan-report.md)

Baseline checkout: `main@9aa680025940c79e1f1b3c0b166d931ccfff6b5e`, working tree có plan chưa track trước triển khai. Java 21.0.12, Node 22.22.2. FE baseline dùng Vitest 3.2.7.

Docker daemon không kết nối được; Windows service `MySQL80` RUNNING. Chưa chứng minh kết nối datasource test thực tế từ thông tin service này. Không in credential hoặc dùng trạng thái service thay DB isolation gate.

TCP probe xác nhận cổng native 3306 nhận kết nối; target `.env.verification` tại 13306 không nhận kết nối. Đây chỉ là bằng chứng kết nối mạng, chưa phải guard xác minh catalog Spring. Không thay cấu hình hoặc dọn dữ liệu dựa vào probe này.

Sau đó xác minh read-only `SELECT VERSION()` bằng root credential local của `.env`: native server **MySQL 8.0.45**. DB user trong hai cấu hình trước đó bị từ chối, nhưng root credential `.env` hoạt động. Đã giao Terra provision catalog test riêng/dedicated user và kiểm guard Spring; chưa ghi migration/integration PASS. Server này khác baseline README 8.4, cần báo rõ compatibility gate 8.4 nếu chưa chạy.

Static documentation check: PowerShell kiểm relative Markdown links trong 14 file plan/note, **PASS** (mọi target tồn tại). `git diff --check` exit 0; chỉ kiểm diff tracked, không đại diện cho untracked implementation mới. Kiểm tra này không chứng minh runtime W4.
