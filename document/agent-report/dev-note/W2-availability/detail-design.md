# Detail Design — observed implementation

[Index](../W2-availability.md) · [Plan design](../../dev-plan/W2-availability/detail-design.md)

The final implementation uses Flyway V4 for sleep preferences and busy blocks, repository interfaces for runtime queries, transactional version checks and idempotency receipts, and computes slots on read. The Vue weekly calendar presents seven days on a 24-hour axis with sleep/free/busy intervals; busy forms use HH:mm and permit 24:00 as an end. Quick mark controls state exact half-day ranges and whole day. The API and browser used isolated MySQL schemas and fictional accounts; API fixtures used `example.invalid` email addresses where accepted.

No runtime query boundary violation was observed. Migration and real API behavior are recorded in [Evidence](evidence.md); design intent remains in the [plan](../../dev-plan/W2-availability/detail-design.md).