# W6 — Sinh, xem xét và áp dụng kế hoạch

**Status: OWNER APPROVED — KẾ HOẠCH.** Owner duyệt ngày 2026-12-16 sau khi review; baseline khảo sát `31223e5`, working tree ban đầu sạch. Các quyết định cụ thể còn OPEN trong ADR vẫn cần được giải quyết; việc duyệt plan không tự chọn phương án chưa được chỉ định hoặc xác nhận triển khai/nghiệm thu.

DB worker, Profile–Planning–Review, draft review và explicit Apply, stale protection, overload và FE tích hợp thật.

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
