# W6 — Sinh, xem xét và áp dụng kế hoạch

**Status: OWNER APPROVED — KẾ HOẠCH.** Owner duyệt ngày 2026-12-16 sau khi review; baseline khảo sát `31223e5`, working tree ban đầu sạch. Các quyết định cụ thể còn OPEN trong ADR vẫn cần được giải quyết; việc duyệt plan không tự chọn phương án chưa được chỉ định hoặc xác nhận triển khai/nghiệm thu.

W6 v2.0 dùng bốn strategy theo D-14–D-17, giữ DB worker, draft review, explicit Apply, stale protection, overload và FE tích hợp thật. Pipeline Profile–Planning–Review là baseline W6 v1.0 lịch sử.

Current implementation status and the resolution of implementation choices are maintained in the [development note](../dev-note/W6-generation.md) and its [decision record](../dev-note/W6-generation/minor-adr.md). Planning-baseline OPEN labels below must be read with that current record; no new owner product approval is inferred.

Quyết định của owner ngày 2026-12-16: hỗ trợ OpenAI qua endpoint tương thích OpenAI và Ollama; xem [W6-02](W6-generation/minor-adr.md) để biết các chi tiết còn mở.

## Chỉ mục

- [Root Requirements](W6-generation/requirements.md)
- [Detail Design](W6-generation/detail-design.md)
- [Evidence baseline](W6-generation/evidence.md)
- [AC](W6-generation/acceptance-criteria.md)
- [Test Plan / Report](W6-generation/test-plan-report.md)
- [Minor ADR](W6-generation/minor-adr.md)

- [Wireframe HTML](W6-generation/wireframe.html) · [nguồn và trạng thái UI](W6-generation/wireframe.md)

**Test state của lượt lập plan:** khảo sát tĩnh; chưa chạy test ứng dụng hoặc benchmark trong lượt đó. Hiện đã có [dev-note triển khai](../../agent-report/dev-note/W6-generation.md); trạng thái triển khai, kết quả kiểm thử và blocker hiện hành thuộc dev-note, không thuộc bằng chứng khảo sát ban đầu của plan.

Dependency: [W5](W5-planning-foundation.md), API envelope hiện hành và quyết định W6. Không commit, không thay code ứng dụng trong lượt này.


- [Implementation contract (2026-12-16)](W6-generation/implementation-contract.md)


Current implementation and test results: [dev-note](../dev-note/W6-generation.md).

## W6 v2.0 - amendment 2026-12-20

Owner accepted D-14 through D-17 and the scoped FR/NFR amendments; see [decision register](../../approved-application-docs/system-design/08-decision-register.md). This is a plan, not implementation approval or Gate B acceptance. The 1.5-2 day W6 timebox in the six-day W6-W11 schedule is an aggressive estimate, not a commitment.

1. W6.1: documentation and consistency review.
2. W6.2: extract minimal strategy/provider responsibilities from `PlanningProvider`, reuse `PlanningEngine` and `PlanningFallback`, and preserve worker, API, SSE, revisions, archive, validation and Apply.
3. W6.3: deterministic, workflow and single-agent with bounded native tools.
4. W6.4: dynamic supervisor, planner and critic, sequential or parallel with at most two concurrent subagents; rescue verified candidates.
5. W6.5: initial corpus, fault tests, real provider canaries, BE/FE regression and browser Generate/Apply. W9 reuses strategies; W11 runs the full comparative benchmark.

Compute deadline is acceptedAt + 55s including queue; execution deadline is acceptedAt + 60s. No new reasoning after compute deadline and no late publication. At most three repair rounds per run; preserve verifier, owner isolation, stale protection and explicit Apply. Gate B v2 is NOT VERIFIED and requires evidence for all four strategies, dynamic delegation, parallel execution, rescue, privacy, provenance and regression. The [historical test report](../dev-note/W6-generation/test-plan-report.md) does not establish v2 acceptance. Call limits and soft metrics remain open.

## W6.2 — Handoff scope 2026-12-20

[Minimal Shared Harness & Baseline Strategies](W6.2-shared-harness.md) được owner duyệt ngày 2026-12-20 trên `w6-temp`. W6.2 bao gồm cả hai baseline DETERMINISTIC và WORKFLOW theo yêu cầu này. Danh sách phase phía trên ghi lại cách chia ở thời điểm W6.1.

## W6.3 — Single-Agent

[Kế hoạch W6.3](W6.3-single-agent.md) được owner duyệt ngày 2026-12-21. SINGLE_AGENT có tối đa 12 bước và phát hiện khả năng lặp. Budget Planner dùng chung cho bốn strategy. W6.3 tích hợp ba strategy và kiểm thử hợp đồng ngân sách của MULTI_AGENT. W6.4 mới bật điều phối đa agent.

## W6.4 — Multi-Agent

[Kế hoạch W6.4](W6.4-multi-agent.md) được owner duyệt ngày 2026-12-21. W6.4 triển khai Supervisor, Planner và Critic trên luồng Generate chung. Các tham số ngân sách, giới hạn slot dùng chung và cách phá hòa rescue đang chờ chốt. Kiểm thử W6.4 ở trạng thái **NOT RUN** tại mốc lập kế hoạch. W6.5 phụ trách đánh giá ban đầu và Gate B v2.

## W6.5 — Đánh giá ban đầu và Gate B v2

[Kế hoạch W6.5](W6.5-initial-evaluation.md) được owner duyệt ngày 2026-12-22. Phạm vi gồm corpus so sánh bốn strategy, kiểm thử lỗi và cạnh tranh, canary provider thật, regression BE/FE và browser Generate/Apply. Kiểm thử W6.5 **NOT RUN**, Gate B v2 **NOT VERIFIED**. [Roadmap đã duyệt](../../approved-application-docs/system-design/06-implementation-roadmap.md)
