# W2 — Dev note: availability

**Report date:** 2026-12-14 · **Status:** PR #3 review fixes implemented and retested. Re-review and owner acceptance pending. · **Baseline:** plan [W2-availability](../dev-plan/W2-availability.md)

The PR #3 follow-up fixes pending-command recovery after reload or navigation, conflict handling on retry, and revision of a conflicting Quick Mark. See the [review regression report](W2-availability/test-plan-report.md#pr-3-review-regressions) and [acceptance disposition](W2-availability/acceptance-criteria.md). Implementation changes are limited to the Vue view and the Pinia store.

## Sections

1. [Root Requirements](W2-availability/requirements.md)
2. [Detail Design](W2-availability/detail-design.md)
3. [Evidence](W2-availability/evidence.md)
4. [Acceptance Criteria](W2-availability/acceptance-criteria.md)
5. [Test Plan and Report](W2-availability/test-plan-report.md)
6. [Minor ADR](W2-availability/minor-adr.md)

The plan links here for runtime evidence: [plan evidence](../dev-plan/W2-availability/evidence.md) and [plan test report](../dev-plan/W2-availability/test-plan-report.md). See [open policy decision D-13](../../approved-application-docs/system-design/08-decision-register.md).
