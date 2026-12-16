# Detail Design — triển khai

[Chỉ mục](../W5-planning-foundation.md).

Code mới tập trung ở `BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/planning/` và migration `V7__planning_foundation.sql`.

- Persistence: weekly plan, revision, logical session, allocation và warning; composite foreign keys theo owner/plan, unique owner/week và revision number. Revision lưu cutoff, input version, rule version và timezone.
- Read API: GET `/api/v1/weeks/{weekStart}/plan`, GET `/api/v1/plans/{planId}/revisions/{revisionId}`; dùng auth owner, envelope hiện có, explicit MVC parameter names, `X-Input-Version` và no-store.
- Snapshot assembler: lấy profile owner lock, busy/sleep, task demand, protected allocations và reservations từ active revisions các tuần khác; ghi provenance cho bước W6.
- Pure engine: validator và fallback xác định, bảo vệ session lịch sử, kiểm future pin; mọi fallback chạy lại validator. Không cập nhật task effort.
- Session provider: đọc active allocations thật. Capability `READ_ONLY` chặn archive khi allocation chưa kết thúc; `INTEGRATED` vẫn bị từ chối do chưa có atomic Apply. Course preview/confirm dùng cùng owner lock.

Đây là mô tả code trong lượt triển khai; mức xác minh cho từng phần nằm ở Test Report. Không có consumer FE mới trong W5.

Persistence W5 cung cấp schema, entities/factories và repository ports; chưa có production command ghi draft, đổi lifecycle/pointers hoặc Apply. W6 phải tự lấy snapshot/live inputs, validate và ghi nguyên tử dưới owner lock. IDs hash xác định trong fallback là proposal IDs nội bộ, không được ghi trực tiếp như `study_session.id` đã tồn tại: W6 phải cấp/map IDs persistence thật, giữ IDs protected và validate lại. Không coi public Result DTO là bằng chứng validation chống giả mạo.
