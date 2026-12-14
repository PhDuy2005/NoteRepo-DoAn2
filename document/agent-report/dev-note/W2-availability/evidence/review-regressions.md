# PR #3 review regression evidence

| Finding | Root cause and implementation |
|---|---|
| 01 | A week load cleared the error that controlled the mutation retry button. The view now renders pending recovery from store command state. Reloads and SPA remounts retain the captured request, version, idempotency key and confirmation. The store keeps the existing single-flight and auth-generation guards. |
| 02 | The generic retry handler lacked the original mutation context and did not reopen the conflict dialog. The store retains command context and can deliver a result after navigation. The view uses the returned conflicts and fingerprint, asks for explicit confirmation, and uses a new command for that confirmation. Stale and definitive rejection restore the draft; committed response plus refresh failure offers a read-only reload. |
| 03 | Revising a Quick Mark dismissed the conflict without putting the original values in the form. The view now restores the original one-off input as a create draft, including 00:00 and 24:00. If an unrelated draft exists, the store parks it and offers explicit restoration. A session change clears the parked draft and pending mutation state. |

Production changes are in [availabilityStore.ts](../../../../../FE/src/stores/availabilityStore.ts) and [AvailabilityView.vue](../../../../../FE/src/views/AvailabilityView.vue). Regression changes are in the adjacent store/view specs and the [browser harness](../../../../../FE/scripts/w2-availability-browser.test.cjs).

## Reproduce the browser run

The final run used Node 22.22.2, `playwright-core` 1.66.0, Chrome 158.0.8127.108, Vite on port 15173, Spring Boot on port 18781 and MySQL 8.0.45 on port 33322. The baseline Vite process served a Git archive of `9a7ea6b` on port 15174 and connected to the same API. The harness creates fresh synthetic users, creates each profile using the W1 API and routes browser-originated requests through the real Spring Boot service.

Set `W2_TEST_CHROME` to a local Chrome executable, and make `playwright-core` available to Node, for example through `NODE_PATH`. Set `W2_TEST_UI` and `W2_TEST_API` if using other ports. The frontend must use that API address and the API must allow the frontend origin. Run against an isolated schema with the current migrations.

```powershell
# In FE, for the same ports as the recorded run
$env:VITE_API_BASE_URL = 'http://127.0.0.1:18781/api/v1'
npm.cmd run dev -- --host 127.0.0.1 --port 15173 --strictPort

# In a second shell, from the repository root
$env:NODE_PATH = Join-Path $env:TEMP 'edumate-w2-isolated\pw\node_modules'
$env:W2_TEST_CHROME = 'C:/Program Files/Google/Chrome/Application/chrome.exe'
node --test FE/scripts/w2-availability-browser.test.cjs
```

## MySQL verification

Read-only observations after run `713ce190` on schema `edumate_review_b5c45a17`. The replay fixture finished at version 3 with one archived row and no active blocks. Its three availability receipts plus one W1 profile receipt each occurred once. The conflict fixture had two active blocks, version 2 and one overlap audit. The refresh fixture had one active block at version 1. The Quick Mark revision left just the original block at version 1. The second account had no Availability blocks, version 0 and one W1 profile receipt after replay.

Replace the fixture prefix with the value printed by a new browser run. The original query was executed by piping the SQL below into `mysql.exe --protocol=tcp -h 127.0.0.1 -P 33322 -u root edumate_review_b5c45a17` on the isolated QA server.

```sql
SELECT u.username, p.input_version,
  (SELECT COUNT(*) FROM busy_block b WHERE b.owner_id=u.id) AS block_rows,
  (SELECT COUNT(*) FROM busy_block b WHERE b.owner_id=u.id AND b.archived_at IS NULL) AS active_blocks,
  (SELECT COUNT(*) FROM command_receipt r WHERE r.owner_id=u.id) AS receipts,
  (SELECT COUNT(*) FROM manual_override_audit a WHERE a.owner_id=u.id) AS audits
FROM app_user u JOIN student_profile p ON p.user_id=u.id
WHERE LEFT(u.username,11)='w2_713ce190' ORDER BY u.username;

SELECT r.operation, COUNT(*) AS receipt_rows
FROM command_receipt r JOIN app_user u ON u.id=r.owner_id
WHERE u.username='w2_713ce190_replay'
GROUP BY r.operation ORDER BY r.operation;
```

The browser suite intercepts network responses to reproduce uncertainty. For response loss after commit, it first forwards the mutation to the actual server and waits for its response. Route-level account switching was exercised in Chrome, while the late retry response after switching accounts was exercised in the store suite. The earlier populated V3 upgrade and mobile checks retain their historical evidence. D-13 is open.
