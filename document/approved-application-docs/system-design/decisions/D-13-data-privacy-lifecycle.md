# D-13 — Data Privacy, Retention and Lifecycle

- **Decision status:** ACCEPTED for the policy principles below; operational details remain OPEN where marked.
- **Decision source:** Project owner decisions previously recorded in this D-13 source file; the original decision date was not recorded.
- **Implementation status:** PENDING — incremental delivery across existing and future waves.
- **Scope:** Cross-cutting; applies to local and cloud operation.
- **Blocks final product acceptance:** Yes, until implementation and deployment controls are verified.
- **Blocks W3 implementation:** No.

## Accepted decisions

1. **User-owned learning history:** Retain learning history without a time limit while the account remains active. This does not override the account-deletion decision below.
2. **Account deletion:** Delete the account immediately when the user requests deletion; there is no recovery grace period. The account and its user-owned data must no longer be available through the application after the deletion operation completes.
3. **AI provider privacy contract:** Local and cloud AI providers must follow the same application privacy contract. Send only the minimum pseudonymous numerical learning facts needed for a request. Do not send account credentials, password hashes, or direct identifiers as model input. Do not log raw prompts or provider request payloads.
4. **Audit retention:** Keep audit records only for a bounded period, with retention defined by audit category rather than one unlimited global policy.
5. **Local operation:** Privacy and lifecycle controls apply in local deployments as well as cloud deployments. Local operation is not an exemption.

## Required lifecycle behavior

- Enforce owner-scoped access to learning data and prevent administrative access from becoming an implicit student-data bypass.
- Keep application credentials separate from learning data and AI inputs. Password hashes are authentication material and must never be sent to an AI provider.
- Apply the same minimization, logging, and retention rules before data is sent to any configured provider. A provider adapter must not weaken the shared contract.
- Do not retain raw prompts or provider payloads in application logs. Operational logs may contain request identifiers, error codes, and timing only when these do not expose personal or learning content.
- On account deletion, remove or irreversibly de-identify account-linked learning data and credentials in the active application store as part of the completed deletion operation. Do not retain user-owned learning history merely because its normal retention is unlimited.
- Audit records must have a category, an approved bounded retention period, and a defined expiry/deletion behavior. Any audit data retained after account deletion must not permit the deleted user's identity or learning history to be reconstructed.
- Protect data in transit with HTTPS in deployed environments, keep secrets outside source control, apply request rate limits, and maintain backups with access controls.

## Details still requiring an explicit owner decision

These items are not specified by the accepted principles above and must not be guessed by implementation:

| ID | Open question | Needed before |
|---|---|---|
| D-13-A | What is the maximum retention period for each audit category, and which categories are required? | Audit lifecycle implementation and final acceptance |
| D-13-B | How must account deletion propagate to backups, exports, and any provider-side data, and what completion boundary can the application guarantee? | Public use and deletion acceptance |
| D-13-C | May any minimal security or compliance audit record survive account deletion? If so, which fields may remain and for how long to prevent re-identification? | Account deletion implementation |
| D-13-D | Which deployment controls, rate limits, backup protections, and restore checks are required for the target public environment? | Public deployment |

Until these details are resolved and evidenced, the accepted principles guide implementation, but D-13 is not a public-launch approval. Record each resolution with its decision source and date before changing this section.

## Implementation and acceptance evidence

Implementation is incremental. Each wave that stores, exports, logs, backs up, or sends user data to an AI provider must identify its D-13 obligations in its plan and report the checks actually completed in its dev-note. Final acceptance requires evidence for account deletion, audit expiry, provider payload minimization, log redaction, owner isolation, and deployment controls. Planned checks are not evidence of completion.

**Related register:** [D-13 in the decision register](../08-decision-register.md#decisions-requiring-owner-approval).
