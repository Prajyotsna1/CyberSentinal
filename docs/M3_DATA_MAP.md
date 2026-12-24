# Connected account data map for review

**Draft for privacy and backend review. No production approval.** Build 44 ships no network permission, Firebase SDK or account UI in any regular package. The [isolated Connected sandbox](M2_M3_BUILD42.md#m3--account-sandbox) is the only Android package with a test transport. Only the signed-in tester can explicitly enable sync. The [callable](../backend/index.js) refuses non-emulator execution. The demo has a dedicated [deny-all rules file](../backend/firestore.rules). The repository's legacy rules and any existing deployments are unchanged.

## What moves when

| User choice | Proposed data flow | Local consequences |
| --- | --- | --- |
| Continue offline | No account request | Guest history stays in the existing encrypted store. No sync work |
| Choose account after disclosure | Email and password sent only to Auth. Auth owns verification, password resets, login state and tokens | No automatic uploads. No legacy account restoration |
| Enable sync | Bind approvals to this verified sign-in and consent version 1 | No scan or bulk upload. Disabling removes approvals. After process death, opt in again to see remaining work for the same owner |
| Review a summary | Show the exact [v1 fields](../app/src/connected/java/com/example/scamcallmonitor/accounts/SyncSummary.kt) and deadline. Amount starts excluded | Approval applies to that snapshot only. The amount must match a second confirmation |
| Sync this summary | Authenticated callable receives a create or edit. The caller cannot choose a user path | Keep the local original. The encrypted queue removes the payload after a terminal outcome |
| List and import | List returns up to 25 identifiers with revision and dates per page. Selecting one fetches that summary. A separate confirmation creates a local copy | Preserve the original deadline and label it as imported. Reject a different selection, changed revision, changes to any previewed field including amount, revoked consent, local collision or expired copy |
| Delete on this device | Existing local delete only | A separately synced remote copy can remain |
| Delete online | Send only operation, consent version, operation ID, summary ID, original save and expiry times. A marker replaces content through expiry | The local copy stays. Pending edits cannot replace a deletion |
| Sign out or disable sync | Cancel work for the old login. Report the number of unconfirmed deletion requests | Clear the in-memory queue and encrypted journal and invalidate pending reviews. Previously imported records stay until expiry or local deletion |
| Access revoked during a request | An explicit authentication or verification rejection from the callable ends the sandbox session on the next request. There is no background polling | Drop the open review, list, approvals, token and encrypted queue. Keep local history. Network failures and individual missing summaries do not sign the user out |
| Delete account and cloud data | Require a fresh password login and explicit confirmation. Lock writes, disable identity, revoke sessions, purge summaries and markers, delete identity, remove job | The sandbox and browser report success only on a confirmed reply. An offline reset cannot confirm server deletion |

## Version 1 contract

The [example fixture](../backend/test/summary.json) uses synthetic values. Fields and IDs are checked by the [server contract](../backend/contract.js) and [Connected mapper](../app/src/connected/java/com/example/scamcallmonitor/accounts/SyncSummary.kt).

| Field | Type and rule |
| --- | --- |
| schemaVersion | Integer 1 |
| id | Canonical lowercase random UUID v4. The document ID matches it |
| savedAt, expiresAt | Integer Unix milliseconds. The first save cannot be in the future. Expiry is exactly 30 days later. These dates cannot move on edit or import |
| revision | Positive integer through 2,147,483,647. Start at 1 and advance by one. A stale write requires review |
| category | PAYMENT when the PAYMENT_REQUEST cue is present, otherwise MESSAGE |
| cues | One to 16 distinct fixed detector kind IDs in review order. Duplicate kinds from linked items collapse. Source labels, item numbers and offsets stay local |
| intent | PAY, RECEIVE or UNSURE. Only UNSURE is valid without a payment request |
| paise | Optional positive integer through 9,007,199,254,740,991. A separate affirmative amount flag is mandatory when present. Larger local amounts can only be omitted |

Only reviewed and saved check summaries are eligible. The cloud schema cannot represent an audio coverage gap, so the mapper declines incomplete audio. An import has one set of cues with no original input type. It cannot recover the source material or reconstruct linked item boundaries. The detector evaluates the labels locally. Exclude unreviewed or legacy records, caller rules, all phone data, names, payees, credentials, contact lists, text, recordings, transcripts, screenshots, payment links, PDFs, free-form fields and Lab exercises.

## Server-only metadata and retention

The design follows the [Firebase callable protocol](https://firebase.google.com/docs/functions/callable) and [session revocation guidance](https://firebase.google.com/docs/auth/admin/manage-sessions). Server access requires separate review because the Admin SDK operates outside [client security rules](https://firebase.google.com/docs/firestore/security/rules-conditions). The [Auth emulator](https://firebase.google.com/docs/emulator-suite/connect_auth) is for synthetic local tests.

- The UID comes from verified authentication. Firestore uses `users/{uid}/summaries/{id}`. The envelope carries the random ID, expiry and latest operation UUID for exact retries alongside the summary. A deletion marker stores only ID, expiry and deletion state. Login email and credentials never enter the document.
- The client envelope includes the operation, consent version, random operation ID on mutations and separate amount flag on uploads. Requests are limited to 2,048 bytes of decoded JSON. The server can validate the flag and values. It cannot prove a person saw or accepted a particular disclosure, that a device clock is accurate, or that client-provided timestamps reflect the real first save.
- Reads and writes enforce expiry before cleanup. A 15-minute scheduled handler requests up to 250 expired documents and 20 outstanding account jobs per sweep. Cleanup tests invoke the worker directly. While deletion is outstanding, a user document holds a write-blocking marker and the server request time in Unix milliseconds. The first scheduled failure changes the marker from true to `retry` and records the last sweep time as `retryOrder`. Both markers deny account operations. The next sweep alternates new jobs with the least recently attempted retries. Legacy boolean locks remain eligible. Successful deletion removes this metadata with the user document.
- The [cleanup worker](../backend/jobs.js) reports aggregate completions, failures, requeue failures, purges, the age of the oldest expired summary and the greatest known request age on the inspected pages. These ages describe the work seen before cleanup. A failed job or page overflow produces a pending warning. A failed sweep emits a generic error. No account identifiers or document paths are included by the handler. Production scheduling, backlog alert delivery, operational access controls, backups and erasure timelines still need review.
- Android retries at most three attempts per approved operation, with the same operation ID. A caller must schedule each attempt and provide a current verified session. A conflict stops retries. The opt-in test client stores at most 128 records in one Android Keystore encrypted journal in no-backup storage. Only pending uploads retain their approved fields. The remaining state includes owner UID, consent version, summary ID, operation ID, save time, revision, deletion flag, attempt count and status. Recovery requires a new verified login and explicit enablement. Loading drops expired or mismatched rows. Retry requires a separate action. There is no second Firestore cache. There is no background local expiry sweep while the test app is closed. Cancellation cannot retract an already accepted server operation.

## Required before enabling anything

Review and sign off the schema, language disclosures, amount consent, provider terms, region, least-privilege IAM, retention, diagnostics, backup policy, account and local reset behaviour, purge monitoring, abuse controls and independent web deletion route. Test sign-in, sign-out, interrupted deletion and cross-device recovery with a dedicated staging project and actual devices. Inspect request bodies, logs, backups, guest traffic and the other D6 cases. The local Auth emulator prints synthetic verification and reset links. Keep these logs private and use only generated identities. Do not deploy this demo project or apply these rules to an existing project.
