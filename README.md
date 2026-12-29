# EduMate

Ứng dụng lập kế hoạch học theo tuần. Sinh viên khai báo thời gian bận, môn học và công việc, xem bản nháp trước khi áp dụng, ghi nhận tiến độ rồi lập lại lịch cho phần thời gian còn lại.

[Demo](#demo) · [Kết quả W1–W11](#kết-quả-w1w11) · [Quyết định thiết kế](#quyết-định-thiết-kế) · [Nghiệm thu](document/agent-report/dev-note/W11-e2e-evaluation.md) · [PR #17](https://github.com/PhDuy2005/NoteRepo-DoAn2/pull/17)

**Trạng thái bàn giao** — Gate A, B v2.0 và C **NOT VERIFIED**. Gate D **FAIL** do USAB-02. [Ma trận 59 tiêu chí](document/agent-report/dev-note/W11-e2e-evaluation/acceptance-criteria.md#final-acceptance) ghi rõ kết quả theo phạm vi từng phép đo. Chưa có quyết định merge hay phát hành.

## Cài đặt cục bộ

Dùng JDK 21, Docker với Compose v2 và Linux containers, Node.js 22 và npm. Cần các cổng 3306, 8080 và 5173. Lần đầu cần tải MySQL 8.4, Gradle qua wrapper và thư viện npm. Demo chạy trên API thật và MySQL riêng, không cần khóa model.

### 1. Backend và MySQL

Mở PowerShell 7 tại thư mục gốc. Dùng một môi trường mới cho demo. Giữ nguyên file cấu hình nếu máy đã có dữ liệu.

```powershell
Set-Location BE/EduMate/EduMate
if (!(Test-Path .env)) { Copy-Item .env.example .env }
# Chạy ba lần, lấy ba giá trị khác nhau để điền vào .env
1..3 | ForEach-Object { [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(32)) }
```

Điền ba giá trị lần lượt vào `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD`, `JWT_SECRET_BASE64` trong `.env`. Chỉ dùng trên máy riêng, không đưa vào Git hoặc ảnh chụp. Giữ `DB_NAME=app_db`, `DB_USERNAME=app_user` và URL mặc định cho DB mới. Compose đọc file này, JVM nhận biến môi trường của tiến trình. Với mẫu `KEY=value` không có dấu nháy, chạy tiếp trong cùng terminal.

```powershell
Get-Content .env | ForEach-Object {
    if ($_ -match '^(DB_URL|DB_USERNAME|DB_PASSWORD|JWT_SECRET_BASE64|SERVER_PORT)=(.+)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
$env:PLANNING_PROVIDER = 'disabled'
$env:PLANNING_STRATEGY = 'DETERMINISTIC'
$env:PLANNING_TRACE_ENABLED = 'false'
$env:REFRESH_COOKIE_SECURE = 'false'
docker compose up -d --wait db
if ($LASTEXITCODE -ne 0) { throw 'Kiểm tra docker compose logs db' }
.\gradlew.bat bootRun
```

Flyway tạo schema khi khởi động. `REFRESH_COOKIE_SECURE=false` chỉ dùng với HTTP local. Khi dùng HTTPS giữ mặc định `true`. Xem [hướng dẫn backend](BE/EduMate/EduMate/README.md) cho Bash, migration, API và kiểm thử. Demo dùng tài khoản sinh viên tự đăng ký.

### 2. Giao diện

Mở terminal PowerShell thứ hai từ gốc repo sau khi backend khởi động. Health phải trả `UP`.

```powershell
(Invoke-RestMethod http://127.0.0.1:8080/actuator/health).status
Set-Location FE
npm.cmd ci
$env:VITE_STUDYFLOW_MODE = 'api'
$env:VITE_API_BASE_URL = '/api/v1'
$env:W6_API_PROXY_TARGET = 'http://127.0.0.1:8080'
npm.cmd run dev -- --host 127.0.0.1 --strictPort
```

Mở [Đăng ký](http://127.0.0.1:5173/register) rồi [Đăng nhập](http://127.0.0.1:5173/login). Giữ cùng địa chỉ khi tải lại. Vite chuyển tiếp `/api` và `/actuator` tới backend. [Frontend](FE/README.md) có hướng dẫn chạy mock riêng.

### Cấu hình và xử lý sự cố

| Tình huống | Cách xử lý |
|---|---|
| Đổi cổng | Sửa đồng thời `DB_PORT` và cổng trong `DB_URL`. Khi đổi `SERVER_PORT`, sửa URL health và `W6_API_PROXY_TARGET`, rồi khởi động lại Vite. |
| MySQL báo sai tài khoản | Kiểm tra `docker compose ps` và thông tin đã dùng khi khởi tạo volume. Sửa file env không đổi mật khẩu trong DB đã tồn tại. |
| Không thấy dữ liệu sau reload | Kiểm tra chế độ `api`, origin và tài khoản. Dữ liệu mock chỉ tồn tại trong tab. |
| Chọn chiến lược | Mặc định ứng dụng là `WORKFLOW`. Ví dụ chỉ ghi đè sang `DETERMINISTIC` trong terminal demo. `SINGLE_AGENT` và `MULTI_AGENT` là lựa chọn khác ở backend. Giữ provider tắt trong demo. |
| Kết thúc | Dừng Vite và Gradle bằng Ctrl+C, chạy `docker compose stop db` tại thư mục backend để giữ dữ liệu. Đóng terminal để bỏ biến demo. |

## Demo

Chọn tuần hiện tại theo giờ Việt Nam, còn ít nhất hai khung trống trước hạn. Nếu tuần sắp hết, có thể demo Generate cho tuần tới và dành Replan cho tuần hiện tại có lịch Active. Dùng dữ liệu giả.

| Bước | Thao tác | Điều cần quan sát |
|---|---|---|
| 1 | Tại `/profile` lưu phiên 60 phút, tối đa 180 phút/ngày, ưu tiên sáng. Tại `/availability` thêm một lớp lặp và một ca bận theo ngày. | Mở lại thấy cấu hình và cả hai khung bận. |
| 2 | Tạo môn TK11 ở `/courses`. Thêm việc ôn tập 195 phút ở `/tasks`, đặt hạn tương lai sau các khung trống. | Task mới còn 195 phút. |
| 3 | Tại `/planner` chọn tuần chưa có lịch, tạo bản nháp. Mở lý do của một phiên và xem số phút chưa xếp được nếu có. | Phiên không đè giờ bận. Lịch đang áp dụng chưa đổi. |
| 4 | Xác nhận Apply rồi tải lại `/calendar`. Thử sửa giờ một phiên tương lai và ghim phiên đó. | Lịch đã lưu, phiên ghim giữ giờ mới. Chỉ xếp lịch chưa làm giảm effort. |
| 5 | Chọn một phiên 60 phút đã bắt đầu, chưa check-in và còn trong tuần hiện tại. Ghi học một phần 25 phút. Nếu chưa có phiên phù hợp, dùng tài khoản demo đã chuẩn bị từ trước hoặc xem [T04](document/agent-report/dev-note/W11-e2e-evaluation/test-plan-report.md#phase-31--t04-browser-e2e). | Nếu chưa ghi nhận lần nào khác, còn 170 phút. Không ghi lại check-in để minh họa retry. |
| 6 | Từ lịch Active tuần hiện tại, mở `/planner`, yêu cầu Replan, xem diff. Hủy hoặc xác nhận rồi tải lại. | Giữ phiên đã ghi nhận và phiên ghim hợp lệ. Hủy giữ lịch cũ. Xác nhận mới thay lịch. |

## Kết quả W1–W11

Các liên kết dẫn đến báo cáo từng mốc. Trạng thái kỹ thuật của một module không thay thế kết luận gate.

| Mốc | Kết quả quan sát |
|---|---|
| [W1](document/agent-report/dev-note/W1-student-profile.md) | Hồ sơ, sở thích, giới hạn, cách ly theo tài khoản và kiểm soát phiên bản. |
| [W2](document/agent-report/dev-note/W2-availability.md) | Khung bận lặp, ngoại lệ theo ngày, hợp khoảng và tính thời gian rảnh. |
| [W3](document/agent-report/dev-note/W3-courses.md) | Quản lý môn, màu và lưu trữ có liên kết lịch sử. |
| [W4](document/agent-report/dev-note/W4-tasks.md) | Công việc, hạn, ưu tiên, trạng thái và effort. |
| [W5](document/agent-report/dev-note/W5-planning-foundation.md) | Nền tảng lập lịch theo quy tắc, validator và cảnh báo thiếu sức chứa. |
| [W6](document/agent-report/dev-note/W6-generation.md) | Bốn chiến lược, worker, fallback, Apply riêng. [W6.5](document/agent-report/dev-note/W6.5-initial-evaluation.md) có đánh giá ban đầu. |
| [W7](document/agent-report/dev-note/W7-manual-edit.md) | Chỉnh sửa, ghim và audit khi xác nhận ghi đè. |
| [W8](document/agent-report/dev-note/W8-progress.md) | Check-in, ledger và tổng kết tuần, kiểm retry sau mất phản hồi. |
| [W9](document/agent-report/dev-note/W9-replan.md) | Replan, diff và bảo toàn phiên đã chốt. EMPTY_DRAFT qua luồng thường còn thiếu bằng chứng. |
| [W10](document/agent-report/dev-note/W10-explanation.md) | Giải thích theo revision, kiểm căn cứ và bản sao. Đánh giá người đọc còn giới hạn. |
| [W11](document/agent-report/dev-note/W11-e2e-evaluation.md) | T04 đạt 17/17, [Product](document/agent-report/dev-note/W11-e2e-evaluation/phase-5-3-5/README.md) có 120 ô offline và 120 ô live lịch sử. Live 109 SUCCESS, 7 PARTIAL, 4 FALLBACK. Oracle đạt 120/120, JUnit FAIL 3. |

## Quyết định thiết kế

- [Sổ quyết định](document/approved-application-docs/system-design/08-decision-register.md) phân biệt đề xuất và quyết định owner. D-04/D-06 tách phút thực học khỏi đặt chỗ. W7 yêu cầu chống ghi lặp và xác nhận khi đè giờ bận. W9 cho phép chủ động Replan tuần hiện tại có Active.
- [ADR W11](document/agent-report/dev-note/W11-e2e-evaluation/minor-adr.md#final-acceptance) giữ ngoại lệ L03 và giới hạn ngân sách. W11-535-01 khuyến nghị giữ **WORKFLOW**. E1 đạt 24/24 SUCCESS live, p50 backend 4,746 giây. E0 nhanh hơn và không dùng model. Chưa thấy tăng phút phân bổ trên các cặp có dữ liệu.

## Known Issues

Lớp học và ca làm cùng màu, USAB-02 FAIL. Sol phục hồi ngay 0/3 ở T06 04–06. T07 thiếu ba bộ quality và hai dispatch thiếu usage. [Ảnh hưởng và ngoại lệ](document/agent-report/dev-note/W11-e2e-evaluation.md#known-issues).

## Future Work

Phân biệt loại khung bận, đo với sinh viên, hoàn thiện kiểm tra privacy, capability và Replan. Matched đang hoãn, Ollama chưa chạy. [Danh sách đối chiếu](document/agent-report/dev-note/W11-e2e-evaluation.md#future-work) · [Báo cáo kiểm thử bàn giao](document/agent-report/dev-note/W11-e2e-evaluation/test-plan-report.md#bàn-giao).
