# Evidence

[Index](../W6-generation.md). Current results belong to the [final report](test-plan-report.md#final-verification---2026-12-17) and [AC register](acceptance-criteria.md); the [handoff](handoff-W6-F.md) is historical.

- Backend final copied XML/logs: `.tmp/w6-final-gate-results/`: 205 cases, 200 PASS, 5 opt-in SKIP, zero errors/failures; main/test Checkstyle and PMD PASS. Earlier final bootJar/quality command: `.tmp/w6-final-full-2.log`.
- Canonical jar `.tmp/w6-final-c21d3dd2bca7.jar`, SHA-256 `c21d3dd2bca7b162f44469caaaa7b7a28c89a7e93f72f7298b8c9db05479d576`. Production sources match `.tmp/w6-final-source-manifest.sha256`; later BE changes are tests only. Root independently audited zero main-source drift, final XML counts, receipt/state and normal revisions in `.tmp/w6-final-audit.json`.
- Canonical runtime `http://127.0.0.1:18088`, isolated MySQL `13388 / edumate_final_verify`; FE `http://127.0.0.1:5175`. Runtime/HTTP: `.tmp/w6-f-runtime-final.md`, `.tmp/w6-f-http-report.md`. Reused exploratory harness headers contain old identity text; actual JVM launch and hash establish the canonical identity above.
- FE: `.tmp/w6-fe-canonical-{test,type,build}.log`, `.tmp/w6-f-fe-final-canonical.md`; screenshots, sanitized receipts and authenticated API snapshots in `.tmp/w6-fe-canonical/`. Root reviewed the mobile confirmation and independently compared receipt revisions with persisted active pointers.

Artifacts are local/ignored. Preserve or export sanitized copies before workspace cleanup; documentation does not automatically publish them. A 90-second provider capability test is separate from production/UI measurements.
