# Evidence

[Chỉ mục](../W9-replan.md) · [Test Report](test-plan-report.md).

- Cây bắt đầu từ HEAD `95d064ca01b7ed13d4b393c77c67139013c77150` với thay đổi W9 chưa commit; HEAD không định danh đầy đủ cây đang thử.
- MySQL 8.4.9 trong container `edumate-w9-qa-db`, loopback port 13329: `edumate_test` cho suite, `app_test` cho thử SQL upgrade và `w9_flyway_upgrade` cho Flyway upgrade; không dùng fixture ứng dụng.
- Chạy tuần tự SQL V1–V14, seed owner giả lập và bốn run 801–804 trong `app_test`, sau đó chạy V15 qua MySQL CLI. Run 801 RUNNING còn hạn và tạo sớm nhất giữ status/claim; run 802 RUNNING cùng lane chuyển STALE/RUN_SUPERSEDED và xóa claim/lease; run 803 hết hạn và 804 ở tuần khác vẫn QUEUED. Cả bốn backfill GENERATE. Assertion đếm bốn điều kiện trả 4.
- [W9FlywayUpgradeTest](../../../../BE/EduMate/EduMate/src/test/java/com/uit/se/doan2/edumate/W9FlywayUpgradeTest.java) chạy riêng Flyway target 14, seed hai run, migrate V15 và validate history: **PASS**.
