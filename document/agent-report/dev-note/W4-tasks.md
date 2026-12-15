# W4 — Kết quả triển khai

**Publication:** owner yêu cầu “push lên w4”. Cho phép tạo commit và push branch `w4`; không suy ra tạo PR/merge. Các dòng chưa commit/push bên dưới mô tả checkpoint bàn giao trước publication; commit/remote SHA được đối chiếu qua Git khi push hoàn tất.

**Trạng thái: IMPLEMENTED / LOCAL VERIFICATION COMPLETE**, với T07 bổ sung **DEFERRED BY OWNER / NOT RUN**. W4-01–07 và implementation được owner duyệt; goal được tiếp tục sau checkpoint tạm dừng. Đây là kết quả thực thi/kiểm chứng cục bộ, không thay owner acceptance, CI hoặc nghiệm thu các module tương lai. **Chưa commit/push.**

**Follow-up code changes:** two FE review findings and the task drawer/detail interaction have since been implemented after the recorded final gate. Their FE regression, type-check, build, and browser verification are **NOT RUN**; see [follow-up evidence](W4-tasks/test-plan-report.md#follow-up-source-changes-after-the-recorded-final-gate). The historical gate results below do not verify these later edits.

1. [Root Requirements](W4-tasks/requirements.md)
2. [Detail Design và thay đổi](W4-tasks/detail-design.md)
3. [Evidence và source manifest](W4-tasks/evidence.md)
4. [Acceptance Criteria](W4-tasks/acceptance-criteria.md)
5. [Test Plan / Test Report](W4-tasks/test-plan-report.md)
6. [Minor ADR](W4-tasks/minor-adr.md)

[Plan W4](../dev-plan/W4-tasks.md) giữ scope/design/test intent. Note này sở hữu actual results và remaining limitations.

- Backend: full `clean check bootJar` **PASS** trên MySQL8.0.45;142 total,0 failures/errors,1 upgrade skip. Upgrade V5→V6 có availability đã PASS riêng. Checkstyle/PMD main/test0 findings.
- FE:183/183 tests, type-check/build/token **PASS**. Browser mô phỏng4 states×6 widths PASS; browser API thật trên final JAR **3/3 scenarios PASS**, run `f1c8e9a3`.
- W4-SK01 đã được agent độc lập tạo bằng skill-creator, root review; [skill](../../../.agents/skills/edumate-java-quality/SKILL.md). Structural/link checks PASS; original quick_validate chưa chạy do Python alias.

Phân vai hiện hành: Astra **chỉ điều phối/review**, Terra/Luna thực thi, cap3 toàn W4; worker tạo skill được owner miễn cap. Phase C cuối tuân thủ phân vai này. FE trước chỉ thị mới từng do Astra trực tiếp triển khai/kiểm chứng; không viết lại lịch sử đó.

Giới hạn: T07 mở rộng tạm hoãn theo W4-QA01, không tính PASS; CI và MySQL8.4 NOT RUN; Session/revision/check-in/summary W5–W9 ngoài W4, không đóng W3 AC09/T08 tổng thể. EXPLAIN còn filesort ở query list; không có SLA/claim hiệu năng. Tiến trình API/Vite kiểm thử cuối đã dừng; app cũ8080 được giữ nguyên.
