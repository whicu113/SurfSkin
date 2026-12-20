# Scheduled Messaging – Red-Team & Reliability Notes

Scope: scheduled sending for Mail and Kanäle via the persistent outbox
(`OutboxLogic`, `ScheduledSendWorker`, `CommunicationExecution`, `CommunicationStore`).
Delivery is **at-most-once from the local side**: after an ambiguous send the item becomes
`UNKNOWN` and is never resent automatically. No exactly-once guarantee is claimed.

| # | Failure scenario | Effect without mitigation | Mitigation in SurfSkin | Test / limitation |
|---|---|---|---|---|
| 1 | Device reboot | WorkManager work and alarms would be lost. | Outbox is persisted to `filesDir/communication_outbox_v1.json` (+ `.bak`) before WorkManager is enqueued. WorkManager persists one-time work across reboot. | Covered by design/codec test; reboot itself is not device-tested. |
| 2 | Force-stop | The app and WorkManager can be stopped by the user; nothing runs until the app is opened again. | Outbox keeps `SCHEDULED`; the next WorkManager run or "Jetzt senden" processes it. | Limitation: no wake-up during a force-stop; documented in the UI notice. |
| 3 | Process death mid-send | Item could stay `SENDING` forever or be resent. | `SENDING` has a lease. On worker start or after the lease, `recoverStaleSending`/`recoverInterruptedSending` moves it to `UNKNOWN`, never back to `SCHEDULED`. | `stale sending lease...`, `interrupted sending is recovered as unknown`. |
| 4 | Network loss before sending | Send fails. | WorkManager requires `NetworkType.CONNECTED`; a confirmed failure is `FAILED`, retried only up to `MAX_RETRIES = 3` with backoff. | `retry only works for failed items with attempts left`. |
| 5 | Network loss after sending, before confirmation | Message may exist on the server. | Any exception after `beginSend` marks `UNKNOWN`. UI asks the user "Angekommen" / "Nicht angekommen"; no automatic resend. | `ambiguous send becomes unknown and is never retried automatically`, `resolveUnknown...`. Limitation: no server-side idempotency lookup exists in IServ. |
| 6 | Authentication/token expiry | Real server send may fail. | Native scheduling is only offered in demo mode. In the real IServ mode the capability is `UNSUPPORTED` and the action is hidden; the worker marks a stray item `FAILED` and never pretends success. | UI capability gate; worker branch. |
| 7 | Duplicate worker | Two workers could send the same message. | Unique work name `communication_outbox_<id>` with `ExistingWorkPolicy.REPLACE`; the state machine only allows `SCHEDULED -> SENDING` once. | `duplicate beginSend is rejected`, `beginSend...`. |
| 8 | Double alarm / second trigger | Same as above. | No `AlarmManager` exact alarms are used for messaging; WorkManager only. | — |
| 9 | Manual clock change | Early or late send; items look stuck. | Delivery checks `scheduledAtMillis` only at execution; `isDue` requires `now >= scheduledAt`. WorkManager may run early/late under clock changes. | Limitation: exact wall-clock timing depends on Android. `isDue...` test. |
| 10 | Timezone change | Preset times shift unexpectedly. | All preset computations use explicit `Europe/Berlin` and `ZonedDateTime` (DST-aware), not device local time. Stored epoch stays absolute. | `DST spring transition...`, `DST autumn transition...`, `timezone change...`. |
| 11 | Doze mode | Work could start late. | WorkManager defers until maintenance windows; UI notice says the device must be on and online. No exact alarm permission is requested for messaging. | Limitation: delivery may be delayed; stated in UI. |
| 12 | Snooze expiry while app is closed | Snoozed item never returns. | Snooze is persisted and restored both by `SnoozeRestoreWorker` and on app open/resume (`restoreDueSnoozes`). | `restore splits pending and due...`; worker path not device-tested. |
| 13 | Reboot / worker race on snooze | Duplicate notifications. | Removing the expired snooze from persistent state happens once; re-enqueue only if still pending after clock changes. | Limitation: duplicate notification possible if two runs overlap before persistence completes. |
| 14 | Corrupt JSON after crash | Lost outbox. | Atomic temp-file write with `.bak` fallback; malformed entries are skipped and unknown statuses become `UNKNOWN`. | `codec roundtrip...`; malformed JSON test. |

Known honest limitations:
- Exactly-once delivery is not possible without server idempotency.
- Native scheduling/sending is only functional in Demo-Modus. Real IServ integration uses the
  authenticated WebView and does not offer scheduled send.
- Force-stop and Doze can delay delivery; the UI explains the device and server dependency.
