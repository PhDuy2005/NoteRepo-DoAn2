# Minor ADR — QA decisions and boundaries

[Index](../W2-availability.md) · [Plan decisions](../../dev-plan/W2-availability/minor-adr.md)

## QA choices

- **QA-01 — Isolated fixtures.** Use loopback MySQL with distinct browser and legacy schemas/users, fictional browser usernames, API fixture emails under `example.invalid`, and temporary credentials. This kept tests separate from ordinary application data. Credentials/scripts stay outside the repository.
- **QA-02 — Evidence aggregation.** Preserve independent API harness counts separately because overlap between suites is possible. Report each JSON artifact rather than claiming a deduplicated scenario total.
- **QA-03 — Quick mark labels.** The agreed UI-only correction states the actual half-day ranges, 00:00–12:00 and 12:00–24:00; ranges and whole-day behavior are unchanged. No owner decision is needed for this reversible wording correction.

## Remaining owner decision

D-13 retention policy remains open as recorded in the approved decision register. This QA note neither selects nor implies a policy. See the [plan ADR](../../dev-plan/W2-availability/minor-adr.md).
