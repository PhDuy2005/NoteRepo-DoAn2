# Evidence

## W6.4

See the [W6.4 test report](test-plan-report.md#w64) for actual Gradle, FE, isolated migration, HTTP/SSE and browser evidence, with artifacts under ignored `.tmp/`. The [approved plan evidence baseline](../../dev-plan/W6.4-multi-agent/evidence.md) remains the source for pre-implementation observations.

### Review baseline

The findings were reviewed at `a24343cf2710a44103e924852f5024064547a0f2`. Critic business errors were returned as ordinary child responses, Planner had no typed input for a prior Critic observation, Multi-Agent validation replies exposed only a verified reference, and the native parser discarded transport termination reasons. The [remediation report](test-plan-report.md#w64-review-remediation) records the corresponding regression checks and artifacts.

## W6.3

Baseline triển khai `w6.3` tại `b3c67426f96dbbea791438b54fe891c353f68542`. Source thay đổi và evidence kiểm chứng liên kết trong [Detail Design W6.3](detail-design.md#w63) và [Test Report W6.3](test-plan-report.md#w63). [Evidence của plan](../../dev-plan/W6.3-single-agent/evidence.md) ghi khảo sát trước khi triển khai. Phạm vi source đã rà gồm admission, policy/context, adapter/strategy, engine helper, worker/publish và trace. Kiểm tra `git diff` kết hợp truy vấn ký hiệu `JdbcTemplate`, `EntityManager`, `@Query`, `createQuery`, `createNativeQuery`, `JdbcClient`, `SQL`, `JPQL` trên service/provider/engine/trace không phát hiện query persistence mới trong các tầng này. Worker thực thi model ngoài transaction capture/publish; tool giữ snapshot, không nắm service/repository/HTTP client. Dữ liệu thực thi test là fixture mô phỏng trong catalog MySQL cô lập. Xem các kiểm tra token, trace, secret marker, policy và owner trong report; các giới hạn W6.2 đã ghi vẫn được giữ ở [closure](../W6-generation.md#w62-final-closure--owner-decision).

Đối chiếu độc lập tập file BE/FE thay đổi trong diff, gồm file mới, với manifest `.tmp/w63-qa-final-all-fingerprint.txt` cho kết quả khớp đủ 34/34 path và SHA-256. Ba bootJar dùng bởi browser/API smoke và gate cuối có cùng SHA-256, xem [Test Report](test-plan-report.md#w63). Các liên kết giữa plan và dev-note đã kiểm tra đích file và heading. `git diff --check` exit 0. Working tree của approved application docs sạch.

## W6.2 final closure evidence

[Owner decision and residual risks](../W6-generation.md#w62-final-closure--owner-decision) · [AC assessment](acceptance-criteria.md#w62-final-closure-assessment) · [Closure test report](test-plan-report.md#w62-final-closure-test-report). The tested implementation HEAD is `02e1cf23f123ad40a44a5d69e96e75d39b763bd9`. Closure changes are documentation and runbook only. The coordinator verifies the publication commit separately. The [MySQL 8.4 full gate](test-plan-report.md#w62-final-closure-test-report) passed. The supplemental W6 opt-in migration check passed. Owner accepted the residual limitations and W6.2 closure on 2026-12-21. Earlier evidence remains historical.

The [backend runbook](../../../../BE/EduMate/EduMate/README.md) documents controlled V7.1 recovery. The [note index](../W6-generation.md) records residual risk and the owner decision. The [AC assessment](acceptance-criteria.md) links current acceptance status. This evidence document records provenance, and the [test report](test-plan-report.md) records checks and outstanding gates.

## W6.2

Baseline triển khai là `w6-temp` tại `cb56668`, commit ghi kế hoạch W6.2 đã duyệt. Thay đổi runtime gồm schema V9, policy lúc accept, baseline strategies, guard publication và nhãn trên Planner. [Báo cáo W6.2](test-plan-report.md#w62) ghi môi trường cô lập, lệnh thực tế, XML/log và kết quả. [Evidence trong plan](../../dev-plan/W6.2-shared-harness/evidence.md) giữ khảo sát trước triển khai.

## W6 v1 — Kết quả lịch sử

[Index](../W6-generation.md). Current results belong to the [final report](test-plan-report.md#consolidated-remediation-report---2026-12-17) and [AC register](acceptance-criteria.md); the [handoff](handoff-W6-F.md) is historical.

- Backend final copied XML/logs: `.tmp/w6-final-gate-results/`: 205 cases, 200 PASS, 5 opt-in SKIP, zero errors/failures; main/test Checkstyle and PMD PASS. Earlier final bootJar/quality command: `.tmp/w6-final-full-2.log`.
- Canonical jar `.tmp/w6-final-c21d3dd2bca7.jar`, SHA-256 `c21d3dd2bca7b162f44469caaaa7b7a28c89a7e93f72f7298b8c9db05479d576`. Production sources match `.tmp/w6-final-source-manifest.sha256`; later BE changes are tests only. Root independently audited zero main-source drift, final XML counts, receipt/state and normal revisions in `.tmp/w6-final-audit.json`.
- Canonical runtime `http://127.0.0.1:18088`, isolated MySQL `13388 / edumate_final_verify`; FE `http://127.0.0.1:5175`. Runtime/HTTP: `.tmp/w6-f-runtime-final.md`, `.tmp/w6-f-http-report.md`. Reused exploratory harness headers contain old identity text; actual JVM launch and hash establish the canonical identity above.
- FE: `.tmp/w6-fe-canonical-{test,type,build}.log`, `.tmp/w6-f-fe-final-canonical.md`; screenshots, sanitized receipts and authenticated API snapshots in `.tmp/w6-fe-canonical/`. Root reviewed the mobile confirmation and independently compared receipt revisions with persisted active pointers.

Artifacts are local/ignored. Preserve or export sanitized copies before workspace cleanup; documentation does not automatically publish them. A 90-second provider capability test is separate from production/UI measurements.

## Post-implementation review remediation - 2026-12-17 (historical checkpoint)

Baseline: branch `w6`, reviewed HEAD `0f5d80b6bd2a7a1326a2c98f884fe78c3da19151`. The earlier gate results below are historical and do not establish acceptance of this remediation. Final regression and independent review remain pending.

A read-only aggregate audit of container `edumate-w6-final-runtime`, schema `edumate_final_verify`, found one plan with multiple ACTIVE revisions; zero had an active pointer without an ACTIVE revision and zero had ACTIVE revisions with no matching pointer. No records were modified. The audit used `docker exec -i edumate-w6-final-runtime sh -c 'mysql -N -B -uroot -p$MYSQL_ROOT_PASSWORD edumate_final_verify'` with this SELECT on stdin:

```sql
SELECT SUM(active_count>1), SUM(active_count=0 AND active_revision_id IS NOT NULL), SUM(active_count>0 AND matched=0)
FROM (SELECT p.id, p.active_revision_id, COUNT(r.id) active_count,
  COALESCE(SUM(r.id=p.active_revision_id),0) matched
  FROM weekly_study_plan p LEFT JOIN plan_revision r ON r.plan_id=p.id AND r.state='ACTIVE'
  GROUP BY p.id,p.active_revision_id) x;
```

Proposed repair, not executed: back up and inspect the affected plan, pointer and historical allocations; obtain owner approval for the intended canonical revision; then use a reviewed transactional repair with appropriate locks and post-checks, preserving historical allocations. Other local databases were not audited.

Independent review checkpoint: the F02 profile lock precedes the receipt consistent read, and F03 uses a locking current read for active queue rows after the global queue lock; concurrent worker/expiry interactions and deadlock behavior require the targeted/final tests. Frontend review identified stale-response refresh failure handling and insufficient assertions in initial component tests; fixes and re-review are pending. Lifecycle source review by the transaction workstream found no additional source defect, while additional targeted scenarios were added subsequently. This checkpoint is not a final independent review conclusion.

Independent frontend re-review after fixes: stale Apply and Discard are disabled, stale server responses trigger state refresh using the structured error code, refresh failure offers retry, and epoch guards remain in place. The updated component tests check refresh call counts and polling of the replacement revision. No additional P1/P2 source issue was identified in this limited review. These are mocked component checks; real API/browser acceptance remains separate.

Runtime artifact prepared from the remediation source: `.tmp/w6-remediation-runtime.jar`, SHA-256 `c582fb52122d0c6aef06c2431e29aca6a8ddff1b1671bb744b033d9cd6b608a3`; source manifest `.tmp/w6-remediation-source-manifest.sha256`, SHA-256 `e367ec2f2ffc73465be122874ef485851397e7857691717ab5a6fef05ff0d5c3`. Artifact creation does not itself establish runtime acceptance.

Historical pre-audit assessment (superseded by completion audit in progress): all six findings have remediation and passing checks, including a real browser/API run with an unreachable provider endpoint. READY FOR OWNER REVIEW; Release Gate B remains OPEN because one pre-existing plan in the audited runtime database has multiple ACTIVE revisions and its disposition has not been approved or repaired. The application fix prevents the verified ordinary Apply path from creating further occurrences but does not retroactively repair that data. The 112-file backend source manifest had zero drift at final verification. At that historical snapshot no frontend production edits followed its final gates; completion audit subsequently identified an account-switch issue requiring a fresh frontend gate.

Current uncommitted source identity: HEAD remains `0f5d80b6bd2a7a1326a2c98f884fe78c3da19151`; FE `PlannerView.vue` SHA-256 `1c2a4d8d1336aa76ff0c441d9e1144941e9e6ceda27c157f52c6e3bf2cab08d6`, `PlannerFallback.spec.ts` SHA-256 `2b8a8485ccc1344af0308dd0befe75668fdec4cb82a05017d9e62de3aaead66c`. These identify the frontend source for the latest 215-test gate and Vite runtime; the recorded backend jar and main-source manifest are separate artifacts and do not identify FE source.

Completion audit final: backend clean gate passed 227/232 with five separately executed opt-in skips; FE 215/215 plus type-check/build passed. Independent FE re-review confirmed account changes invalidate prior epoch, stop polling and reset busy state, while old completions cannot reset the new epoch; real account-race browser test passed. Release Gate B stays OPEN for owner review and the unresolved existing data disposition. The data audit and safe repair proposal are complete; no repair was authorized or performed.
