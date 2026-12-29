# UIT Mobile

A standalone Android phone app for UIT Moodle and the current UIT student portal.
The app builds from this repository and connects directly to the UIT services.
Read the [Privacy Policy](https://trungdangtapcode.github.io/uit-mobile/privacy/) or the
[Vietnamese version](https://trungdangtapcode.github.io/uit-mobile/privacy/vi/). The
[repository copy](docs/PRIVACY-AND-TERMS.md) is available alongside the
[proposed Terms of Use](docs/TERMS-OF-USE.md).
See [NOTICE](NOTICE) for third-party attributions and the
[implementation plan](docs/plan/README.md) for the project's original design.
For the course project, start with the [SE114 installation, demo and code walkthrough](docs/SE114.md).
The [SE114 Deep Links seminar](docs/seminars/se114-deep-links/README.md)
includes the slides, Beamer sources, teaching notes, and phone demonstration.

The app has five destinations: Today, Schedule, Courses, Deadlines & Inbox, and
Academic. It supports current UIT SSO and linked undergraduate/graduate legacy
Moodle accounts. Courses and Portal use a temporary sign-in WebView. The
separate Forum sign-in form handles credentials in memory. Moodle and UIT
Portal sessions are encrypted with an Android Keystore AES-256-GCM
key before being stored in DataStore.

## Interface and previews

To read the policy offline before signing in, tap the profile icon and choose
**Privacy policy**. If you have already connected an account, open the settings
icon in Profile and choose **Privacy policy**. The reader includes shortcuts to
the data removal instructions and the developer contact.

Tap the toolbar account icon to view the linked student's **Profile**, including
personal, family, academic, health and insurance information. Account management
and appearance settings are available through the profile's settings button.
See [student profile](docs/STUDENT-PROFILE.md) for account selection and memory-only
handling of these details.
Uploaded profile documents can be opened in an in-app image viewer with pinch
zoom, double-tap, pan and fit controls. Scan images stay in memory while viewing.

Academic also includes read-only **Tuition**, **Procedures** and **Graduation**
views using the linked UIT Portal session. See [student services](docs/STUDENT-SERVICES.md)
for behavior, offline caching and validation. No applications or payments are sent
by these new views.

The Compose interface is designed for portrait Android phones at 360dp, 390dp
and 412dp widths. It uses UIT blue, the transparent lotus/orbit emblem, bundled
IBM Plex fonts and a subtle campus background. Frames keep three small cut corners
and a larger physical bottom-right cut.

Dark appearance and Device colors are enabled by default when no preference has
been saved. Android 12+ derives colors from the device wallpaper; earlier Android
versions use the UIT dark palette. Explicitly saved appearance choices are retained.

Five bottom destinations share a single-column phone layout: daily timetable and
submissions, Day/Week/Month scheduling, course materials, deadlines/messages and
academic records. Conversations open as a separate phone view with Back navigation.

**UIT Forum** opens from Inbox. Browse public categories as a guest, search
for a reply, navigate long topics and retain local saves and reading positions.
The separate [Forum account](docs/FORUM-ACCOUNTS.md) controls member actions.
Moodle and Portal sessions are not forwarded to Forum. See the
[Forum reader](docs/FORUM.md) and [remaining parity checks](docs/research/UIT-FORUM-PARITY.md).

Two home screen widgets show the next class or today's remaining classes and the
closest deadline from saved data. Add them through **Account icon → Settings →
Home screen widgets**, or the launcher's widget picker. See [home screen widgets](docs/HOME-WIDGETS.md)
for resizing, offline behavior and background update limits.

Courses includes optional **Analyze assignment & checklist** and **Ask course
text** workflows. They use explicitly selected saved descriptions or pasted text,
direct OpenAI access (the default) or an optional HTTPS gateway, with inspectable
source quotes. Direct mode uses a personal API key entered on the phone and needs
no hosted backend. Personal checklists
are saved locally. Verified offline documents include basic PDF text and notebook
source extraction, with format/size limits. See
[Study AI setup and limits](docs/STUDY-AI.md).

[Course passage search (#52)](docs/COURSE-RETRIEVAL.md) adds local BM25 over selected
verified downloads, exact cell/line source inspection and experimental opt-in
Direct semantic/RRF modes. See [measured research](docs/research/COURSE-RETRIEVAL.md)
and [the original remaining gates](docs/research/SEMANTIC-COURSE-SEARCH.md#november-5-implementation-increment).
Issue #52 remains open for page-aware PDF navigation and broader evaluation.

[UIT Assistant](docs/UIT-ASSISTANT.md) supports two ways to check an answer.

- **Public UIT sources** can search selected feeds, CTSV archives and the public
  Forum. Without an AI connection, online workspaces show original excerpts and
  dates. A configured AI service can summarize public evidence. A [pinned Forum
  topic](docs/FORUM-AI.md) stays within its selected post window.
- **My UIT data** uses a chosen account and explicit permissions for grades,
  classes, deadlines or tuition. Questions and calculations run on the phone
  without an AI key. Reported grades and editable what-if results are separate.

See the [real-source questions](docs/UIT-ASSISTANT-LIVE-TESTS.md) and
[measured results](docs/research/ASSISTANT-DISCOVERY-EVALUATION.md) for the
tested cases, source coverage and remaining device and provider checks.

**Knowledge maps** creates an editable concept map from explicitly selected
course text, with labeled directed relationships and inspectable source copies.
Reviewed maps reopen offline. See [usage, limits and phone/model evidence](docs/KNOWLEDGE-MAPS.md).

**AI quiz & flashcards** creates an editable, source-linked draft from explicitly
selected cached text. Save reviewed sets for offline practice, inspect historical
evidence and track multiple-choice correctness separately from flashcard recall.
See [practice setup and data boundaries](docs/AI-PRACTICE.md) and the
[evaluation record](docs/AI-PRACTICE-EVALUATION.md). Human semantic quality review
of the synthetic evaluation fixtures is still pending.

See the [phone preview gallery](docs/design/README.md) and
[mobile scope](docs/design/MOBILE.md). Previews render on a rootless server without
an emulator. Older layout experiments are historical, not current product targets.

## Build and run

Use JDK 21, Android SDK platform 36 and build tools 35.0.0. The checked-in Gradle
wrapper downloads Gradle 8.11.1 and verifies its SHA-256 checksum. Android 8.0
(API 26) or newer is required on the device.

Set `ANDROID_HOME` to your SDK directory, or create an untracked `local.properties`:

```properties
sdk.dir=/absolute/path/to/Android/Sdk
```

```sh
./gradlew :app:assembleDebug
./gradlew :app:installDebug
```

Open **Account icon → Settings → Sign in with UIT SSO**. The browser
captures Moodle identity, then connects UIT Portal using the same SSO session. Legacy
accounts use separate login sessions. Grant notification permission when offered.
No real credentials, captured cookies, or API tokens are included in this project.

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

For rootless SSH development, ADB tunneling, breakpoint debugging, and the limits
of Compose Live Edit, see [Debugging over SSH](docs/DEBUGGING.md).
The current command-line workflow builds and installs a debug APK; a live-update
development environment has not been configured.

## Verification

```sh
# JVM protocol, security, parser and domain tests, without an Android SDK
./gradlew -Pheadless test check

# Full Android build, Room/MVI/repository tests, Android lint and static checks
./gradlew :app:assembleDebug check

# Apply the Kotlin formatter
./gradlew -Pheadless formatKotlin
```

JUnit 5 covers pure Kotlin modules. Android unit tests use JUnit 4, Robolectric,
coroutines-test and Turbine. Static checks include ktlint, Detekt's coroutine and
potential-bug rules, and a dependency-boundary check. Room exports its versioned
schema under `core/database/schemas/`.

See [testing without a local Android device](docs/HOST-ANDROID-TESTING.md) for
Compose image rendering, authorized live integration on the host JVM, SSH
environment-variable tips and the distinction from CI emulator/device tests.

## Behavior

* Screens observe Room snapshots immediately. A partial refresh keeps earlier
  deadlines for failed months and news for failed course forums. Stale items
  remain labeled until a successful read replaces them. Calendar retry is
  available from Today, Schedule and Inbox.
* [Phone motion](docs/design/PHONE-MOTION.md) shows date changes, selected
  tabs and the return from a Forum topic. The system animation duration scale
  controls transitions.
* Authenticated requests are restricted to HTTPS and their exact portal origin.
  Every redirect is checked before cookies are attached. A 303 after a write is
  followed with GET; writes are never replayed across 307/308 redirects.
* Files are inspected for login HTML before writing, streamed to a temporary file,
  hashed with SHA-256, and renamed atomically. Verified local copies can be opened
  offline through a restricted FileProvider. Account removal deletes its cache.
* The schedule uses `Asia/Ho_Chi_Minh`, UIT's ten lesson periods and four exam
  shifts. Cancellation notices match the exact class, date and overlapping
  periods. Make-up sessions, exams and Moodle deadlines appear together.
* File uploads require a confirmation dialog. The action uploads and saves the
  file; assignments configured with a separate final submission step still need
  that step in Moodle. Private messages are never automatically retried.
* WorkManager refreshes periodically with network and battery constraints.
  [Unsubmitted assignment reminders](docs/ASSIGNMENT-REMINDERS.md) verify Moodle
  status for deadlines within seven days and group alerts on an eight-hour
  checkpoint per account. Room persists the cadence. Other academic reminders
  retain their 24-hour/1-hour windows. Android controls actual execution time;
  these are opportunistic notifications, not exact alarms.

## Validation limits

The implementation is tested against deterministic fixtures and mocked HTTP,
including cases ported from the CLI's tests. Authenticated Moodle-to-Portal SSO
and current academic response schemas were checked with an authorized UIT account.
See [authentication and Android compatibility](docs/AUTHENTICATION.md) for the flow,
scoped TLS compatibility fix, native WebView smoke test and validation boundaries.
Legacy DAA fixtures remain synthetic Drupal examples. Moodle write permissions,
legacy sign-in and behavior on individual phone models still need validation.
No live submissions or messages were sent during implementation.

Unavailable Moodle student AJAX methods fall back to supported HTML parsers;
unsupported writes and inbox capabilities report a typed error rather than
inventing a successful response. Optional OEP integration and an iOS target are
not enabled. The reusable core is JVM Kotlin; the shipping shell is Android.

See [implementation coverage](docs/IMPLEMENTATION.md) for module responsibilities,
test coverage and remaining live validation.

## Contributing and history

See [CONTRIBUTING.md](CONTRIBUTING.md), the [commit contract](docs/COMMIT-CONTRACT.md)
and the [initial history reconstruction](docs/HISTORY.md).

## Calendar export

Schedule exports selected saved events as an `.ics` file through Android's document picker. See [setup and limits](docs/CALENDAR-EXPORT.md).

## Free-time finder

Schedule finds candidate gaps between saved commitments and temporary personal
blocks, with configurable duration and travel buffers. It runs entirely on the
phone. See [behavior and limits](docs/FREE-TIME-FINDER.md).

## Workspace search

The toolbar searches saved course, material, assignment and notice metadata locally.
See [search scope and account isolation](docs/UNIFIED-SEARCH.md) and
[explicitly selected file-body retrieval](docs/COURSE-RETRIEVAL.md).

## Offline course packs

Courses can queue selected saved section files with Wi-Fi controls, per-file
retry/cancellation and verified offline copies. See [download behavior and limits](docs/OFFLINE-DOWNLOADS.md).

## Saved items

Courses and workspace search offer a local bookmark collection for course content,
assignments, attributable notices, Moodle discussions and official UIT links.
Bookmarks stay separate for each account and do not download files or synchronize
Forum bookmark settings. See [local bookmarks](docs/BOOKMARKS.md).

## Timetable image sharing

Schedule previews a one-to-seven-day PNG of saved classes with course, room and
identity visibility choices before opening Android sharing. See
[image contents, privacy and temporary copies](docs/TIMETABLE-IMAGE-SHARING.md).

## Configurable workload

Schedule compares entered remaining-study estimates with recorded capacity before
upcoming cutoffs. Weekday windows, budgets, session minimums, buffers, finish lead,
freshness and source selection are editable and stored locally. See
[usage and ownership](docs/WORKLOAD.md) and the
[algorithm, formulas and limitations](docs/WORKLOAD-ALGORITHM.md).

## Exam revision planner

Schedule builds editable local revision-session drafts for selected DAA/Portal
exams. Topics share the teaching account's budget; completed/locked sessions are
preserved and unplaced effort remains explicit. See [usage](docs/EXAM-REVISION.md),
the [constructive algorithm](docs/EXAM-REVISION-ALGORITHM.md) and
[stacked PR landing order](docs/STACKED-PRS.md).

## AI Code Tutor

Courses explains explicitly selected code, including individual saved notebook
cells, with numbered evidence, progressive hints and unexecuted test ideas.
Generated edits stay preview-only. Direct personal-key and optional gateway modes
share the existing AI connection. See [usage and limits](docs/CODE-TUTOR.md),
[phone/provider evidence](docs/CODE-TUTOR-EVALUATION.md) and the
[stacked PR order](docs/STACKED-PRS.md).

## Course PDF reading

Read verified course PDFs in the app, resume the saved page/zoom, bookmark pages
and keep page-linked pin notes. Export reading data as a separate JSON file; the
original PDF stays unchanged. See [usage, privacy and limits](docs/COURSE-READING.md)
and [phone/native verification](docs/COURSE-READING-EVIDENCE.md).

The [official UMA integration](docs/UMA.md) provides UIT SSO chat without an OpenAI
API key, with native sources, citations, academic display blocks and an explicit
privacy boundary. See the [actual-source phone review](docs/design/UMA.md).
