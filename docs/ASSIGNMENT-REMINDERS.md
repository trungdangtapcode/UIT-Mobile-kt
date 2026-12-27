# Unsubmitted assignment reminders

The app checks Moodle assignments whose effective due date is in the next seven
days and groups verified pending work into one notification per Moodle account.
Healthy account scans and reminder attempts are at least eight hours apart by
their durable checkpoint. No AI connection or hosted notification backend is used.

## Selection and submission verification

The dedicated worker reads the current account's enrolled courses and calendar,
plus assignment definitions/submission status where their AJAX methods are
available, through the existing origin-scoped Moodle transport. Its source facade
does not expose uploads, save/finalize submission, messaging, Forum writes or
mark-read operations. Moodle's AJAX reads
use POST; request method alone does not identify a mutation.

For each active, visible course:

1. Match assignments to that exact course/account. Deduplicate assignment IDs
   within the course; equal IDs in different accounts remain separate.
2. Use the fresh, account-specific calendar `due` event when present. A `close`
   event never replaces the due date. Conflicting due events are unresolved and
   skipped. Calendar months covering the entire look-ahead window are fetched,
   including a month/year boundary.
3. Require `now < effectiveDue <= now + 7 days`. Missing/past deadlines and
   assignments not yet open are excluded. A passed course-level cutoff excludes
   a task without an authoritative personal due override; a personal extension
   is not discarded solely because the general cutoff has passed.
4. Read submission status for each eligible assignment. Explicit `new`, `draft`
   and `reopened` states can qualify, but locked/disabled attempts are suppressed.
   A submitted individual or team record suppresses personal reminders. A missing
   attempt qualifies only when explicit enabled/unlocked/edit-or-submit capability
   flags establish that the student can start; arbitrary missing/unrecognized
   responses stay unknown. An explicit submission extension is rechecked against
   the look-ahead window before including the task. If assignment/status AJAX
   methods are unavailable, a separate fallback accepts only a newly fetched
   assignment `due` event with `actionable=true` and an exact same-origin
   `action=editsubmission` action URL. Missing actions, grading actions, close
   events, ambiguous dates and unrecognized routes are not pending evidence.
   Each reminder item records whether its basis is submission status or a fresh
   calendar action. The action URL is parsed only, never opened.
5. Recheck the deadline window and the captured session before notifying. Removing
   or replacing the account session invalidates the read batch.

The [upstream Moodle 4.5 submission-status contract](https://github.com/moodle/moodle/blob/MOODLE_405_STABLE/mod/assign/externallib.php)
was inspected for optional individual/team records, capability flags and extension
metadata. This is upstream evidence, not a new authenticated observation of UIT's
server version. The production gateway fixture covers missing attempts, team
submission, disabled/locked states, numeric booleans and a later extension. An
HTML module-page fallback is disabled for background reads: opening a page with
`forceview=1` can have viewed/completion side effects and its parser historically
inferred a new submission from unrecognized text. The reminder facade uses only
AJAX reads. [Moodle's calendar action callback](https://github.com/moodle/moodle/blob/MOODLE_405_STABLE/mod/assign/lib.php)
suppresses submitted/nonparticipant work and exposes edit actions only when the
student can act; this supports the narrowly checked calendar fallback. The
[service declarations](https://github.com/moodle/moodle/blob/MOODLE_405_STABLE/mod/assign/db/services.php)
also show why a read function is not automatically callable over AJAX. No action,
view, edit, or completion URL is followed by this worker.

These are fresh reads, not a claim that an old calendar action flag proves an
assignment is still unsubmitted. Other than the documented unavailable-method
fallback, a read failure aborts that account's batch rather than sending a partially
verified reminder. Other linked accounts can still be
processed. Each account read is bounded by a two-minute timeout.

## Cadence and deduplication

`AssignmentReminderPolicy` defaults to a seven-day look-ahead and an eight-hour
interval. Its validated constructor parameters support policy tests and deliberate
code changes; this increment does not add a user-facing interval setting.

WorkManager runs a unique **15-minute local checkpoint tick**, with connected
network and battery-not-low constraints. A successful scan, including an empty
result, records its checkpoint; subsequent ticks perform no Moodle scan until
eight hours have elapsed. Thus the tick does not mean university requests or
notifications every 15 minutes.

An exact eight-hour periodic job could run slightly before the previous delivery
checkpoint becomes due, skip that pass and leave an approximately sixteen-hour
gap. Short checkpoint ticks avoid losing that entire period. Android still controls
when work actually runs: Doze, battery restrictions, no connection and force-stop
can delay the reminder. This is not an exact alarm or a guarantee of three alerts
per calendar day. See [Android's periodic-work guidance](https://developer.android.com/develop/background-work/background-tasks/persistent/getting-started/define-work).

The rolling comparison is `now - lastCheckpoint >= 8 hours`, not a calendar-day
or fixed clock-bucket comparison. Moving the clock backward does not enable an
immediate repeat. A successful empty scan is also throttled so accounts with no
pending tasks do not repeatedly query Moodle on every tick. A newly added task
or changed deadline may therefore wait until the next eligible account scan.

Delivery passes are serialized in process. The existing Room `delivered_alerts`
table holds one updatable checkpoint under an opaque hash of each account ID;
there is no new schema/table or unbounded record per tick/assignment. The
checkpoint survives app/process restarts and is deleted with that account's
snapshot. Notification tags use the same account identity, so updating one
account's alert cannot replace another's.

Before posting, the worker reserves its checkpoint durably. If storage fails,
nothing is posted. If posting then fails or the process is interrupted, the
reservation conservatively suppresses repeats for the interval; that can miss
one reminder, but avoids retry spam after an uncertain notification outcome.
Exactly-once delivery across Room and Android NotificationManager is not claimed.
An initially denied/muted notification permission consumes no checkpoint and
performs no university reads. A permission change during delivery can suppress
that reserved attempt until the next eligible interval.

Read failures remain eligible for retry. The worker uses a fifteen-minute
exponential retry backoff with at most two retries for a failing periodic pass;
later periodic ticks can try again. Previously reserved/delivered accounts remain
throttled while a different account retries.

The older 24-hour/1-hour deadline path excludes assignment-linked events and
assignment URLs, preventing a second reminder system from interrupting this
cadence. Other academic event reminders and grade updates retain their existing
behavior.

## Phone behavior and controls

- The dedicated **Unsubmitted assignment reminders** channel can be muted in
  Android notification settings. Existing app notification permission is required,
  including `POST_NOTIFICATIONS` on Android 13+; no permission prompt is initiated
  from a background worker. See [Android's notification permission contract](https://developer.android.com/develop/ui/views/notifications/notification-permission).
- A grouped alert shows up to five upcoming tasks with course labels and due
  times in `Asia/Ho_Chi_Minh`, plus a remaining count. Long/multiline names are
  bounded before constructing the system notification.
- Tapping opens the existing deadline inbox. This increment does not add a new
  assignment-specific navigation flow; that inbox uses the ordinary app snapshot
  and refresh path, while the reminder source independently verifies fresh status.
- Lock-screen public content is generic; course/task details use private
  notification visibility. Different accounts have separate notification tags.
- No further reminder is posted for a submitted task after the next successful
  status check. An existing grouped notification is canceled when a successful
  eligible scan finds no pending tasks. This is polling, not immediate remote
  submission-event delivery; the old notification can remain until that check or
  user dismissal. Account removal explicitly cancels its notification.
- Offline/expired/unsupported source responses never become invented pending
  tasks. A school-side change after the latest verified read cannot be detected
  instantaneously.

## Local verification

See the [deterministic verification record](research/evidence/assignment-reminders-verification.json)
for the local check result, 27 relevant tests (23 new), fixture boundaries and APK
checksum, and the [owner-authorized live follow-up](research/evidence/assignment-reminders-owner-live.json)
for actual UIT source and Android framework acceptance. The [preview APK](https://github.com/trungdangtapcode/UIT-Mobile-kt/releases/tag/v0.1.8-reminders-preview.1)
updates the existing UIT Mobile Preview package with the same signing certificate;
install in place to preserve its local accounts/data. Enable the reminder channel
and grant notification permission when testing on the phone.

The deterministic suite uses explicit synthetic fixtures and injected time. It
does not access university credentials or submit anything. The separately enabled
owner live test below uses actual UIT reads; neither suite sends alerts to the
owner's physical phone.

- Domain policy: seven-day and expiration boundaries, eight-hour threshold,
  clock rollback, explicit pending states, ownership, course visibility, personal
  due overrides versus close events, cutoff/extension handling and conflicts.
- Delivery: restart persistence through the ledger contract, concurrent passes,
  permission denial, account revocation, expiring/foreign results, cancellation,
  read failure isolation, empty-result cancellation, storage/post failures and
  empty-scan throttling.
- A simulated complete seven-day interval yields **21 grouped reminders** for
  continuously pending work at hours 0 through 160, then stops at the deadline.
  The simulation advances an injected clock; it is not a physical timing capture.
- A production Moodle gateway fixture verifies the permitted AJAX read methods,
  a calendar month boundary, fresh submission filtering and session invalidation.
  Separate unsupported-method cases verify calendar-action fallback and reject
  every module-page GET, submitted/nonactionable event, grading link and close
  event. These fixtures do not establish live UIT method admission.
- Room verifies checkpoint upsert, adapter recreation and account cleanup without
  deleting another account's state.
- Robolectric exercises the Android NotificationManager, runtime permission,
  muted channel, private/public content, bounded grouped text, stable account
  notification identities, deadline PendingIntent and WorkManager request policy.

Focused command, with JDK 21 and the local Android SDK configured:

```sh
./gradlew :core:domain:test --tests '*AssignmentReminderPolicyTest' --tests '*ScheduleTest' \
  :core:data:testDebugUnitTest --tests '*AssignmentReminder*' --tests '*OfflinePortalRepositoryTest' \
  :core:database:testDebugUnitTest \
  :app:testDebugUnitTest --tests '*AssignmentReminderNotificationTest' --tests '*AnnouncementNotificationTest'
```

### Opening a reminder

The immutable notification action delivers the deadlines route to the main
activity. The grouped assignment reminder and general 24-hour or one-hour
calendar alerts share this destination. Their pending intents remain distinct.
A warm delivery closes Assistant, the public announcement reader and
other full-screen tools, clears old return targets and resets the inbox to the
deadline list. The overdue widget has its own filter. Rotation retains the
selected destination after the original intent is consumed. This action opens
the list without opening a course module, acknowledging a message or submitting
anything.

Calendar freshness is scoped by account and Vietnam-local month. Failed reads
retain earlier events with a stale marker. Confirmed empty months replace old
events and a moved event keeps its stable identity. Stale calendar events
cannot generate a new reminder. The general alert worker also checks for a
successful refresh of the same account and month during the current pass.
If login expires before the calendar request, unverified months are flagged
as stale. Expiry during a multi-forum sync retains successful earlier reads,
marks the remaining sources as unresolved and stops starting new requests
with the expired session. The grouped eight-hour worker continues to use its
own fresh checks.

Run the activity tests locally with `./gradlew :app:testDebugUnitTest --tests '*WidgetNavigationTest'`.
For an isolated Android device with notifications allowed, the following test
posts a synthetic grouped reminder through Android's notification manager and
invokes the posted content intent while Assistant is visible. It restores the
language setting and cancels its own test notification. Use an account-free
test installation so normal startup sync has no signed-in services to contact.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class vn.edu.uit.mobile.ReminderNavigationDeviceTest vn.edu.uit.mobile.test/androidx.test.runner.AndroidJUnitRunner
```

Check that the result includes one executed test. A skipped test means the
notification permission or channel needs attention. This is a routing check.
Timing of the periodic worker and lock-screen rendering require separate tests.

For an unlocked, isolated Android 13 emulator, add `-e useNotificationShade true`
to the instrumentation command before the class selector. AndroidX
[UI Automator](https://developer.android.com/reference/androidx/test/uiautomator/UiDevice)
opens the notification shade. The test looks for the unique assignment
label in System UI and [taps its visible center](https://developer.android.com/reference/androidx/test/uiautomator/UiObject2).
It then checks that the upcoming list is selected, Assistant has closed
and Android has removed the notification. A missing or ambiguous label
fails the test. There is no direct-intent fallback for this option.
UI Automator is an instrumentation-only dependency.

A separate `StudentAssistantDeviceTest` exercises the Compose question,
permission, edit, follow-up and revoke flow with controlled local records.
For a preview build, use the same preview settings for both APKs and target
the preview test package. Run the following commands only against an
isolated emulator with no signed-in university accounts.

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest \
  -PpreviewInstall=true -PpreviewVersion=0.1.12-student-preview \
  -PpreviewAppLinkHost=trungdangtapcode.github.io
adb -e install -r -g app/build/outputs/apk/debug/app-debug.apk
adb -e install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -e shell am instrument -w -r -e useNotificationShade true \
  -e class vn.edu.uit.mobile.ReminderNavigationDeviceTest,vn.edu.uit.mobile.StudentAssistantDeviceTest \
  vn.edu.uit.mobile.preview.test/androidx.test.runner.AndroidJUnitRunner
```

With multiple emulators, replace `adb -e` with `adb -s <serial>`. Require two
executed tests with no ignored or failed cases. The command uses the app's
real notification channel. The test runner never submits a Moodle assignment.

On 2026-12-27, an isolated API 33 x86_64 Google APIs emulator ran
`ReminderNavigationDeviceTest.systemNotificationOpensDeadlineListOverAssistant`
from 12:27:59 to 12:31:59 UTC. AndroidJUnitRunner reported one executed test,
zero failures and zero ignored. The shell connection ended before printing
the final result. The emulator process continued and its TestRunner log
confirmed the result. The test observed the notification in
`NotificationManager.activeNotifications`, sent its content intent and
verified that the visible inbox replaced Assistant. This exercises the posted
notification action programmatically. A manual swipe and tap in the system
shade remains a separate device check.

The emulator used software CPU and GPU rendering, a 360 dp logical width,
disabled animations, a longer system watchdog timeout and fewer background
Google services. It had no university account. The later consolidation of the
same action for quiz deadlines was exercised by the Robolectric notification
and activity tests. No latency or battery conclusions follow from this run.

### Notification shade and private chat on Preview 0.1.12

The 2026-12-27 UTC rerun used account-free API 33 x86_64 emulators with the
Google APIs and AOSP system images. Both installed copies matched the APK's
SHA-256. The app ran in airplane mode. Each test created its own controlled
input. No university credentials, live assignment or AI provider were used.

| Device and build | UTC interval | Observed result |
| --- | --- | --- |
| Google APIs, updated preview | 15:29:42–15:31:54 | Both tests passed. System UI recorded a tap on notification 8403 and its removal. |
| AOSP, fresh installation | 15:34:18–15:39:18 | Both tests passed. Android reported slow responses during startup and displayed dialogs. |
| AOSP, repeated after startup | 15:41:25–15:42:58 | Both tests passed with motion disabled and no new unresponsive-app event during the run. |
| Google APIs, repeated upgrade | 15:41:37–15:44:30 | Both tests passed with 1× animation and 1.3× text, with no new unresponsive-app event during the run. |

These are four executions of the same two tests. Each runner reported two
tests and no ignored cases. The reminder test starts with Assistant visible.
Android recorded the posted notification, the new intent, the click and the
cancellation. Compose verified that the upcoming list replaced the chat.
The second test starts with a grade and scholarship question in the public
composer. It verifies that consent precedes any private read, that a follow-up
uses the edited target and that revocation clears the local conversation.

A separate Google APIs check installed 0.1.11 and then 0.1.12 with the
same application ID and signer. The package replacement broadcast completed
for both widget providers. Two cold starts from the deadlines URI reached
the upcoming filter. In the running activity the overdue widget selected
the overdue filter and a dated schedule URI selected 25 November 2026.
These checks used explicit ADB intents and the Android accessibility tree.
They do not test a third-party browser or a home-screen launcher tap.

The first software emulator restarted after losing the Android network
stack. An early upgrade also triggered an application-not-responding warning
during the widget broadcast. On AOSP the initial run showed slow responses
in both the app and System UI. The sampled main thread was waiting in the
Android renderer while a WorkManager service was pending. The dialogs were
acknowledged during recovery. The Android shell timed out waiting for the
cold-start activity before the correct screen appeared. These measurements
cannot establish phone startup time or rule out a performance problem.
A physical phone check remains open. The later runs used the same application
and test APKs and completed without intervening in the test UI.

### Actual owner-account follow-up

On 2026-11-07 at 23:04 UTC, the owner-authorized test authenticated through UIT
SSO and passed the resulting session to a separate JUnit process through stdin.
The password was used only for the official sign-in. The temporary Chromium
profile was removed; the JVM did not persist the university session. The live test
code is excluded from the APK and skips by default unless
`UIT_REMINDER_OWNER_LIVE=1` is explicitly set. Credentials are not command-line
arguments, provider context, committed fixtures or public evidence.

The exact production `MoodleAssignmentReminderSource` found pending work from the
real account. UIT accepted course-overview and monthly-calendar reads; assignment
definitions returned `servicenotavailable`. Consequently this run genuinely
exercised the fresh student calendar-action fallback, rather than substituting
fixture responses or claiming direct submission API support.

The same production delivery coordinator, Room ledger and
`AssignmentReminderNotifier` posted a grouped notification through Robolectric's
Android NotificationManager. Its private visibility and deadline navigation were
checked. An immediate second pass made no further university reads and did not
duplicate the alert. The authenticated HTTP interceptor allowed only the exact
Moodle AJAX endpoint and five read function names. No module page, action URL,
submission, message or completion request was allowed.

JUnit reported **OK (1 live test)**. The private item list remains outside the
repository; public evidence omits assignment names, course codes, identifiers,
record counts, cookies and session keys. This live follow-up changes the earlier
source-admission status: the calendar fallback is now verified against the owner's
actual UIT session. Physical Android scheduling remains separate.

No physical Android device was connected during implementation. Host tests cannot
establish Itel/OEM background execution, sound/vibration presentation or actual
eight-hour delivery under Doze. On a phone, install the preview, permit the reminder
channel, use a legitimate pending assignment and record actual arrival times,
source changes and navigation. During ordinary authorized coursework, observe whether a legitimate submission
stops later alerts. Do not create, submit or modify university records solely
for this acceptance test; use a separately authorized test environment for writes.

Do not dispatch or rerun CI for iterative verification; run relevant checks locally. No AI
API key or live subscriber inference is involved in this feature.
