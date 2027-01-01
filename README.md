<h1 align="center">
  <img src="docs/design/uit-mobile-banner.webp" width="100%" alt="UIT Mobile">
</h1>

<p align="center">
  <strong>Track your GPA, find your courses and plan your week.</strong><br>
  A student-built Android app for UIT.
</p>

<p align="center">
  <a href="#build-and-run"><img alt="Android 8.0+" height="18" src="https://img.shields.io/badge/Android-8.0%2B-08765B?style=flat-square&amp;logo=android&amp;logoColor=white"></a>
  <a href="gradle/libs.versions.toml"><img alt="Kotlin 2.1.20" height="18" src="https://img.shields.io/badge/Kotlin-2.1.20-7047C9?style=flat-square&amp;logo=kotlin&amp;logoColor=white"></a>
  <a href="core/designsystem/"><img alt="Jetpack Compose" height="18" src="https://img.shields.io/badge/Jetpack_Compose-1669BC?style=flat-square&amp;logo=jetpackcompose&amp;logoColor=white"></a>
  <a href="core/designsystem/"><img alt="Material 3" height="18" src="https://img.shields.io/badge/Material_3-345BA3?style=flat-square&amp;logo=materialdesign&amp;logoColor=white"></a>
  <a href="core/network/"><img alt="Ktor 3.1.2" height="18" src="https://img.shields.io/badge/Ktor-3.1.2-6146A8?style=flat-square&amp;logo=ktor&amp;logoColor=white"></a>
  <a href="core/database/"><img alt="Room 2.7.1" height="18" src="https://img.shields.io/badge/Room-2.7.1-006C79?style=flat-square&amp;logo=sqlite&amp;logoColor=white"></a>
  <a href="app/src/main/kotlin/vn/edu/uit/mobile/WorkspaceModule.kt"><img alt="Koin 4.0.4" height="18" src="https://img.shields.io/badge/Koin-4.0.4-006A70?style=flat-square"></a>
</p>

<p align="center">
  <a href="#architecture">Architecture</a> ·
  <a href="#build-and-run">Build</a> ·
  <a href="docs/se114/README.md">SE114</a> ·
  <a href="#privacy-and-account-access">Privacy</a> ·
  <a href="#screenshots">Screenshots</a>
</p>

## Architecture

A single Activity hosts Jetpack Compose screens. Koin supplies their ViewModels,
which handle user actions and publish [UI state and one-time effects](core/designsystem/src/main/kotlin/vn/edu/uit/mobile/designsystem/Mvi.kt).
Repositories coordinate saved data with service-specific network clients.

| Layer | Start here |
| --- | --- |
| App shell | [MainActivity](app/src/main/kotlin/vn/edu/uit/mobile/MainActivity.kt) receives intents. [WorkspaceScreen](app/src/main/kotlin/vn/edu/uit/mobile/WorkspaceScreen.kt) selects a destination. |
| Features | [Dashboard](feature/dashboard/), [schedule](feature/schedule/), [courses and inbox](feature/courses/), [academic](feature/academic/), [accounts](feature/auth/) and [Forum](feature/forum/) share the [design system](core/designsystem/). |
| Domain | [Kotlin rules](core/domain/) combine schedules, compute gaps and apply grade and reminder policies. |
| Data | [Repositories](core/data/) connect [Room](core/database/), [session storage](core/auth/) and [network clients](core/network/). |

<details>
<summary><strong>Sync, submissions and offline behavior</strong></summary>

- The timetable uses `Asia/Ho_Chi_Minh`, ten lesson periods and four exam shifts.
  Cancellations match the class, date and overlapping periods.
- Screens read saved snapshots first. If part of a refresh fails, affected data
  keeps its stale label. Retry the calendar from Today, Schedule or Inbox.
- Downloads are checked for login pages, streamed to temporary files, hashed and
  renamed atomically. A restricted FileProvider shares verified local copies.
  Removing an account deletes its cached materials.
- File uploads require confirmation. Moodle may still require a final submission
  step. Private messages are never retried automatically.
- Authenticated requests stay on their service’s HTTPS origin. The client checks
  redirects before attaching cookies and never replays writes on 307 or 308.
- WorkManager respects network and battery conditions. Successful assignment scans
  and reminder attempts are spaced at least eight hours apart per account. Actual
  delivery time depends on Android.

</details>

## A day at UIT

UIT Mobile connects directly to Moodle and UIT Portal. Saved schedules, downloaded
materials and personal study plans stay available between connections. The interface
starts in Vietnamese with dark mode and device colors enabled. Switch to
[English](docs/I18N.md) in **Account → Settings → Language**.

| Open | What you can do |
| --- | --- |
| **Today** | See your next class and approaching deadlines, read [official announcements](docs/OFFICIAL-ANNOUNCEMENTS.md) or add a [home screen widget](docs/HOME-WIDGETS.md). |
| **Schedule** | Check classes, exams and make-up sessions. Look up a room by building, floor or teaching period. [Find time to study](docs/FREE-TIME-FINDER.md), [export a calendar](docs/CALENDAR-EXPORT.md) or [share a timetable image](docs/TIMETABLE-IMAGE-SHARING.md). |
| **Courses** | [Download a section](docs/OFFLINE-DOWNLOADS.md), [annotate a PDF](docs/COURSE-READING.md), [bookmark a resource](docs/BOOKMARKS.md) or search inside selected files with [local BM25](docs/COURSE-RETRIEVAL.md). |
| **Inbox** | Check outstanding work, read messages and browse [UIT Forum](docs/FORUM.md). [Assignment reminders](docs/ASSIGNMENT-REMINDERS.md) group pending work due in the next seven days. |
| **Academic** | Review grades, explore a GPA scenario and check [tuition, procedures and graduation](docs/STUDENT-SERVICES.md). Open the account icon for your [student profile](docs/STUDENT-PROFILE.md). |

Open **Schedule → Campus rooms** for the public Portal timetable. An empty slot
doesn't guarantee access to the room or permission to book it.

## Build and run

Use **JDK 21**, **Android SDK Platform 36** and **Build Tools 35.0.0**. The
[Gradle wrapper](gradle/wrapper/gradle-wrapper.properties) pins Gradle 8.11.1.
Set `ANDROID_HOME` to your SDK directory or put `sdk.dir=/absolute/path/to/Android/Sdk`
in an untracked `local.properties` file.

```sh
git clone https://github.com/trungdangtapcode/UIT-Mobile-kt.git
cd UIT-Mobile-kt
./gradlew :app:assembleDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk` on an Android 8.0+ phone.
With USB debugging enabled and the device authorized, run `./gradlew :app:installDebug`.
On Windows, use `gradlew.bat`. For a separate preview package alongside an existing
installation, use `./gradlew :app:installDebug -PpreviewInstall=true`.

### Try it without an account

1. Open **Schedule → Find free time**. Set the window to 08:00–18:00, the minimum to 60 minutes and the buffer to 15 minutes.
2. Add one personal block from 12:00 to 13:00. With no other commitments, the two gaps are **08:00–11:45** and **13:15–18:00**.
3. Choose **Save blocks on this device**, close the planner and reopen it. Change the start to 11:30 and the first gap now ends at **11:15**.

Finish the exercise before linking an account. Changing the set of accounts clears
the previous planner’s saved blocks. To sync university records, open the account
icon and select **Sign in with UIT SSO**. Legacy Moodle accounts sign in separately.

## Study tools and assistants

- **Plan revision.** Compare [workload](docs/WORKLOAD.md) with available time, then
  build an editable [exam revision plan](docs/EXAM-REVISION.md). Locked sessions
  stay in place and the planner shows any study time it could not schedule.
- **Search UIT.** [UIT Assistant](docs/UIT-ASSISTANT.md) can show dated excerpts
  from selected public notices and Forum posts without an AI key. An optional model
  can summarize those sources or a [selected topic](docs/FORUM-AI.md).
- **Ask about your records.** [My UIT data](docs/STUDENT-ASSISTANT.md) uses the
  account and permissions you choose. Grade calculations and personal questions
  run on the phone.
- **Study from a document.** Select text for [assignment checklists](docs/STUDY-AI.md),
  [knowledge maps](docs/KNOWLEDGE-MAPS.md), [quizzes and flashcards](docs/AI-PRACTICE.md)
  or [code explanations](docs/CODE-TUTOR.md). Check generated material against the
  cited passages. Code suggestions are previews and never execute in the app.
- **Talk to UIT’s official assistant.** [UMA](docs/UMA.md) uses its own UIT SSO
  session and sends questions directly to the university’s service.

For optional model features, choose an [eligible ChatGPT account](docs/CHATGPT-PLAN.md),
a personal OpenAI key or an HTTPS gateway. Check [what leaves the device](docs/STUDY-AI.md)
before sharing study material.

## Privacy and account access

UIT Mobile is an independent student project at the University of Information
Technology, VNU-HCM. Moodle and Portal share the
[SSO browser flow](docs/AUTHENTICATION.md) and issue separate sessions. The app
encrypts these sessions using AES-GCM with an Android Keystore key before writing
them to DataStore. [Forum member actions](docs/FORUM-ACCOUNTS.md) require a separate
Forum session. Tuition, procedures and graduation views are read-only.

Read the policy offline from **Account → Privacy policy**, or **Profile → Settings**
if you have already signed in.

[Privacy policy](https://trungdangtapcode.github.io/uit-mobile/privacy/) ·
[Vietnamese policy](https://trungdangtapcode.github.io/uit-mobile/privacy/vi/) ·
[Repository copy](docs/PRIVACY-AND-TERMS.md) · [Proposed terms](docs/TERMS-OF-USE.md)

## Verification

```sh
# Kotlin and protocol checks without an Android SDK
./gradlew -Pheadless test check

# Android build, tests, lint and static checks
./gradlew :app:assembleDebug check
```

JVM tests use JUnit 5. Android unit tests use JUnit 4, Robolectric and Turbine.
See [host-side testing](docs/HOST-ANDROID-TESTING.md), [debugging over SSH](docs/DEBUGGING.md)
and the [CI policy](docs/CI.md). The [implementation notes](docs/IMPLEMENTATION.md)
distinguish test fixtures from live reads. Device-specific behavior, legacy logins,
Moodle write permissions and [Forum parity](docs/research/UIT-FORUM-PARITY.md)
still need verification.

<details>
<summary><strong>Algorithms, evaluation and developer references</strong></summary>

- [Workload formulas](docs/WORKLOAD-ALGORITHM.md) and [revision scheduling](docs/EXAM-REVISION-ALGORITHM.md)
- [Workspace search](docs/UNIFIED-SEARCH.md), [course search storage](docs/COURSE-SEARCH-STORAGE.md), [retrieval evaluation](docs/research/COURSE-RETRIEVAL.md) and [semantic search limits](docs/research/SEMANTIC-COURSE-SEARCH.md)
- [Public-source test questions](docs/UIT-ASSISTANT-LIVE-TESTS.md) and [measured results](docs/research/ASSISTANT-DISCOVERY-EVALUATION.md)
- [PDF reading](docs/COURSE-READING-EVIDENCE.md), [AI practice](docs/AI-PRACTICE-EVALUATION.md) and [Code Tutor](docs/CODE-TUTOR-EVALUATION.md) verification
- [Phone design](docs/design/MOBILE.md), [original implementation plan](docs/plan/README.md) and [PR history](docs/STACKED-PRS.md)

Run `./gradlew -Pheadless formatKotlin` to apply the formatter. Room schemas are
versioned under [core/database/schemas](core/database/schemas/).

</details>

## SE114 project

[Installation and six-minute demo](docs/SE114.md) ·
[Report and oral defense](docs/se114/README.md) ·
[Kotlin directory guide](docs/se114/SE114-Code-Guide.pdf) ·
[Deep Links seminar](docs/seminars/se114-deep-links/README.md)

The report covers the v9 submission. The campus room schedule was added afterward.

## Contributing and license

Read [Contributing](CONTRIBUTING.md), the [commit contract](docs/COMMIT-CONTRACT.md)
and the [initial history notes](docs/HISTORY.md). The source code uses the
[MIT license](LICENSE). See [NOTICE](NOTICE) and [asset credits](docs/design/ASSETS.md)
for the UIT identity, campus artwork, fonts and third-party terms.

## Screenshots

<p align="center">
  <a href="docs/design/student/gpa-dark.png"><picture>
    <source media="(prefers-color-scheme: light)" srcset="docs/design/student/gpa-light.png">
    <img width="47%" src="docs/design/student/gpa-dark.png" alt="Academic record with a cumulative GPA of 8.97 out of 10, earned credits and a semester trend chart">
  </picture></a>
  <a href="docs/design/student/courses-dark.png"><picture>
    <source media="(prefers-color-scheme: light)" srcset="docs/design/student/courses-light.png">
    <img width="47%" src="docs/design/student/courses-dark.png" alt="Current Moodle courses filtered by SE, including SE114, SE220 and SE347">
  </picture></a>
</p>

<p align="center">
  <strong>GPA trends</strong> · <strong>Current courses</strong><br>
  <sub>Real UIT data · <a href="docs/design/README.md#academic-record-and-enrolled-courses">Light and dark previews</a></sub>
</p>

<details>
<summary><strong>Today, campus rooms and PDF notes</strong></summary>

<p align="center">
  <a href="docs/design/previews/dashboard-dark.png"><img width="32%" src="docs/design/previews/dashboard-dark.png" alt="Today showing the next two classes, rooms and upcoming assignments"></a>
  <a href="docs/design/previews/room-schedule-day-390-phone.png"><img width="32%" src="docs/design/previews/room-schedule-day-390-phone.png" alt="Campus rooms with building B selected and day, week and room filters"></a>
  <a href="docs/design/previews/reading-pinned-page-390-phone.png"><img width="32%" src="docs/design/previews/reading-pinned-page-390-phone.png" alt="Course PDF reader with a note pinned to a graph traversal diagram"></a>
</p>

These three examples use sample data. The [phone gallery](docs/design/README.md)
also covers the [weekly schedule](docs/design/previews/schedule-week-phone.png),
[course files](docs/design/previews/course-materials-phone.png), the
[GPA simulator](docs/design/previews/academic-planner-phone.png) and
[phone motion](docs/design/PHONE-MOTION.md).

</details>

<details>
<summary><strong>Free time, exam revision and offline downloads</strong></summary>

<p align="center">
  <a href="docs/design/previews/free-time-results-390-phone.png"><img width="32%" src="docs/design/previews/free-time-results-390-phone.png" alt="Free-time finder showing two study windows between saved commitments"></a>
  <a href="docs/design/previews/revision-overview-390-phone.png"><img width="32%" src="docs/design/previews/revision-overview-390-phone.png" alt="Exam revision planner showing completed study time and upcoming exams"></a>
  <a href="docs/design/previews/downloads-390-phone.png"><img width="32%" src="docs/design/previews/downloads-390-phone.png" alt="Offline downloads screen showing saved files and the Wi-Fi-only setting"></a>
</p>

These previews use sample courses and study commitments.

</details>

<details>
<summary><strong>UIT Forum, UIT Assistant and UMA</strong></summary>

<p align="center">
  <a href="docs/design/forum-reading-ux/reading-icpc-390.png"><img width="32%" src="docs/design/forum-reading-ux/reading-icpc-390.png" alt="UIT Forum reader showing the public 2026 ICPC announcement"></a>
  <a href="docs/design/assistant/chat/assistant-chat-answer-390.png"><img width="32%" src="docs/design/assistant/chat/assistant-chat-answer-390.png" alt="UIT Assistant citing public sources in a scholarship summary"></a>
  <a href="docs/design/previews/uma/uma-chat-390.png"><img width="32%" src="docs/design/previews/uma/uma-chat-390.png" alt="UMA explaining scholarship requirements with the account identity hidden"></a>
</p>

The [Forum reader](docs/design/FORUM-READING-UX.md) shows [public topic 163707](https://forum.uit.edu.vn/t/163707),
[captured on November 5, 2026 at 09:57 UTC](docs/design/forum-reading-ux/provenance.json).
The [UIT Assistant](docs/design/assistant/CHAT.md) and
[UMA](docs/design/UMA.md) previews replay recorded responses. All three screens
were rendered with the app’s Compose UI on Robolectric API 35.

</details>
