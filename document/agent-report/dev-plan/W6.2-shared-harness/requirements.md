# Root Requirements

[Chỉ mục W6.2](../W6.2-shared-harness.md)

| Yêu cầu | Nguồn |
|---|---|
| DETERMINISTIC tái dùng W5. WORKFLOW dùng Planning LLM, strict parsing, verifier và repair. Cấu hình backend mặc định WORKFLOW. SINGLE_AGENT và MULTI_AGENT được khai báo và từ chối rõ ràng ở W6.2. | Yêu cầu W6.2 ngày 2026-12-20, [FR-PLAN-003/006](../../../approved-application-docs/functional-requirement/planning-generation.md), [D-14–D-17](../../../approved-application-docs/system-design/08-decision-register.md#w61-accepted-amendments-and-decisions) |
| Một lượt sinh ban đầu và tối đa ba lượt repair trên toàn run. Compute hết hạn tại acceptedAt + 55 giây, execution hết hạn tại acceptedAt + 60 giây. Thời gian chờ worker, chụp input và chạy model dùng chung ngân sách. | [NFR-PERF-01](../../../approved-application-docs/requirements_analysis.md), [D-08 amendment](../../../approved-application-docs/system-design/08-decision-register.md#w61-accepted-amendments-and-decisions) |
| Giữ candidate hợp lệ trong bộ nhớ theo run. Sau lỗi hoặc hết compute, ưu tiên phục hồi candidate đã qua verifier và ghi PARTIAL. Nếu thiếu candidate thì kiểm tra W5 fallback trước khi dùng. Mọi đường publish vẫn kiểm tra dữ liệu live, hạn và quyền chủ sở hữu. | [FR-PLAN-003](../../../approved-application-docs/functional-requirement/planning-generation.md#fr-plan-003), [Bounded orchestration and failure](../../../approved-application-docs/system-design/05-agent-architecture.md#6-bounded-orchestration-and-failure) |
| Lưu requested strategy và policy lúc accept, actual strategy, provenance, outcome, termination và usage. Giữ lifecycle, SSE, revision, Human Apply và archive transactions. | [D-17](../../../approved-application-docs/system-design/08-decision-register.md#d-17---configuration-based-strategy---accepted), [W6 implementation contract](../W6-generation/implementation-contract.md) |
| JSONL ghi metadata có allowlist, với retention hiện có và quy tắc tối thiểu hóa dữ liệu. | [D-13](../../../approved-application-docs/system-design/decisions/D-13-data-privacy-lifecycle.md), [W6 JSONL tracing](../../dev-note/W6-jsonl-tracing.md) |

Ngoài scope gồm orchestration Single-Agent/Multi-Agent, UI chọn strategy, thay đổi business rules, tuning chất lượng, benchmark diện rộng và nghiệm thu Gate B v2. Dừng trước W6.3.
