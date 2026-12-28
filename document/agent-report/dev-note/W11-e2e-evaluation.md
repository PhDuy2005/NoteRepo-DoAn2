# W11 · Phase 1–3.1 offline

**Phase 3.1 · T04 Browser E2E · chờ review.** Owner duyệt base `52f822c`. Hành trình chức năng và hai nhánh pin xung đột, bỏ draft đạt **15/15** trên FE, BE và MySQL local với provider tắt. Astra 6.3 xác nhận **USAB-02 FAIL** do lịch tuần thiếu khung bận đã lưu và màu lớp/ca làm không phân biệt. Gate D chưa đạt ở tiêu chí này. T05 trở đi và live **NOT RUN**. [Test Report và UI review](W11-e2e-evaluation/test-plan-report.md#phase-31--t04-browser-e2e) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-31--t04) · [Evidence](W11-e2e-evaluation/evidence.md#phase-31--t04-browser-e2e)

## Lịch sử Phase 2

**Phase 2 · Re-review R01–R04 · PASS · chờ final review.** Trên base `43f1be8`, Phase2 đạt 31/31 và Regression đạt 429/429, 0 skip ở cả hai suite. Archive đạt 5/5, gồm toàn bộ ca HTTP. Checkstyle và PMD đạt trên main và test. Gate D vẫn **NOT VERIFIED**. Live **NOT RUN**, Phase 3 chưa bắt đầu. [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-2--re-review-r01r04) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-2--re-review-r01r04) · [Evidence](W11-e2e-evaluation/evidence.md#phase-2--re-review-r01r04)

### Các lượt trước re-review

**Final verification sau F01–F04 · FAIL tại `597fd22`.** Phase1 đạt 66/66 và 30/30 trên hai schema, Phase2 đạt 31/31, Regression đạt 428/429. Cả ba suite có 0 skip. E11, E12, E28 và sáu ca deadline **PASS**. Regression còn một assertion Archive theo hợp đồng cũ. Checkstyle và PMD đạt trên mã chính, còn lỗi ở mã test. [Test Report](W11-e2e-evaluation/test-plan-report.md#phase-2--final-verification-sau-f01f04) · [AC](W11-e2e-evaluation/acceptance-criteria.md#phase-2--final-verification-sau-f01f04) · [Evidence](W11-e2e-evaluation/evidence.md#phase-2--final-verification)

[Kế hoạch đã duyệt](../dev-plan/W11-e2e-evaluation.md) · **Phase 2 chờ review**. Owner duyệt HEAD Phase 1 `ce97f8a` làm nền cho T02–T03 ngày 28/12/2026. [Kết quả và reproducer](W11-e2e-evaluation/test-plan-report.md#phase-2). E11 FAIL ở baseline Phase 2. [W11-F01 sau quyết định A](W11-e2e-evaluation/test-plan-report.md#w11-f01) đã sửa Generate, E11 và E12 PASS, 120/120 test offline đạt. [W11-F02 theo quyết định B](W11-e2e-evaluation/test-plan-report.md#w11-f02) đã sửa Apply và Discard, E28 PASS trong 65/65 lượt regression offline. Chưa kết luận Gate D. Browser, live và benchmark NOT RUN.

[W11-F04](W11-e2e-evaluation/test-plan-report.md#w11-f04) đã đóng theo **W11-P2-01 · APPROVED A**. WORKFLOW candidate validation và Final publication veto đều **PASS**. Integrated Review ACCEPT → invalid candidate → validator veto **PARTIALLY VERIFIED**.

## Tài liệu

1. [Root Requirements](W11-e2e-evaluation/requirements.md)
2. [Detail Design](W11-e2e-evaluation/detail-design.md)
3. [Evidence và kiểm kê Gate A–C](W11-e2e-evaluation/evidence.md)
4. [AC](W11-e2e-evaluation/acceptance-criteria.md)
5. [Test Plan / Report](W11-e2e-evaluation/test-plan-report.md)
6. [Minor ADR](W11-e2e-evaluation/minor-adr.md)
