# Acceptance Criteria

[Chỉ mục W6.2](../W6.2-shared-harness.md)

| AC | Điều kiện đạt | Nguồn |
|---|---|---|
| W6.2-AC01 | Config mặc định WORKFLOW. DETERMINISTIC công bố draft W5 hợp lệ với 0 model call. SINGLE_AGENT/MULTI_AGENT và giá trị sai có lỗi rõ ràng, không tạo kết quả từ strategy khác. | [D-14/D-17](../../../approved-application-docs/system-design/08-decision-register.md#w61-accepted-amendments-and-decisions) |
| W6.2-AC02 | WORKFLOW chỉ gọi PLANNING. Output sai schema hoặc vi phạm hard rule không được nhận. Có thể sửa trong tổng cộng một initial và tối đa ba repair, giữ cutoff/alias/protected rows và business rules. | [FR-PLAN-003](../../../approved-application-docs/functional-requirement/planning-generation.md#fr-plan-003) |
| W6.2-AC03 | Queue dùng ngân sách trước khi claim. Tại hoặc sau 55s không khởi tạo lượt sinh/repair mới và không nhận candidate muộn. Tại hoặc sau 60s không công bố draft và lần kết thúc muộn không ghi đè terminal. | [D-08 và NFR-PERF-01](../../../approved-application-docs/system-design/08-decision-register.md#w61-accepted-amendments-and-decisions) |
| W6.2-AC04 | Lỗi/timeout sau khi đăng ký một candidate hợp lệ có thể công bố PARTIAL nếu guard live và deadline còn đạt. Nếu thiếu candidate, fallback chỉ được công bố sau khi verifier chấp nhận. DETERMINISTIC chủ đích, FALLBACK và PARTIAL có metadata và nhãn đúng. | [Kiến trúc §6](../../../approved-application-docs/system-design/05-agent-architecture.md#6-bounded-orchestration-and-failure) |
| W6.2-AC05 | Policy/requested strategy lưu từ lúc accept, giữ nguyên trên replay và sau khi cấu hình đổi. Run mới dùng cấu hình mới. Metadata terminal ghi đúng actual strategy, provenance, outcome, termination và usage, kể cả expiry. Truy vấn run vẫn theo owner. | [D-17](../../../approved-application-docs/system-design/08-decision-register.md#d-17---configuration-based-strategy---accepted) |
| W6.2-AC06 | Edit/race sau capture làm stale cả normal, PARTIAL và fallback. Run quá hạn hoặc mất claim không thay draft trước đó. SSE, explicit Apply, revision lifecycle và confirmed archive vẫn qua regression. | [W6 implementation contract](../W6-generation/implementation-contract.md) |
| W6.2-AC07 | JSONL mới chỉ chứa version, mã trạng thái và usage an toàn. Chạy targeted BE, full BE quality gate với Checkstyle/PMD, V8 upgrade và FE liên quan. W6 dev-note giữ evidence cũ và ghi changed files, kết quả mới, hạn chế và blocker. | [D-13](../../../approved-application-docs/system-design/decisions/D-13-data-privacy-lifecycle.md), yêu cầu verification W6.2 |
