# Theo dõi agent tạo lịch · Test Plan / Report

[Chỉ mục](../W6-agent-progress-ui.md)

## Test Plan

Dùng hai tài khoản, hai tuần, một lịch Active, clock kiểm soát được và provider fixture có điểm dừng từng pha. Đối chiếu [AC](acceptance-criteria.md) với mốc worker, snapshot GET/SSE và trạng thái DOM cùng runId.

- T1. Giữ QUEUED rồi lần lượt giải phóng từng pha. Đợi lâu ở BUILD, UI phải đứng đúng bước. Chạy thêm run hoàn tất ngay, không diễn lại bước giả.
- T2. Chạy rule-based, workflow, single, multi chỉ Planner, multi hai vai trò kết thúc ngược thứ tự, sửa lại và fallback. So nhãn theo từng thời điểm với hook fixture.
- T3. Phát seq 3, 3, 2, 5, EOF rồi terminal khi mất kết nối. Thử reload giữa BUILD, heartbeat, lỗi hai lần, progress thiếu hoặc enum lạ và client cũ. Đếm POST, không phát sinh POST thứ hai.
- T4. Đổi tuần, đăng xuất và đổi tài khoản giữa luồng. Gửi callback cũ sau terminal. Kiểm owner của GET và SSE, đối chiếu danh sách trường JSON cho phép.
- T5. Dựng FAILED, STALE, SUCCEEDED rồi GET draft lỗi hoặc pointer đổi. Kiểm hành động phục hồi chỉ gọi đúng API, kiểm activeRevisionId trước và sau Apply.
- T6. Trên /planner ở 360 và 1440 px, mở khi tạo lịch, đóng bằng nút, Escape và bấm nền. Cho BUILD chuyển sang CHECK khi đóng, mở lại phải thấy CHECK, cùng runId, một POST và một stream nếu mạng ổn định. Kiểm tra hoàn tất và lỗi trong lúc đóng, không tự mở lại. Thử tải lại trang giữa lượt và mở lại từ “Xem tiến trình”.
  - Kiểm Tab/Shift+Tab, Enter, focus sau đóng và khi xem nháp, chặn thao tác nền khi mở. Thử reduced motion và trình đọc màn hình. Chụp khi mở, đóng, mất kết nối và sẵn sàng. Kiểm không tràn và không đọc lặp heartbeat.
- T7. Nâng schema từ bản hiện hành trên MySQL test. Gây lỗi ghi snapshot, mô phỏng timeout và worker kết thúc muộn. So với fixture tắt chi tiết về draft, version, trạng thái, số lần gọi model và số ghi. Review repository interface.

Lệnh dự kiến từ root sau khi có code và cấu hình DB test riêng.

```powershell
node .agents/skills/edumate-ui-review/scripts/check-tokens.cjs FE/src/components/domain/PlanningRunProgress.vue
Push-Location FE
npm.cmd test -- src/services/planningApi.spec.ts src/components/domain/PlanningRunProgress.spec.ts
npm.cmd test
npm.cmd run type-check
npm.cmd run build
Pop-Location
Push-Location BE/EduMate/EduMate
.\gradlew.bat test --rerun-tasks
Pop-Location
```

## Test Report

NOT RUN — mới lập plan. Khi triển khai, lưu lệnh, kết quả PASS/FAIL/NOT RUN theo ca, ảnh và bằng chứng API đã lọc dữ liệu trong dev-note. Phân biệt fixture, provider thật và kiểm thử trình duyệt.
