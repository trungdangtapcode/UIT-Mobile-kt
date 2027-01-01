# SE114 team plan

This plan assigns ten units of remaining verification, report review and oral
defense preparation. Trung and Quốc share seven units equally. Tú owns three.
The percentages estimate planned effort. Past contributions are documented
separately using authorship, co-authorship, reviews and test evidence.

| Team member | Responsibility | Units | Planned share |
| --- | --- | ---: | ---: |
| Nguyễn Trần Nhật Trung | Architecture, Portal integration, all AI features and UMA | 3.5 | 35% |
| Huỳnh Anh Quốc | Scheduling, persistent personal blocks, calendar export and offline files | 3.5 | 35% |
| Nguyễn Đình Tú | Account controls, home screen widgets and assignment reminders | 3 | 30% |

[Jump to the commit review index](#commit-review-index)

## Work and acceptance criteria

Each numbered row is one unit. For each row, the owner should demonstrate
the behavior, explain the decision in Kotlin and record the result with a
test name or a redacted screenshot. Keep unverified cases open.

| Unit | Owner | Code to trace | What to demonstrate or verify |
| ---: | --- | --- | --- |
| 1 | Trung | [WorkspaceModule](../app/src/main/kotlin/vn/edu/uit/mobile/WorkspaceModule.kt) → [UitGraph](../core/data/src/main/kotlin/vn/edu/uit/mobile/data/UitGraph.kt) | Follow one screen from a Koin binding to its repository. Explain why a worker shares the repository while the Activity owns its ViewModel. |
| 2 | Trung | [AssistantComposer](../feature/dashboard/src/main/kotlin/vn/edu/uit/mobile/dashboard/AssistantComposer.kt) → [AssistantViewModel](../feature/dashboard/src/main/kotlin/vn/edu/uit/mobile/dashboard/AssistantViewModel.kt) | Open a public notice citation and match it to the original paragraph. Use `AssistantDesignTest` to show that a private GPA question cannot fall back to public search. |
| 3 | Trung | [UmaViewModel](../feature/dashboard/src/main/kotlin/vn/edu/uit/mobile/dashboard/UmaViewModel.kt) and [UMA session flow](UMA.md) | Explain why UMA needs its own session. Demonstrate signed-out and unavailable-service states with test data, without submitting a question on another student's account. |
| 4 | Quốc | [FreeTimePlanner](../feature/schedule/src/main/kotlin/vn/edu/uit/mobile/schedule/FreeTimePlanner.kt) → [block storage](../core/data/src/main/kotlin/vn/edu/uit/mobile/data/PrivateFreeTimeBlockStorage.kt) | Add, save, reopen, edit and delete one block. Verify that an invalid edit preserves the previous record and that changing accounts rejects stale edits. |
| 5 | Quốc | [FindFreeTimeUseCase](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/FreeTime.kt) → [ScheduleViewModel](../feature/schedule/src/main/kotlin/vn/edu/uit/mobile/schedule/ScheduleViewModel.kt) | Predict the gaps for two nested commitments and explain `maxOf`. Export a selected date and check the event time in the calendar preview without saving a real event. |
| 6 | Quốc | [OfflineDownloadsViewModel](../feature/courses/src/main/kotlin/vn/edu/uit/mobile/courses/OfflineDownloadsViewModel.kt) | Use a test document to show offline access. Explain how the queue handles a missing file, a failed checksum and a retry without losing successful downloads. |
| 7 | Tú | [AccountsScreen](../feature/auth/src/main/kotlin/vn/edu/uit/mobile/authui/AccountsScreen.kt) → [AccountsViewModel](../feature/auth/src/main/kotlin/vn/edu/uit/mobile/authui/AccountsViewModel.kt) | Show where to connect or renew a session. Use `AccountsViewModelTest` to explain why each successful sign-in triggers one refresh and a failed save triggers none. |
| 8 | Tú | [ScheduleWidgetRenderer](../app/src/main/kotlin/vn/edu/uit/mobile/widgets/ScheduleWidgetRenderer.kt) → [WidgetRoute](../app/src/main/kotlin/vn/edu/uit/mobile/widgets/WidgetRoute.kt) → [MainActivity](../app/src/main/kotlin/vn/edu/uit/mobile/MainActivity.kt) | Compare the signed-out widget with a saved schedule. Tap a class and explain how Android opens the selected date on a cold or warm launch. |
| 9 | Tú | [AssignmentReminderPolicy](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/AssignmentReminders.kt) → [delivery](../core/data/src/main/kotlin/vn/edu/uit/mobile/data/AssignmentReminderDelivery.kt) | Compare pending, submitted and extended assignments. Explain the seven-day window, eight-hour checkpoint and behavior when notifications are denied. |
| 10 | Trung + Quốc | [Release handoff](GOOGLE-PLAY-HANDOFF.md) and [phone navigation tests](../app/src/test/kotlin/vn/edu/uit/mobile/WidgetNavigationTest.kt) | **Trung, 0.5** — verify package, version, signing evidence and source revision. **Quốc, 0.5** — independently check the selected date, deadline filter and Back behavior on a phone. Record the build and device for each result. |

## Oral defense assignments

Use the question numbers in the five-page defense guide. Each member leads
five questions. This assignment supersedes the earlier rehearsal split.

| Lead | Questions | Focus |
| --- | --- | --- |
| Trung | 2, 5, 13–15 | Dependency injection, [Portal parsing](../core/network/daa/src/main/kotlin/vn/edu/uit/mobile/daa/PortalFlightReader.kt), private routing, source selection and [GPA calculations](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/StudentGrades.kt). Handle follow-ups on UMA, BM25, embeddings, model connections and AI study tools. |
| Quốc | 6–10 | Editing, storage, account changes, interval merging and planner limits. |
| Tú | 1, 3, 4, 11, 12 | Android intents, login and renewal, session storage, WorkManager and duplicate notification prevention. |

## Six-minute rehearsal

Use the [demo inputs and installation instructions](SE114.md). Complete the
signed-out planner exercise before linking an account. Keep personal records
off the projector.

| Time | Speaker | Handoff |
| --- | --- | --- |
| 0:00–0:40 | Trung | Introduce the student problem and trace how a screen gets its repository. Hand the signed-out phone to Quốc. |
| 0:40–2:40 | Quốc | Demonstrate the local block lifecycle and predict the changed free interval before pressing Save. |
| 2:40–4:30 | Tú | Show the account controls, tap a widget to open a class date and explain when a reminder is due. Show how to find deadlines if notifications are disabled. |
| 4:30–6:00 | Trung | Open a public citation, contrast it with an on-device GPA calculation and explain UMA's separate session. Close with the remaining device checks. |

## Contribution review before submission

Start with the recorded changes below. Each link is an example of prior
work. The team should confirm individual roles on shared changes.

| Member | Examples from Git |
| --- | --- |
| Trung | [SSO and encrypted sessions](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2bbe15a), [widgets](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/fb7938c), [Portal parsing](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/50e55c7) |
| Quốc | [Personal block persistence](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/d946c1c), [calendar integration](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/74c042f), [offline download worker](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4356c43) |
| Tú | Co-author on [chat UI](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ff2dee1), [UMA](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/937cbc2) and [reminders](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ff5236b) |

1. Inspect the recorded names and co-author trailers with
   `git shortlog -sn --group=author --group=trailer:co-authored-by HEAD`.
   Review the changes behind each entry. A shared commit can appear under
   more than one name.
2. Confirm aliases with each member before adding a `.mailmap` entry.
   Keep distinct contributors separate. Document any genuine attribution
   correction with a link to the supporting PR or review.
3. Rotate reviewers. Trung checks Tú's reminder flow, Tú checks Quốc's
   planner and Quốc checks Trung's public citation against its source.
   Each reviewer should change one input and predict the result before running the test.
4. Update the report with the work each person actually completed. Record
   the owner, reviewer, revision, result and evidence link for each unit.
   Keep the proposed percentages separate from completed work and grades.

## Commit review index

Snapshot taken on 2026-12-30 (JST). The history starts at [6c9fed1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/6c9fed1a777c9f38077f034a256f151ed26ad090).
The main branch was at [b820c02](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/b820c026d1cb444925459098062610f320dd9a9f) and the release work
on `fix/assistant-card-paraphrase` was at [8ba059f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/8ba059f42371bd11e32a5cf0155639803b9111dd).
Each of the 284 reachable commit IDs appears once, including 60 merges.
The remote branches and tags contain 281 IDs. The last three are local copies.

**Git author** and **Co-author** reproduce the recorded names without email
addresses. **Defense lead** is the recommended person to explain that change.
For example, Tú is credited as `dt240405` on the UMA work and Trung handles
its technical questions. The workload shares above apply to the ten planned
units. Commit counts include merges and duplicate snapshots, so they cannot
measure effort.

- **Trung** covers architecture, university data, public evidence, AI and release decisions.
- **Quốc** covers scheduling, calendar export, offline files, reading and local search.
- **Tú** covers account controls, navigation, widgets, notifications and phone interactions.

Use the table below to jump to a section. Rows use Git author dates, with
parents first for same-day changes when possible. The first matching section
owns each ID, starting with main. Select the short hash to inspect the diff.

| Section | Commits | Merges | With a co-author |
| --- | ---: | ---: | ---: |
| [Main · 2026-10](#main-2026-10) | 70 | 7 | 0 |
| [Main · 2026-11](#main-2026-11) | 138 | 39 | 8 |
| [Main · 2026-12](#main-2026-12) | 46 | 11 | 0 |
| [Release branch](#release-branch) | 23 | 3 | 0 |
| [Other remote branches](#other-remote-branches) | 4 | 0 | 0 |
| [Local copies](#local-copies) | 3 | 0 | 0 |
| **All references** | **284** | **60** | **8** |

### Main 2026-10

| Authored | Commit | Subject | Git author | Co-author | Defense lead | Review focus |
| --- | --- | --- | --- | --- | --- | --- |
| 2026-10-19 | [6c9fed1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/6c9fed1a777c9f38077f034a256f151ed26ad090) | chore: initialize Kotlin Android project and commit conventions | Nhat Trung Nguyen Tran | — | Trung | Build and architecture |
| 2026-10-20 | [f2ff878](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/f2ff87896e3b27ddaafe1db95ec37b46ccc96320) | feat(core): add domain models and academic scheduling rules | Nhat Trung Nguyen Tran | — | Quốc | Schedule rules |
| 2026-10-21 | [b4ffacc](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/b4ffacc3510d1a52dec14c046930e104062f463e) | feat(moodle): implement secure Moodle transport and APIs | Nhat Trung Nguyen Tran | — | Trung | Moodle and Portal data |
| 2026-10-22 | [5ef91e9](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5ef91e91d50321b62a8c936b46df11245f24d0b7) | feat(daa): parse academic schedules and transcripts | Nhat Trung Nguyen Tran | — | Trung | Moodle and Portal data |
| 2026-10-23 | [2bbe15a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2bbe15a81eccf2c8650049b6bdfdcc77f42f2ba4) | feat(auth): add unified SSO and encrypted session storage | Nhat Trung Nguyen Tran | — | Tú | Sign-in and session renewal |
| 2026-10-24 | [f5e5f6d](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/f5e5f6d154837d059936a4f7e98f5ef8e9e3e615) | feat(data): persist portal snapshots and schedule background sync | Nhat Trung Nguyen Tran | — | Trung | Moodle and Portal data |
| 2026-10-25 | [0dfdca2](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/0dfdca2b9bc9e76b85fad2a2c90b5cce820839a9) | feat(design): add UIT phone theme and cut-corner components | Nhat Trung Nguyen Tran | — | Tú | Phone UI and navigation |
| 2026-10-26 | [ad22b3b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ad22b3bdc4f87543f7dd1f19b6da769239d4a0a4) | feat(features): implement phone study screens and messaging | Nhat Trung Nguyen Tran | — | Tú | Phone UI and navigation |
| 2026-10-27 | [c95930f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/c95930ff9216a08b521316723c5830cb75c597c2) | feat(app): integrate phone navigation and development workflows | Nhat Trung Nguyen Tran | — | Tú | Phone UI and navigation |
| 2026-10-27 | [8f73fad](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/8f73fad8834ae080d9cdefb266f0db2acec272e9) | fix(auth): restore UIT SSO on older Android phones | Nhat Trung Nguyen Tran | — | Tú | Sign-in and session renewal |
| 2026-10-27 | [2c2025e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2c2025e380fbcf5c08b70a35c8e34148e1081350) | ci: collect native sign-in screenshots after device tests | Nhat Trung Nguyen Tran | — | Tú | Sign-in test evidence |
| 2026-10-27 | [1e9de85](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1e9de85d4b94c3c3ae946c0d811b01580288fa92) | ci: retain test app until sign-in screenshots are copied | Nhat Trung Nguyen Tran | — | Tú | Sign-in test evidence |
| 2026-10-27 | [1e29de3](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1e29de3b1d74f6dde17e5d71e3069ca742657823) | ci: copy screenshots from the debug app private storage | Nhat Trung Nguyen Tran | — | Tú | Sign-in test evidence |
| 2026-10-27 | [0166da8](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/0166da8168ad4558f3a4040cf4317d509403d1be) | test(auth): wait for completed WebView frames before screenshots | Nhat Trung Nguyen Tran | — | Tú | Sign-in and session renewal |
| 2026-10-27 | [74221a7](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/74221a7eeeefbd3dbd01fbf8c1bf3949a11f1905) | feat(academic): add read-only UIT student services | Nhat Trung Nguyen Tran | — | Trung | Moodle and Portal data |
| 2026-10-27 | [a9ed707](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/a9ed707ecc9c148e16a5bb547d1e45cc62e3b0fd) | feat(auth): open account-specific student profiles | Nhat Trung Nguyen Tran | — | Tú | Account and profile UI |
| 2026-10-28 | [40075cb](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/40075cbab9bf1fc0952d1bf5c73cf3d9252e30de) | feat(auth): preview profile scans in a native image viewer | Nhat Trung Nguyen Tran | — | Quốc | Scan and PDF viewing |
| 2026-10-28 | [1e12cc7](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1e12cc7729eec9f4eb7a14ae2d977b5e655cae94) | feat(app): default to dark appearance and device colors | Nhat Trung Nguyen Tran | — | Tú | Phone UI and navigation |
| 2026-10-29 | [fb7938c](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/fb7938cff2fa0cc5eb7a1fc79a3a99f58d19ea85) | feat(app): add cached timetable home screen widgets | Nhat Trung Nguyen Tran | — | Tú | Widgets and date routing |
| 2026-10-30 | [7f45c60](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/7f45c609440c745bce8463499e69867582e05bf8) | feat(courses): add source-cited OpenAI study tools | Nhat Trung Nguyen Tran | — | Trung | Study AI and providers |
| 2026-10-30 | [129bfdc](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/129bfdcf0f7f2ab18cd71dbee955a55807f60d53) | feat(courses): support direct OpenAI and optional gateways | Nhat Trung Nguyen Tran | — | Trung | Study AI and providers |
| 2026-10-31 | [2d335b3](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2d335b3a45b4a28422b8f451f93e02b5e61fd4ac) | fix(courses): resolve study AI review findings | Nhat Trung Nguyen Tran | — | Trung | Study AI and providers |
| 2026-10-31 | [90b16e5](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/90b16e582e5cd3d8d2b4cfc85a64a2b9b860380c) | feat(schedule): export reviewed calendar files on Android | Nhat Trung Nguyen Tran | — | Quốc | Calendar export |
| 2026-10-31 | [2908b1a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2908b1a506c386fbdbd4f98b0084d88a212ccc93) | Merge pull request #56 from trungdangtapcode/feat/ai-study-assistant | Nhat Trung Nguyen Tran | — | Trung | Study AI and providers (merge) |
| 2026-10-31 | [29ccea0](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/29ccea0c426f8be6275b6455d64607838e63dd7b) | chore(schedule): update branch after study AI merge | Nhat Trung Nguyen Tran | — | Quốc | Calendar export (merge) |
| 2026-10-31 | [50e1c20](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/50e1c20f4ef0abdd7bb406965e22f51f04f3e6dc) | Merge pull request #57 from trungdangtapcode/feat/calendar-file-export | Nhat Trung Nguyen Tran | — | Quốc | Calendar export (merge) |
| 2026-10-31 | [537bb36](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/537bb36ca8ecc8311c46bafff7687f5d19e6139b) | feat(schedule): find buffered gaps in saved commitments | Nhat Trung Nguyen Tran | — | Quốc | Finding free time |
| 2026-10-31 | [e6a8a8b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/e6a8a8b68437cbec67bf64ed793bf14878fee847) | fix(schedule): distinguish missing timetable coverage | Nhat Trung Nguyen Tran | — | Quốc | Finding free time |
| 2026-10-31 | [a65b07b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/a65b07b0f8cb0aa7c86204c97051b216b1deb341) | Merge pull request #58 from trungdangtapcode/feat/free-time-finder | Nhat Trung Nguyen Tran | — | Quốc | Finding free time (merge) |
| 2026-10-31 | [aec6e7e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/aec6e7eca74340260ed3b88c0cc83ede22e56ac6) | feat(search): search owned saved workspace metadata | Nhat Trung Nguyen Tran | — | Quốc | Saved data and search |
| 2026-10-31 | [78f6adb](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/78f6adb2117bba2dadd39f40fdac575adfa5be58) | Merge pull request #59 from trungdangtapcode/feat/unified-search | Nhat Trung Nguyen Tran | — | Quốc | Saved data and search (merge) |
| 2026-10-31 | [5099a27](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5099a272abc9f675367e41f1b08505a6d9bebcd0) | feat(courses): manage verified offline download packs | Nhat Trung Nguyen Tran | — | Quốc | Offline downloads |
| 2026-10-31 | [4db67ff](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4db67ff61f8d2d54297d7e8e1232bd8bb1aff4fb) | Merge pull request #60 from trungdangtapcode/feat/offline-download-manager | Nhat Trung Nguyen Tran | — | Quốc | Offline downloads (merge) |
| 2026-10-31 | [e0565d0](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/e0565d0001c1b47e1bdf9909603ba5506c4b372e) | build: enable Gradle tooling parallel sync | Huynh Anh Quoc | — | Trung | Build and release checks |
| 2026-10-31 | [5b6087f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5b6087f16a392e3967277bc630719440fa06eccb) | build(i18n): add locale controller and localized UI strings | Huynh Anh Quoc | — | Trung | Build and architecture |
| 2026-10-31 | [e0f6431](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/e0f64313ec16fb376e579d0c00944d51b20e4072) | feat(app): default the interface to Vietnamese with an English option | Huynh Anh Quoc | — | Tú | Language and appearance |
| 2026-10-31 | [dd537ca](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/dd537ca9a6cbf6ee6322b62e294685e3d861d2de) | fix(app): apply the saved language through the activity context | Huynh Anh Quoc | — | Tú | Language and appearance |
| 2026-10-31 | [533ec08](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/533ec08c2d0eebe2213542f42200fc1e84cb8e7b) | feat(dashboard): localize the Today screen | Huynh Anh Quoc | — | Tú | Phone UI and navigation |
| 2026-10-31 | [14ac940](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/14ac94014a0ff3f05dbcf04d7fe4d6213e22756e) | feat(schedule): localize the schedule screen | Huynh Anh Quoc | — | Quốc | Schedule rules |
| 2026-10-31 | [8898956](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/88989561274acc54be73c09e649300042ab48a19) | feat(courses): localize the course library and workspace | Huynh Anh Quoc | — | Quốc | Course files and campus tools |
| 2026-10-31 | [e9fb87f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/e9fb87f1f1188fd391124a2742c569fa14f47550) | feat(courses): localize the deadlines and inbox screen | Huynh Anh Quoc | — | Tú | Phone UI and navigation |
| 2026-10-31 | [f912813](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/f9128138e3ed07972ff6438f9ad3763e376d0494) | feat(academic): localize the academic records screen | Huynh Anh Quoc | — | Trung | Academic records and services |
| 2026-10-31 | [5aba864](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5aba8648a4bebc0af988bbafd0d36a293921a9c0) | feat(academic): localize the student services screens | Huynh Anh Quoc | — | Trung | Academic records and services |
| 2026-10-31 | [3f8a208](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/3f8a208132a5a237d710d07f47fd026f5aae1796) | feat(academic): localize tuition details and graduation requirements | Huynh Anh Quoc | — | Trung | Academic records and services |
| 2026-10-31 | [b71b09a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/b71b09aa570c6f8d0fcce4cce398e11f1013f3b4) | feat(auth): localize the accounts and settings screen | Huynh Anh Quoc | — | Tú | Account and profile UI |
| 2026-10-31 | [4ebfbe8](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4ebfbe866ccf52884b5c2e0fd6963b87892f1ab8) | feat(auth): localize the student profile screen | Huynh Anh Quoc | — | Tú | Account and profile UI |
| 2026-10-31 | [4342894](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4342894c42ec0a560325511653d5df97cd200d77) | feat(courses): localize the workspace search screen | Huynh Anh Quoc | — | Quốc | Saved data and search |
| 2026-10-31 | [9eb2e82](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/9eb2e82eb2bfbaa93cdd31e1e3e04b2308fbf6f6) | feat(courses): finish the workspace search labels | Huynh Anh Quoc | — | Quốc | Saved data and search |
| 2026-10-31 | [121557d](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/121557dab82ac447fa541fad1acff41df0fc998c) | feat(courses): localize the offline downloads screen | Huynh Anh Quoc | — | Quốc | Offline downloads |
| 2026-10-31 | [640708f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/640708f21ee65708781c0d74e020ab65ad8c84e4) | feat(courses): finish the offline downloads labels | Huynh Anh Quoc | — | Quốc | Offline downloads |
| 2026-10-31 | [1b67ac0](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1b67ac02c9d3720a8942831afb1fd046f7526a06) | feat(courses): localize offline download status labels | Huynh Anh Quoc | — | Quốc | Offline downloads |
| 2026-10-31 | [d3c77f6](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/d3c77f616e8c64ffa486ef042186f331c2f400b7) | feat(schedule): localize the calendar export screen | Huynh Anh Quoc | — | Quốc | Calendar export |
| 2026-10-31 | [2c9f619](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2c9f61951d6317dd1fcc367938b7ac287c2c1c25) | feat(schedule): localize the free time finder | Huynh Anh Quoc | — | Quốc | Finding free time |
| 2026-10-31 | [fe6e5f7](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/fe6e5f7ef9ff89bbf81974ace008a5efc059b720) | feat(schedule): finish the free time finder labels | Huynh Anh Quoc | — | Quốc | Finding free time |
| 2026-10-31 | [2c60eb8](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2c60eb8b04254383f11b16041d5ebf9fc19b8c2c) | feat(courses): localize the study AI screen | Huynh Anh Quoc | — | Trung | Study AI and providers |
| 2026-10-31 | [068ba11](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/068ba1108de96d72be0d8762a9f71dbe2fec014c) | feat(courses): localize the study send action | Huynh Anh Quoc | — | Trung | Study AI and providers |
| 2026-10-31 | [adf9605](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/adf960544abd86e4879ecc197552d0192a3b3de3) | feat(courses): localize the study checklist and dialogs | Huynh Anh Quoc | — | Trung | Study AI and providers |
| 2026-10-31 | [dc267a3](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/dc267a33964e4324bca35f189577a880a3b21cd6) | feat(courses): localize the AI connection dialog | Huynh Anh Quoc | — | Trung | Study AI and providers |
| 2026-10-31 | [4eb0562](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4eb05621e77f86e63359161b706de81f9560dbd9) | feat(courses): localize AI connection validation | Huynh Anh Quoc | — | Trung | Study AI and providers |
| 2026-10-31 | [85044ca](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/85044cae4d04a361af5649fed3bf73cb1a25989e) | fix(i18n): correct credits and end-time placeholders | Huynh Anh Quoc | — | Quốc | Time and credit labels |
| 2026-10-31 | [fd9df53](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/fd9df5331557665a8dc709fa6489bb83000bd2a0) | feat(app): localize the schedule widgets | Huynh Anh Quoc | — | Tú | Widgets and date routing |
| 2026-10-31 | [a7c0922](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/a7c09227acae584ffbedbd99c0cc26133ec2fdc9) | feat(app): localize the home widget picker | Huynh Anh Quoc | — | Tú | Widgets and date routing |
| 2026-10-31 | [051191b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/051191be897b1ee2d85300589aa3fa6dad3ce141) | feat(data): localize background notifications | Huynh Anh Quoc | — | Tú | Notifications and deadlines |
| 2026-10-31 | [843c8f1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/843c8f198a79c94d37c24251f004f79c255cdbb4) | docs(i18n): document the language policy and add a text gate | Huynh Anh Quoc | — | Tú | Language and appearance |
| 2026-10-31 | [0c8b666](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/0c8b66664733af4bc4a55cd9734b54c32c2f3a66) | fix(app): import the application R class in the widget picker | Huynh Anh Quoc | — | Tú | Widgets and date routing |
| 2026-10-31 | [cc1f813](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/cc1f813337142aa9a0468eb03702b4f964b80055) | feat(academic): localize student procedure names | Huynh Anh Quoc | — | Trung | Academic records and services |
| 2026-10-31 | [7c6e3d2](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/7c6e3d290d00cb49d023a8b96db19a492b9c4855) | fix(app): translate the widget metadata for Vietnamese | Huynh Anh Quoc | — | Tú | Widgets and date routing |
| 2026-10-31 | [50a5f36](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/50a5f36261f4ee72bd445e9af1274368979aebcf) | test(app): pin English before the profile navigation test | Huynh Anh Quoc | — | Tú | Account and profile UI |
| 2026-10-31 | [74713e1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/74713e1b353f7dd7b7d5227f488c58320a1e434c) | Merge pull request #62 from trungdangtapcode/feature/VN-language | anhquocps-hub | — | Tú | Language and appearance (merge) |
| 2026-10-31 | [4058fb7](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4058fb7a76321e678882dbe152dfcc6db56f1e54) | docs(test): explain Android testing on a rootless host | Nhat Trung Nguyen Tran | — | Trung | Build and release checks |

[Back to the index](#commit-review-index)

### Main 2026-11

| Authored | Commit | Subject | Git author | Co-author | Defense lead | Review focus |
| --- | --- | --- | --- | --- | --- | --- |
| 2026-11-01 | [99126e9](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/99126e98bd3c3292abd72eb1c58605362077f604) | feat(search): index timetable and exams | Huynh Anh Quoc | — | Quốc | Schedule rules |
| 2026-11-01 | [4919c88](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4919c88ae3003bd240f3720af106559b82ab1eea) | Merge pull request #63 from trungdangtapcode/feature/VN-language | anhquocps-hub | — | Tú | Language and appearance (merge) |
| 2026-11-01 | [a4cc5e5](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/a4cc5e5e4cec0952a9fd577c4c5ff4604eef2b03) | docs(research): publish feature and service integration studies | Nhat Trung Nguyen Tran | — | Trung | Service research |
| 2026-11-01 | [25d2774](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/25d2774acaa8ca24add385ac3d01f6f787cec6b1) | chore(repo): ignore ad hoc image captures | Nhat Trung Nguyen Tran | — | Trung | Build and release checks |
| 2026-11-01 | [f9ea024](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/f9ea0248b2f11022f07260746640c4def5a145bb) | chore(repo): sync host testing docs with main | Nhat Trung Nguyen Tran | — | Trung | Build and release checks (merge) |
| 2026-11-01 | [00b6ffd](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/00b6ffd964423ed41cc569bc304b67e39ce0c585) | test(moodle): keep discovery mocks on the test scheduler | Nhat Trung Nguyen Tran | — | Trung | Moodle and Portal data |
| 2026-11-01 | [36271fa](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/36271fa487a30893c2351635ce642579a176908f) | ci(android): collect sign-in images before device teardown | Nhat Trung Nguyen Tran | — | Tú | Sign-in test evidence |
| 2026-11-01 | [bff1d21](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/bff1d21cdd3fc43cb013544cc172304bc8cbd59f) | Merge pull request #61 from trungdangtapcode/docs/host-android-testing | Nhat Trung Nguyen Tran | — | Trung | Build and release checks (merge) |
| 2026-11-01 | [fd32838](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/fd328381af72437f943c1a8fcf5fbb140f31d271) | chore(repo): sync research notes with main | Nhat Trung Nguyen Tran | — | Trung | Service research (merge) |
| 2026-11-01 | [a2044c1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/a2044c1e0c0f0bbc24be80bdb09e7fd845c78797) | Merge pull request #64 from trungdangtapcode/docs/publish-research-notes | Nhat Trung Nguyen Tran | — | Trung | Service research (merge) |
| 2026-11-01 | [ecc95fc](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ecc95fc45c24d0fe23b1427b83271008df1802cf) | feat(courses): add account-scoped local bookmarks | Nhat Trung Nguyen Tran | — | Quốc | Local bookmarks |
| 2026-11-01 | [f8b7ff3](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/f8b7ff351e66f4fa690aae91416e227c322cad56) | feat(auth): localize profile scan viewer and study language chips | Huynh Anh Quoc | — | Trung | Study AI and providers |
| 2026-11-01 | [4bff8d5](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4bff8d58b5c87974bcc33dffa43e8c174701a4c8) | Merge pull request #66 from trungdangtapcode/feat/local-bookmarks | Nhat Trung Nguyen Tran | — | Quốc | Local bookmarks (merge) |
| 2026-11-01 | [057a11d](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/057a11db3eea160de9ae706efa1d271735590a8d) | Merge branch 'main' into feature/VN-language | anhquocps-hub | — | Tú | Language and appearance (merge) |
| 2026-11-01 | [48fd3ba](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/48fd3ba165d4bd05aba5faeca7b5f5bbaa001ee9) | fix(ci): stabilize emulator smoke test and cross-platform gradle checks | Huynh Anh Quoc | — | Trung | Build and release checks |
| 2026-11-01 | [d946c1c](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/d946c1cadc9c0350fd76c03206bf58a8d31098f0) | feat(schedule): add device persistence for personal free-time blocks | Huynh Anh Quoc | — | Quốc | Finding free time |
| 2026-11-01 | [4356c43](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4356c4327ca80355dadb298f0513d03701f65f88) | feat(data): add background WorkManager runner for offline course packs | Huynh Anh Quoc | — | Quốc | Offline downloads |
| 2026-11-01 | [74c042f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/74c042f1394d9431928960e15ad80cca7a7b1871) | feat(schedule): support adding exported events to the device calendar | Huynh Anh Quoc | — | Quốc | Calendar export |
| 2026-11-01 | [5e34d30](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5e34d304b1d06fa8a21ccd4bce8c0c02885f2e5b) | Merge pull request #65 from trungdangtapcode/feature/VN-language | anhquocps-hub | — | Tú | Language and appearance (merge) |
| 2026-11-01 | [7f7ea33](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/7f7ea33851db088953497f39ea8acb168171b32e) | Merge branch 'main' into feature/schedule-offline-enhancements | anhquocps-hub | — | Quốc | Offline downloads (merge) |
| 2026-11-01 | [1cd6f5d](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1cd6f5daca152dac1c87fceb88c45d16f538a018) | Merge pull request #67 from trungdangtapcode/feature/schedule-offline-enhancements | anhquocps-hub | — | Quốc | Offline downloads (merge) |
| 2026-11-01 | [7c8e0cd](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/7c8e0cdfca33939c2046ab08f563b974720e43c9) | feat(schedule): decode UIT room codes into building and floor hints | Huynh Anh Quoc | — | Quốc | Schedule rules |
| 2026-11-01 | [fde4516](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/fde4516b4d4a9bd1135a7fc4641c572ffb7f682e) | feat(auth): support multi-page PDF rendering in profile scan viewer | Huynh Anh Quoc | — | Quốc | Scan and PDF viewing |
| 2026-11-01 | [2b966de](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2b966dee2210e38ea81ec5c7a8a856b193a0ddbf) | feat(courses): ingest downloaded offline course documents into Study AI | Huynh Anh Quoc | — | Trung | Study AI and providers |
| 2026-11-01 | [0a37f8d](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/0a37f8db3eb69fbae270af8bd3f9e0ac7d65f1b6) | style: resolve ktlint formatting violations in data and auth | Huynh Anh Quoc | — | Trung | Build and architecture |
| 2026-11-01 | [8b1928b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/8b1928be08722fd4c71d8c307c4b04968a3aca79) | fix(courses): retain saved-item filters and scroll on return | Nhat Trung Nguyen Tran | — | Quốc | Local bookmarks |
| 2026-11-01 | [806ba94](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/806ba9472d3ff2b9375e4dbbdcbcd515b9367726) | Merge pull request #69 from trungdangtapcode/fix/bookmarks-navigation-state | Nhat Trung Nguyen Tran | — | Quốc | Local bookmarks (merge) |
| 2026-11-01 | [f10744c](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/f10744c0ddee128dcebe54ff43df15a1afb51563) | Merge branch 'main' into feature/study-campus-pdf-upgrades | anhquocps-hub | — | Quốc | Course files and campus tools (merge) |
| 2026-11-01 | [9028bb1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/9028bb1f8cfac745d00955a9bab5dbd8379fe22a) | Merge pull request #68 from trungdangtapcode/feature/study-campus-pdf-upgrades | anhquocps-hub | — | Quốc | Course files and campus tools (merge) |
| 2026-11-01 | [7a2fcd3](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/7a2fcd30a4f71523ed15ac3eca3df04dc7470378) | feat(schedule): share privacy-controlled timetable images | Nhat Trung Nguyen Tran | — | Quốc | Timetable image export |
| 2026-11-01 | [5d077da](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5d077daff810dd745cae99c007204810e1762a13) | fix(schedule): focus widget dates from image sharing | Nhat Trung Nguyen Tran | — | Tú | Widgets and date routing |
| 2026-11-01 | [4e54c8f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4e54c8fa3a275abea779af54f8b229216474972d) | Merge pull request #70 from trungdangtapcode/feat/timetable-image-share | Nhat Trung Nguyen Tran | — | Quốc | Timetable image export (merge) |
| 2026-11-02 | [52c0006](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/52c0006645185c929b7c0fb417c9fe5480992e5b) | feat(workload): add configurable demand and capacity engine | Nhat Trung Nguyen Tran | — | Quốc | Workload estimation |
| 2026-11-02 | [6a6ec96](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/6a6ec96b071a7d95c3220e91cab14c86d0fb9454) | feat(data): persist account-scoped workload planning | Nhat Trung Nguyen Tran | — | Quốc | Workload estimation |
| 2026-11-02 | [11e5c67](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/11e5c6773254fd2404b8a40a888abe29fa134e73) | feat(schedule): add configurable workload preview | Nhat Trung Nguyen Tran | — | Quốc | Workload estimation |
| 2026-11-02 | [78bad1a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/78bad1afbddee8728689dd88b4f47b6646ba8d32) | docs(workload): render algorithm figures from engine fixtures | Nhat Trung Nguyen Tran | — | Quốc | Workload estimation |
| 2026-11-02 | [aba17a4](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/aba17a421a40bd16d90b61225e69a8eb0442c017) | feat(schedule): construct configurable exam revision sessions | Nhat Trung Nguyen Tran | — | Quốc | Exam revision scheduling |
| 2026-11-02 | [43f6e32](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/43f6e32bc24cdddcd8ef24ffa3e1cbfc6b1e72e8) | feat(data): preserve account-scoped revision progress | Nhat Trung Nguyen Tran | — | Quốc | Exam revision scheduling |
| 2026-11-02 | [9a95638](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/9a95638c1d3a7932fcbc10c4ed29bbac8a529876) | feat(schedule): add the mobile exam revision planner | Nhat Trung Nguyen Tran | — | Quốc | Exam revision scheduling |
| 2026-11-02 | [643679f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/643679f23cf610726ac6124f6560b25b2f005d09) | fix(schedule): keep unreserved revision effort visible | Nhat Trung Nguyen Tran | — | Quốc | Exam revision scheduling |
| 2026-11-02 | [c0cd52e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/c0cd52e5c2684ad8391f01497fdecff025ebdfc7) | fix(schedule): scope exam duration controls to analyzed records | Nhat Trung Nguyen Tran | — | Quốc | Exam revision scheduling |
| 2026-11-02 | [913c97e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/913c97e83b0ec061136f1b4643ebbbf8699c9340) | feat(courses): add validated practice generation and local progress | Nhat Trung Nguyen Tran | — | Trung | AI practice sets |
| 2026-11-02 | [461271a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/461271af95e68418b3035489062823a57d02a66f) | feat(courses): add mobile quiz and flashcard review flows | Nhat Trung Nguyen Tran | — | Trung | AI practice sets |
| 2026-11-02 | [6041c93](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/6041c932f5c8e0a0cefcea0484dc2a48b68d70fb) | docs(courses): document AI practice safety and evaluation evidence | Nhat Trung Nguyen Tran | — | Trung | AI practice sets |
| 2026-11-02 | [5d13c76](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5d13c765c5fe2a3f5dde9deb4ad10949c2571166) | fix(courses): read notebooks and preserve literal practice evidence | Nhat Trung Nguyen Tran | — | Trung | AI practice sets |
| 2026-11-02 | [ffaee13](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ffaee13eed1c5ad2b80cca421b7a2efa46e18fac) | docs(courses): record authorized real-course practice evaluation | Nhat Trung Nguyen Tran | — | Trung | AI practice sets |
| 2026-11-02 | [54143a2](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/54143a2ae6c7bb4dd62a55de957a5ee1073962bf) | fix(courses): guard source freshness and library reload state | Nhat Trung Nguyen Tran | — | Trung | AI practice sets |
| 2026-11-02 | [813c1f8](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/813c1f8b0d1c1c2f693bc60678760f604796cdd2) | feat(courses): add selected-code AI tutoring with exact evidence | Nhat Trung Nguyen Tran | — | Trung | Code tutoring |
| 2026-11-02 | [04ddce6](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/04ddce6bc20ca0189f4a8e35555524913f41e289) | docs(courses): document tutor contracts and phone evidence | Nhat Trung Nguyen Tran | — | Trung | Code tutoring |
| 2026-11-02 | [370f8ed](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/370f8edd0deed78a625a6434d7454fd5e23f0bac) | feat(courses): add native PDF reading and local annotations | Nhat Trung Nguyen Tran | — | Quốc | Reading and annotations |
| 2026-11-02 | [22197eb](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/22197eb90f206161fad6242a9e64aa1439485a07) | docs(courses): document PDF reading and phone evidence | Nhat Trung Nguyen Tran | — | Quốc | Reading and annotations |
| 2026-11-02 | [c66968a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/c66968afea616fb43ea24d889445a4e5fa3da869) | chore(repo): preserve PDF fixture bytes as binary assets | Nhat Trung Nguyen Tran | — | Quốc | Reading and annotations |
| 2026-11-02 | [4c2cc10](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4c2cc10bcb6eb53e83d135e6c3cc3155fc4601a5) | fix(courses): refine export copy and native reading checks | Nhat Trung Nguyen Tran | — | Quốc | Reading and annotations |
| 2026-11-02 | [a65c19a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/a65c19aff3f288eb84d85e74d682005fd38f81e3) | fix(courses): resolve interrupted saves and verify actual pinch gestures | Nhat Trung Nguyen Tran | — | Quốc | Reading and annotations |
| 2026-11-02 | [5e9afc6](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5e9afc6da70d4807afb0ed712cedd3556c73ebc8) | test(courses): publish native PDF evidence and synchronize captures | Nhat Trung Nguyen Tran | — | Quốc | Reading and annotations |
| 2026-11-02 | [4f9e502](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4f9e502f534af65de992db62d16613658b5baf12) | docs(search): research semantic course passage retrieval | Nhat Trung Nguyen Tran | — | Trung | BM25 and embeddings |
| 2026-11-02 | [cbd1b60](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/cbd1b607d80a91a266ffda60e6551f82d8816946) | docs(courses): research source-backed knowledge visualization | Nhat Trung Nguyen Tran | — | Trung | Knowledge maps |
| 2026-11-02 | [ae9e647](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ae9e647080eb0e0535919691fb60552a115f35fc) | feat(courses): add source-backed knowledge maps | Nhat Trung Nguyen Tran | — | Trung | Knowledge maps |
| 2026-11-03 | [33d7770](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/33d7770a4ad22e76c8d3e2bcc53451d849e48bcb) | docs(forum): research anonymous Discourse reading | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration |
| 2026-11-03 | [9cea4c9](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/9cea4c91e9f083fb88b376f404a0b70f0327599c) | feat(forum): add dedicated anonymous native reader | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration |
| 2026-11-03 | [9a57de7](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/9a57de7399e8e553461e6f4288b8b018a61565c3) | test(forum): verify opt-in image decoding on Android | Nhat Trung Nguyen Tran | — | Quốc | Rich content and media |
| 2026-11-03 | [830d3c8](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/830d3c8f9ad5b6e3a42ebad0e78fc8cb2422d579) | fix(forum): retain visible reply during state restoration | Nhat Trung Nguyen Tran | — | Tú | Forum navigation and controls |
| 2026-11-03 | [103eba6](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/103eba6673a4acd40630af2137fffc65605eef8e) | fix(forum): retain inline Discourse emoji as text | Nhat Trung Nguyen Tran | — | Quốc | Rich content and media |
| 2026-11-03 | [f6685fb](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/f6685fb594ff639ce94fa5aaf6b7018f89caf739) | test(profile): dispatch Android Back through UiAutomation | Nhat Trung Nguyen Tran | — | Tú | Account and profile UI |
| 2026-11-03 | [a88c39b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/a88c39b1db90b8f9258077ba3e540bfcfedb1a93) | fix(forum): refresh the active workspace destination | Nhat Trung Nguyen Tran | — | Tú | Forum navigation and controls |
| 2026-11-03 | [4b05e29](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4b05e296559072831312bbff6d4ac2b2ed812dcd) | test(forum): render current UIT responses in the production reader | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration |
| 2026-11-03 | [1417d5c](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1417d5c293b511050a1c2abeb36b4a5020856c4d) | docs(forum): replace fixture screenshots with live UIT captures | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration |
| 2026-11-03 | [5a79f13](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5a79f131f951b24212e436ae35020fcb89c9e63e) | docs(forum): require full web parity and record UIT capability audit | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration |
| 2026-11-03 | [368218a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/368218a88915493697497a45dcd73d8fc95faa2b) | feat(forum): preserve rich content and add media and revision readers | Nhat Trung Nguyen Tran | — | Quốc | Rich content and media |
| 2026-11-03 | [b18d8ba](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/b18d8ba546594199c6d2f73c72c678dae6a9e2b6) | feat(forum): add public discovery filters and tag browsing | Nhat Trung Nguyen Tran | — | Tú | Forum navigation and controls |
| 2026-11-03 | [4d3f41d](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4d3f41d5efbf97581f1fd20d10c13b65366d404d) | test(forum): verify write contracts in an isolated Discourse lab | Nhat Trung Nguyen Tran | — | Tú | Forum account state |
| 2026-11-03 | [cb36316](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/cb3631601cd9dcc678eee006d1a16d456e402a9a) | feat(forum): add native sessions and account participation | Nhat Trung Nguyen Tran | — | Tú | Forum account state |
| 2026-11-03 | [5c907fd](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5c907fdb4a91f421516046d4fc56018c7780a129) | docs(forum): record native account contracts and live evidence | Nhat Trung Nguyen Tran | — | Tú | Forum account state |
| 2026-11-03 | [118914a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/118914af76af34112d149734f924ced1a3c91823) | docs(forum): audit Discourse parity with reproducible defects | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration |
| 2026-11-03 | [8f2a9de](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/8f2a9defde0018389822dcbb135141c783db8101) | fix(forum): preserve drafts and correct chat and poll behavior | Nhat Trung Nguyen Tran | — | Tú | Forum navigation and controls |
| 2026-11-03 | [09a5826](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/09a5826aa5c9d8e8ca3820b5bd72f219742e89bf) | feat(schedule): share selected calendar occurrences as ICS | Nhat Trung Nguyen Tran | — | Quốc | Calendar export |
| 2026-11-03 | [5b70a1e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5b70a1e71a56a13c5fd9e247db941629e63f84f1) | feat(inbox): aggregate official UIT announcements | Nhat Trung Nguyen Tran | — | Tú | Official notice inbox |
| 2026-11-03 | [12a5f05](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/12a5f05916e467949352ce5267e8e535dabd7488) | docs(inbox): include recording flag in live verification command | Nhat Trung Nguyen Tran | — | Tú | Official notice inbox |
| 2026-11-04 | [efc8193](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/efc8193e4663f1e75dd78452823cb8a1167cc1a9) | feat(assistant): add source-backed announcement workspaces | Nhat Trung Nguyen Tran | — | Trung | Assistant conversation flow |
| 2026-11-04 | [963a34c](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/963a34c03e43a8eaabdaee9d61b6d2e0c7a941c6) | docs(ai): audit provider evidence and identify expired API key | Nhat Trung Nguyen Tran | — | Trung | Assistant conversation flow |
| 2026-11-04 | [80a3080](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/80a3080f887f74e122fc0cb13070145c1f24b782) | fix(assistant): align evidence and citation limits with live output | Nhat Trung Nguyen Tran | — | Trung | Assistant conversation flow |
| 2026-11-04 | [c05ea6a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/c05ea6aafa5966b35f82df897d063c77586ce975) | Merge pull request #71 from trungdangtapcode/feat/configurable-workload | Nhat Trung Nguyen Tran | — | Quốc | Workload estimation (merge) |
| 2026-11-04 | [5ee6c06](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5ee6c0647f8e76f4c0cc565bcfe049997ca478d9) | chore(repo): sync main before landing PR #72 | Nhat Trung Nguyen Tran | — | Quốc | Exam revision scheduling (merge) |
| 2026-11-04 | [2556760](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2556760f997f153cc88431779248403ef5e38ad0) | feat(schedule): add configurable exam revision planning (#72) | Nhat Trung Nguyen Tran | — | Quốc | Exam revision scheduling (merge) |
| 2026-11-04 | [11c1e20](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/11c1e20263071b3eead2af8635d1586faa7312da) | feat(courses): add source-linked AI quizzes and flashcards (#73) | Nhat Trung Nguyen Tran | — | Trung | AI practice sets (merge) |
| 2026-11-04 | [1171072](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1171072410d19cb8c5c68e0329bb6b6877a2cd65) | feat(courses): add selected-code AI tutor (#74) | Nhat Trung Nguyen Tran | — | Trung | Code tutoring (merge) |
| 2026-11-04 | [7edab91](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/7edab913a8ac2ccbb7792c02fb7d8f7fb94627ae) | feat(courses): add native PDF reader and local annotations (#75) | Nhat Trung Nguyen Tran | — | Quốc | Reading and annotations (merge) |
| 2026-11-04 | [eb43457](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/eb4345758bfb24465907e3491821bf33be9cfdc4) | feat(courses): add source-backed knowledge maps (#77) | Nhat Trung Nguyen Tran | — | Trung | Knowledge maps (merge) |
| 2026-11-04 | [da70a9b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/da70a9b612c6f852b15adb9628f4a858138d50ed) | style(forum): fix reader test formatting before landing | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration |
| 2026-11-04 | [627084a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/627084a30b2a5733d3a5701da5aa5bd3eecb11bd) | feat(forum): add dedicated anonymous UIT Forum reader (#78) | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration (merge) |
| 2026-11-04 | [6b8d4f1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/6b8d4f1eb7e2fc8e9b5f24484e1e1d4a4d3f35c7) | chore(forum): sync main and retain parity test updates | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration (merge) |
| 2026-11-04 | [a42a209](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/a42a2090d7efe3b733637037b14c497ded022cdd) | feat(forum): extend native reading and account parity (#79) | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration (merge) |
| 2026-11-04 | [ec168ec](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ec168ece6243d345d6d6ac3a5f96136786e69f92) | feat(schedule): share selected calendar occurrences as ICS (#80) | Nhat Trung Nguyen Tran | — | Quốc | Calendar export (merge) |
| 2026-11-04 | [2862d42](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2862d42960ccc0e49d5a97b81376c1db6eaee693) | feat(inbox): aggregate official UIT announcements (#81) | Nhat Trung Nguyen Tran | — | Tú | Official notice inbox (merge) |
| 2026-11-04 | [88f059a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/88f059ab6a117c6f2da2f66ff2d4c705563694c3) | feat(assistant): stream direct responses with transient previews | Nhat Trung Nguyen Tran | dt240405 | Trung | Assistant conversation flow |
| 2026-11-04 | [ff2dee1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ff2dee1678012f9b5633a5225437c3bfdf2291a2) | feat(assistant): redesign phone conversations around chat messages | Nhat Trung Nguyen Tran | dt240405 | Trung | Assistant conversation flow |
| 2026-11-04 | [73e2600](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/73e2600c9973747f7f2280dcc140433d0618bffe) | feat(assistant): add source-backed announcement workspaces (#82) | Nhat Trung Nguyen Tran | — | Trung | Assistant conversation flow (merge) |
| 2026-11-05 | [81d07df](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/81d07dfc469b5c929d096dcfe52ff0d30adb8ef1) | feat(assistant): add attributed public Forum digests | Nhat Trung Nguyen Tran | — | Trung | Forum summaries |
| 2026-11-05 | [b16dbb2](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/b16dbb2f60add0625603470a3cdc773e8cb762c1) | Merge pull request #83 from trungdangtapcode/feat/forum-ai-digest | Nhat Trung Nguyen Tran | — | Trung | Forum summaries (merge) |
| 2026-11-05 | [0d9f24c](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/0d9f24cfe973a12c32b45cd0a42494b688d54e31) | feat(search): add BM25 and experimental semantic passage search | Nhat Trung Nguyen Tran | — | Trung | BM25 and embeddings |
| 2026-11-05 | [2adf47e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2adf47e4af5bb051a8f76fc4b5a5ae528625c469) | feat(courses): review file readiness and reuse saved embeddings | Nhat Trung Nguyen Tran | — | Trung | BM25 and embeddings |
| 2026-11-05 | [0b879d9](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/0b879d958bf81efb51b77e09856b54176911a862) | docs(courses): explain search storage and private file access | Nhat Trung Nguyen Tran | — | Trung | BM25 and embeddings |
| 2026-11-05 | [2edab00](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2edab008df28ea7c8c3e713f1ec3602063c7ca51) | fix(forum): restore inline media and mobile post controls | Nhat Trung Nguyen Tran | — | Tú | Forum navigation and controls |
| 2026-11-05 | [95b4266](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/95b4266ad57bf905b0f0388471851a9b5a7ae245) | test(forum): capture the real ICPC table and compare source cells | Nhat Trung Nguyen Tran | — | Quốc | Rich content and media |
| 2026-11-05 | [d1e5a95](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/d1e5a955f6298836b1d39e3cb40ffaebce6f47cc) | style(forum): satisfy lint in live table capture tests | Nhat Trung Nguyen Tran | — | Quốc | Rich content and media |
| 2026-11-05 | [1d1c9b3](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1d1c9b381d2c97315c90e13390aba950e106c29d) | Merge pull request #84 from trungdangtapcode/feat/course-passage-search | Nhat Trung Nguyen Tran | — | Trung | BM25 and embeddings (merge) |
| 2026-11-05 | [54e19b5](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/54e19b57d56c7fa55cc7743be1231df6dd8a34a5) | Merge branch 'main' into feat/course-search-sync-ux | Nhat Trung Nguyen Tran | — | Trung | BM25 and embeddings (merge) |
| 2026-11-05 | [fed9d6d](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/fed9d6df41eda11a2c96e413c29369e2ef7b8b21) | Merge pull request #85 from trungdangtapcode/feat/course-search-sync-ux | Nhat Trung Nguyen Tran | — | Trung | BM25 and embeddings (merge) |
| 2026-11-05 | [ea9e59e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ea9e59e616aa19b78254f007bf9f7387b46a0786) | chore(repo): update forum branch after search merges | Nhat Trung Nguyen Tran | — | Trung | Public Forum integration (merge) |
| 2026-11-05 | [315ea25](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/315ea25090eb049888f8ed540882788ff738dc7d) | Merge pull request #86 from trungdangtapcode/feat/forum-mobile-reading-ux | Nhat Trung Nguyen Tran | — | Tú | Forum navigation and controls (merge) |
| 2026-11-06 | [6d60413](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/6d60413b64ee9df2f4e0a64febb6cc04de2aca40) | ci: limit Android checks to ready main pull requests | Nhat Trung Nguyen Tran | — | Trung | Build and release checks |
| 2026-11-06 | [4e786ec](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4e786ecd9a6bbde315a35e239bd2b0493ee4b978) | feat(ai): add ChatGPT plan sign-in and shared AI connection | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-06 | [83281eb](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/83281ebd972a1e31387f68306e720502a5a9a767) | docs(ai): explain ChatGPT plan auth and preview acceptance | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-06 | [1a7c004](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1a7c0048d27bc0b6e57ce560dddf892e0586ab62) | fix(ai): accept null namespaces in direct API tool calls | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-06 | [bc91414](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/bc91414630d9a2b16667bd7d81cdfb674fbb2669) | fix(ai): recover ChatGPT model loading after sign-in | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-06 | [f14110d](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/f14110d5155d834905b0d84759257352c8d863dd) | chore(ai): add isolated browser and device auth probe | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-06 | [a3230d8](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/a3230d8b1b1f8f94395f08497ce095b6221a0104) | fix(ai): keep the local auth probe available between SSH sessions | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-06 | [991dd17](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/991dd177316640cfe5c8556b59ca8377709b1ac6) | fix(ai): prepare sign-in URLs before opening provider tabs | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-06 | [ee9727a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ee9727a9247e73f2600bff9a98a1c6eefe9d45df) | fix(ai): preserve native ChatGPT catalog recovery state | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-06 | [fcd3162](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/fcd3162edd1421ab7c8f3e0fcc6fd837502d3395) | fix(ai): diagnose interrupted ChatGPT catalog requests | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-06 | [bca2601](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/bca2601ad626e64802e5724251aef98b28d49302) | fix(ai): expose native assistant response failures | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-06 | [6306d8e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/6306d8e98c1acc677f657081591133f5b0c33273) | fix(ai): assemble streamed output and preserve answer phases | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-07 | [15cf17a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/15cf17a91e66004bac3c70549ade5c9fadbb7de7) | Merge pull request #87 from trungdangtapcode/chore/limit-actions-ci | Nguyễn Trần Nhật Trung | — | Trung | Build and release checks (merge) |
| 2026-11-07 | [6813664](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/68136646abb05d1aa0d66a87bde2a06ef783a5c9) | Merge pull request #88 from trungdangtapcode/feat/chatgpt-plan-sign-in | Nguyễn Trần Nhật Trung | — | Trung | ChatGPT connection (merge) |
| 2026-11-07 | [56524af](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/56524af58f45d3c54b06699ad3b0592ae2f8ef36) | fix(ai): inspect response bodies and add native subscriber probe | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-07 | [cad7f0f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/cad7f0fa0db689b45da48675e337ac84a06bdc78) | docs(ai): record real subscriber inference and preview acceptance | Nhat Trung Nguyen Tran | — | Trung | ChatGPT connection |
| 2026-11-07 | [869284f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/869284f8a9ea5a1d47e63e2c0d914c5c345476ec) | Merge pull request #89 from trungdangtapcode/chore/chatgpt-auth-probe | Nguyễn Trần Nhật Trung | — | Trung | ChatGPT connection (merge) |
| 2026-11-07 | [34bc923](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/34bc9232062f1667477f2faae7603e49abe71fc4) | docs(ai): add real-source assistant acceptance questions | Nhat Trung Nguyen Tran | dt240405 | Trung | Assistant evaluation |
| 2026-11-07 | [2802a0b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2802a0ba6eb8f04c374c31d45330be7d51c68fe2) | Merge pull request #94 from trungdangtapcode/docs/assistant-real-data-test-cases | Nguyễn Trần Nhật Trung | — | Trung | Assistant evaluation (merge) |
| 2026-11-07 | [cd505ec](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/cd505ec8aba75667adf166b81a1ff95f7b7595ba) | docs(ai): add Vietnamese acceptance question table | Nhat Trung Nguyen Tran | dt240405 | Trung | Assistant evaluation |
| 2026-11-07 | [d6b9ed1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/d6b9ed16e10a2b320f90e70283c83aff94ee6a57) | Merge pull request #95 from trungdangtapcode/docs/vietnamese-assistant-test-prompts | Nguyễn Trần Nhật Trung | — | Trung | Assistant evaluation (merge) |
| 2026-11-08 | [ff5236b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ff5236bf21d82194ec90803ee142b6f1e2a9ca47) | feat(notifications): remind pending assignments every eight hours | Nhat Trung Nguyen Tran | dt240405 | Tú | Notifications and deadlines |
| 2026-11-08 | [d28d2b9](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/d28d2b991a38c079e4bdb3070bbd76b0098f0819) | test(notifications): verify reminders with the owner UIT account | Nhat Trung Nguyen Tran | dt240405 | Tú | Notifications and deadlines |
| 2026-11-09 | [db16591](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/db165913e2f84db67230635327bbeb1f915e930d) | Merge pull request #96 from trungdangtapcode/feat/assignment-eight-hour-reminders | Nguyễn Trần Nhật Trung | — | Tú | Notifications and deadlines (merge) |
| 2026-11-12 | [937cbc2](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/937cbc2e18dec190ad10679b9abfcb1b8293d18b) | feat(uma): integrate the official UIT assistant | Nhat Trung Nguyen Tran | dt240405 | Trung | UMA session and TLS |
| 2026-11-15 | [3c3d41a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/3c3d41a0c20a8b14d3929d281c61ab71f2b5c967) | fix(auth): cover UMA in Android TLS compatibility policy | Nhat Trung Nguyen Tran | dt240405 | Trung | UMA session and TLS |
| 2026-11-27 | [30c3c6a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/30c3c6a1f5c13fd70b95c27c810508acc452c370) | docs(seminar): add SE114 deep links slide source | Nhat Trung Nguyen Tran | — | Tú | App Links and deep links |
| 2026-11-27 | [d0f2dce](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/d0f2dce512f3f22bb609ae0bb61670d535befdda) | docs(policy): publish privacy and terms draft | Nhat Trung Nguyen Tran | — | Trung | Privacy and release policy |

[Back to the index](#commit-review-index)

### Main 2026-12

| Authored | Commit | Subject | Git author | Co-author | Defense lead | Review focus |
| --- | --- | --- | --- | --- | --- | --- |
| 2026-12-10 | [4dbcc00](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4dbcc006c51d6cf8f1f9964a401734ae79dede43) | fix(data): propagate truncated EOF and fix KnowledgeNativeTest | Nhat Trung Nguyen Tran | — | Trung | Knowledge maps |
| 2026-12-10 | [7e01b7a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/7e01b7a448af34a9da696212ee04f26878c08b01) | Merge pull request #99 from trungdangtapcode/fix/ci-test-stability | Nguyễn Trần Nhật Trung | — | Trung | Knowledge maps (merge) |
| 2026-12-10 | [2479254](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2479254cabdd6c44d5037db983923ce752812057) | Merge branch 'main' into feat/uma-chatbot | Nguyễn Trần Nhật Trung | — | Trung | UMA session and TLS (merge) |
| 2026-12-10 | [dce7cfb](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/dce7cfbf5848d2b403d47b90ea6a278c3cc08d07) | Merge branch 'main' into docs/se114-and-policy | Nguyễn Trần Nhật Trung | — | Trung | Privacy and release policy (merge) |
| 2026-12-10 | [de38e80](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/de38e80a36d3e338e8a3cacf0ee73f3215560cf0) | Merge pull request #98 from trungdangtapcode/docs/se114-and-policy | Nguyễn Trần Nhật Trung | — | Trung | Privacy and release policy (merge) |
| 2026-12-10 | [eeb4591](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/eeb45910547d640235634b8620cbab53ec376aa8) | Merge branch 'main' into feat/uma-chatbot | Nguyễn Trần Nhật Trung | — | Trung | UMA session and TLS (merge) |
| 2026-12-10 | [c1ebbec](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/c1ebbec8c83b338f4dc439cbe97cb574b43b5992) | Merge pull request #97 from trungdangtapcode/feat/uma-chatbot | Nguyễn Trần Nhật Trung | — | Trung | UMA session and TLS (merge) |
| 2026-12-19 | [e37c9e7](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/e37c9e7470cdd3734e0f38340792e2b1aa0e8ea5) | feat(schedule): add opt-in app links for the seminar preview | Nhat Trung Nguyen Tran | — | Tú | App Links and deep links |
| 2026-12-20 | [8755739](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/8755739994eac8cdba248881b5b3852c26308ee7) | docs(seminar): publish the complete SE114 app links materials | Nhat Trung Nguyen Tran | — | Tú | App Links and deep links |
| 2026-12-20 | [d04ee8a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/d04ee8a32a3a26a5b077a956d9dd0d61fc754c73) | docs(seminar): include the slide PDFs in the repository | Nhat Trung Nguyen Tran | — | Tú | App Links and deep links |
| 2026-12-20 | [90f9b1f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/90f9b1f34180fb30cee43a25bc9b1eb08cb8bc21) | style(app): format seminar app link helpers | Nhat Trung Nguyen Tran | — | Tú | App Links and deep links |
| 2026-12-20 | [fa92dcc](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/fa92dcc48b32b86267c265336fe13c33c479d7c1) | Merge pull request #100 from trungdangtapcode/docs/se114-seminar-materials | Nguyễn Trần Nhật Trung | — | Tú | App Links and deep links (merge) |
| 2026-12-21 | [3892f8f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/3892f8f1b590e249edb27f941fdd2ea5e93ba4ea) | fix(auth): reconnect existing Courses accounts | Nhat Trung Nguyen Tran | — | Tú | Sign-in and session renewal |
| 2026-12-21 | [47a2d7b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/47a2d7bdfe25571e6dabf704cd9106886a1f44c8) | chore(repo): ignore local seminar working files | Nhat Trung Nguyen Tran | — | Tú | App Links and deep links |
| 2026-12-21 | [2e14b14](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2e14b14a9ac36f8535932f1fdbb9b19451665274) | build(android): prepare SDK 36 and release signing | Nhat Trung Nguyen Tran | — | Trung | Build and release checks |
| 2026-12-27 | [ed8458b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ed8458be47e646993004b7f9d71cebde813ba1c4) | build(android): integrate main and align Android 36 setup | Nhat Trung Nguyen Tran | — | Trung | Build and release checks (merge) |
| 2026-12-27 | [1edb2ca](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1edb2ca6060c6f51d7b909d87bc5c5d06b4e3d2d) | test(auth): support direct redirects to the UIT SSO form | Nhat Trung Nguyen Tran | — | Tú | Sign-in and session renewal |
| 2026-12-27 | [4fa24ec](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4fa24ecd4933caf5d2d2430747736ba415d16fae) | Merge pull request #101 from trungdangtapcode/fix/courses-reconnect | Nguyễn Trần Nhật Trung | — | Tú | Sign-in and session renewal (merge) |
| 2026-12-27 | [3d4a83e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/3d4a83e2fcd8e2cf841e034566af42e071cb93e6) | fix(sync): preserve deadlines and news across partial Moodle refreshes | Nhat Trung Nguyen Tran | — | Trung | Moodle and Portal data |
| 2026-12-27 | [3060728](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/30607281ca3c6110e283d34462bc165f1780e77f) | fix(inbox): reveal deadlines when a reminder interrupts chat | Nhat Trung Nguyen Tran | — | Tú | Notifications and deadlines |
| 2026-12-27 | [0302f04](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/0302f04eb0c7116b61d5ea34707cd8e0474ae44d) | feat(ui): add motion to schedule, topic navigation and chat | Nhat Trung Nguyen Tran | — | Quốc | Schedule rules |
| 2026-12-27 | [22ac636](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/22ac636bd6906410047d11b81667f7354aa582c9) | docs(assistant): define discovery and academic evaluation gates | Nhat Trung Nguyen Tran | — | Trung | Assistant evaluation |
| 2026-12-27 | [4a95020](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4a95020bc3abc8eaef93bad281f66b90b36b52d6) | feat(assistant): discover public UIT notices and Forum evidence | Nhat Trung Nguyen Tran | — | Trung | Assistant sources and citations |
| 2026-12-27 | [b9190a3](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/b9190a3429b6594fcedd559ed9595f5d1b58d4d5) | feat(assistant): read consented student records and model GPA scenarios | Nhat Trung Nguyen Tran | — | Trung | Private assistant and GPA |
| 2026-12-27 | [d3b34cc](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/d3b34cc139c06149eb92cf8b3900f6747fb5dcea) | feat(assistant): search CTSV and cite relevant public passages | Nhat Trung Nguyen Tran | — | Trung | Assistant sources and citations |
| 2026-12-27 | [c2675f8](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/c2675f8a83bf66d8c30df63b584fc40b6a395af5) | fix(sync): reject malformed collections and fence account removal | Nhat Trung Nguyen Tran | — | Trung | Moodle and Portal data |
| 2026-12-27 | [27eadd1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/27eadd17f830cb37bdbb4474176be1d29968d56a) | fix(inbox): route general deadline alerts to the upcoming list | Nhat Trung Nguyen Tran | — | Tú | Notifications and deadlines |
| 2026-12-27 | [63690dd](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/63690ddd80de63cfbe3aec3c138fbe41384d9534) | fix(assistant): retain the search year and vocabulary revision | Nhat Trung Nguyen Tran | — | Trung | Assistant sources and citations |
| 2026-12-27 | [dba450a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/dba450a9cf0a6fed2d3f3fda800ab1cdda91b60f) | feat(assistant): add private student chat and source-only search | Nhat Trung Nguyen Tran | — | Trung | Private assistant and GPA |
| 2026-12-27 | [0c3ef3f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/0c3ef3fece65d97353845b370a17e6d094790225) | fix(ui): restore Forum focus and jump directly to Today | Nhat Trung Nguyen Tran | — | Tú | Phone UI and navigation |
| 2026-12-27 | [c714a79](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/c714a796df937803743a7e13d36d6565ea2e8e6f) | docs(assistant): document permissions, calculations and release gates | Nhat Trung Nguyen Tran | — | Trung | Private assistant and GPA |
| 2026-12-27 | [2084efd](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/2084efdebab0cc255abc1e1b78ecb20c35878e87) | fix(announcements): keep assistant reads from consuming feed alerts | Nhat Trung Nguyen Tran | — | Trung | Assistant evaluation |
| 2026-12-27 | [bf8bd7e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/bf8bd7e1f37ba4dce0308338696bd63ff7e352c4) | fix(data): keep student snapshots and Moodle updates consistent | Nhat Trung Nguyen Tran | — | Trung | Moodle and Portal data |
| 2026-12-27 | [db7e098](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/db7e0983174af742d2f7fdffe25e54cca90eb87c) | fix(assistant): keep personal grades out of public policy prompts | Nhat Trung Nguyen Tran | — | Trung | Private assistant and GPA |
| 2026-12-27 | [4a01b6a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4a01b6a4c511838ae25c48fb7a90edcef92089ff) | fix(search): verify requested years and follow public archive pages | Nhat Trung Nguyen Tran | — | Trung | Assistant sources and citations |
| 2026-12-27 | [0cbd0ee](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/0cbd0ee51aa1c68b3cffb6efe0d7ccf03785daef) | fix(assistant): carry GPA edits through private follow-up questions | Nhat Trung Nguyen Tran | — | Trung | Private assistant and GPA |
| 2026-12-27 | [ae6649b](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ae6649b102e5810033c8c0e94a424260a2b91e8b) | test(assistant): cover boundary dates and grade goals independently | Nhat Trung Nguyen Tran | — | Trung | Private assistant and GPA |
| 2026-12-27 | [e05d9ee](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/e05d9eef04a238e2ac1c081be2ee90ab6ea6bc11) | fix(assistant): protect more self-reported grade formats | Nhat Trung Nguyen Tran | — | Trung | Private assistant and GPA |
| 2026-12-27 | [675b079](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/675b0792288f047cd6b0147b97efad79f9332993) | test(assistant): exercise every cited source on phone layouts | Nhat Trung Nguyen Tran | — | Trung | Assistant evaluation |
| 2026-12-27 | [c4f684f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/c4f684f7305db27e071dc5e13a0461b093bcacc6) | Merge pull request #107 from trungdangtapcode/feat/privacy-policy | Nguyễn Trần Nhật Trung | — | Trung | Privacy and release policy (merge) |
| 2026-12-28 | [70f3fcd](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/70f3fcde3e8a1c535ac6b6768c78f6a78be6c2f1) | test(app): tap posted reminders and exercise private grade edits | Nhat Trung Nguyen Tran | — | Trung | Private assistant and GPA |
| 2026-12-28 | [73de1b3](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/73de1b31e163c14b0386a536aacc7dc517841324) | docs(app): record privacy boundaries and Android verification | Nhat Trung Nguyen Tran | — | Trung | Privacy and release policy |
| 2026-12-28 | [77ba81f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/77ba81f7357ca23c403550325a77bfdf408cf672) | docs(privacy): publish the bilingual UIT Mobile policy | Nhat Trung Nguyen Tran | — | Trung | Privacy and release policy |
| 2026-12-28 | [ac39db2](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ac39db29ac3162bdf35d2595e4ed5d9a8c54d03f) | feat(auth): let students read the privacy policy offline | Nhat Trung Nguyen Tran | — | Tú | Account privacy controls |
| 2026-12-28 | [800ba73](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/800ba73c5297b8ca7f6a0f52b71c716f27e64fd5) | docs(play): explain privacy updates and safe reviewer access | Nhat Trung Nguyen Tran | — | Trung | Privacy and release policy |
| 2026-12-28 | [b820c02](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/b820c026d1cb444925459098062610f320dd9a9f) | Merge pull request #106 from trungdangtapcode/feat/mobile-reliability-and-assistant | Nguyễn Trần Nhật Trung | — | Trung | Private assistant and GPA (merge) |

[Back to the index](#commit-review-index)

### Release branch

These changes were reachable from the release work but outside the main snapshot.

| Authored | Commit | Subject | Git author | Co-author | Defense lead | Review focus |
| --- | --- | --- | --- | --- | --- | --- |
| 2026-12-29 | [517588d](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/517588d8710c0faa2e4c3d78f0896dc6a1331f90) | fix(assistant): ground questions about student card requirements | Nhat Trung Nguyen Tran | — | Trung | Assistant sources and citations |
| 2026-12-29 | [cf34c8e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/cf34c8e53f9a3aad07cd749d468e2ccab5afdab8) | fix(assistant): cite specific scholarship account instructions | Nhat Trung Nguyen Tran | — | Trung | Assistant sources and citations |
| 2026-12-29 | [224b9f3](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/224b9f354e4c3ee485c2e21c4d806142b9798fb4) | fix(assistant): separate scholarship payment dates from cutoffs | Nhat Trung Nguyen Tran | — | Trung | Assistant sources and citations |
| 2026-12-29 | [707f0de](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/707f0de82f5c7d06a9e267fe8cda1aea95681c0f) | fix(assistant): find dated Portal notices for the requested term | Nhat Trung Nguyen Tran | — | Trung | Assistant sources and citations |
| 2026-12-29 | [d57b2e4](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/d57b2e4e2272ace4995b2d38b63b711424c04f39) | fix(assistant): cite public registration windows | Nhat Trung Nguyen Tran | — | Trung | Assistant sources and citations |
| 2026-12-30 | [50e55c7](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/50e55c7b9ef2cae95f4c5a0214bfb58c59dee65b) | fix(daa): read Portal profiles with resource hints in version 8 | Nhat Trung Nguyen Tran | — | Trung | Moodle and Portal data |
| 2026-12-30 | [e1f7c2f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/e1f7c2f2d1ef53c3dedd2228f3c1b3ee5cd4f086) | docs(play): separate internal verification and publishing steps | Nhat Trung Nguyen Tran | — | Trung | Build and release checks |
| 2026-12-30 | [b5d0ad9](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/b5d0ad9303f6c1adbb1316828ca1e7c78e8e5395) | chore(release): include public discovery fixes from PR #108 | Nhat Trung Nguyen Tran | — | Trung | Build and release checks (merge) |
| 2026-12-30 | [88a47b1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/88a47b1e90bfa3884b356730f89149cdf7a3d4aa) | feat(schedule): edit and safely persist personal time blocks | Nhat Trung Nguyen Tran | — | Quốc | Finding free time |
| 2026-12-30 | [974f144](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/974f144e9ec563c128482ae021156f7149c3913e) | refactor(data): isolate account cleanup and the shared data graph | Nhat Trung Nguyen Tran | — | Trung | Build and architecture |
| 2026-12-30 | [c17a40f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/c17a40ff223be988018d7754174ae25300f01eb5) | refactor(app): separate navigation and refresh each sign-in once | Nhat Trung Nguyen Tran | — | Trung | Build and architecture |
| 2026-12-30 | [cd3e070](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/cd3e070d0d630bfcc20011e9ae397d5684b5cce4) | fix(ui): localize service failures and course actions | Nhat Trung Nguyen Tran | — | Tú | Phone UI and navigation |
| 2026-12-30 | [17f55b1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/17f55b1b441376a68bee90177193fb07cca0bf59) | fix(app): align app languages and exclude private data from backup | Nhat Trung Nguyen Tran | — | Trung | Privacy and release policy |
| 2026-12-30 | [5fd9f83](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5fd9f8391cb267701bad65afb0a01e1d3c7669b2) | fix(widgets): honor the app language on the home screen | Nhat Trung Nguyen Tran | — | Tú | Widgets and date routing |
| 2026-12-30 | [f078e62](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/f078e621741fbc58031753e59124276c0f4fb324) | refactor(assistant): separate private routing and public evidence | Nhat Trung Nguyen Tran | — | Trung | Private assistant and GPA |
| 2026-12-30 | [ad1edb8](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ad1edb8edb7ab7eea6c1dd249984d3028b4d30a9) | docs(test): record public sources and Android verification limits | Nhat Trung Nguyen Tran | — | Trung | Assistant evaluation |
| 2026-12-30 | [7fb512e](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/7fb512e87b8d446e084dcc8af3c2ef027154f2af) | style: normalize Portal conditions and widget test imports | Nhat Trung Nguyen Tran | — | Trung | Portal and widget regression |
| 2026-12-30 | [8efacd4](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/8efacd44842ce87937559e4225302b807c9bfe6e) | build(app): prepare the SE114 candidate as version 0.1.8 | Nhat Trung Nguyen Tran | — | Trung | Build and release checks |
| 2026-12-30 | [4e952b8](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4e952b850541cc45bac5ea9b7b24d7cefecbf36d) | docs(se114): trace the demo from phone screens to storage | Nhat Trung Nguyen Tran | — | Trung | Release walkthrough |
| 2026-12-30 | [4ea9699](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/4ea96990a58bc59373e3af8a6f14b92257d029ea) | style(assistant): format discovery changes on the base branch | Nhat Trung Nguyen Tran | — | Trung | Assistant sources and citations |
| 2026-12-30 | [3a846cc](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/3a846cc9d2d5e7fc9a364c733eafe6a0462a1d2a) | chore(release): align the stacked branch with its formatted base | Nhat Trung Nguyen Tran | — | Trung | Build and release checks (merge) |
| 2026-12-30 | [561882f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/561882f8369cf3fe173274740377ee9e34326caf) | chore(release): integrate the SE114 candidate and verification (#109) | Nguyễn Trần Nhật Trung | — | Trung | Build and release checks (merge) |
| 2026-12-30 | [8ba059f](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/8ba059f42371bd11e32a5cf0155639803b9111dd) | fix(app): preserve launcher identity on reminder navigation | Nhat Trung Nguyen Tran | — | Tú | Notifications and deadlines |

[Back to the index](#commit-review-index)

### Other remote branches

These evidence commits are on `docs/live-search-download-evidence` and
`docs/bookmarks-live-evidence`. They are outside both snapshots above.

| Authored | Commit | Subject | Git author | Co-author | Defense lead | Review focus |
| --- | --- | --- | --- | --- | --- | --- |
| 2026-10-31 | [1869f75](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/1869f75c397bf7a881d5b15d432faeffb3775504) | docs(test): add private account feature evidence images | Nhat Trung Nguyen Tran | — | Quốc | Saved data and search |
| 2026-11-01 | [b2ce0f0](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/b2ce0f000ad1c366fc383693e6d33417303706c2) | docs(test): add authenticated bookmark evidence | Nhat Trung Nguyen Tran | — | Quốc | Local bookmarks |
| 2026-11-01 | [c805968](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/c8059684072551576db59b432a3abb58403b98b3) | docs(test): record read-only bookmark recheck | Nhat Trung Nguyen Tran | — | Quốc | Local bookmarks |
| 2026-11-01 | [5438146](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/5438146205125567aaf58fd9c993cb6d27b6fead) | docs(test): attach independent bookmark visual review | Nhat Trung Nguyen Tran | — | Quốc | Local bookmarks |

[Back to the index](#commit-review-index)

### Local copies

These IDs exist only in local references. Their full Git trees match the
linked public snapshots. Count the underlying work once. The names in
these rows come from the local records, which may lack a later co-author trailer.

| Authored | Commit | Subject | Git author | Co-author | Defense lead | Review focus |
| --- | --- | --- | --- | --- | --- | --- |
| 2026-11-04 | `6594db1` | feat(assistant): stream direct responses with transient previews | Nhat Trung Nguyen Tran | — | Trung | Assistant conversation flow · same tree as [88f059a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/88f059ab6a117c6f2da2f66ff2d4c705563694c3) |
| 2026-11-04 | `82d5939` | feat(assistant): redesign phone conversations around chat messages | Nhat Trung Nguyen Tran | — | Trung | Assistant conversation flow · same tree as [ff2dee1](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/ff2dee1678012f9b5633a5225437c3bfdf2291a2) |
| 2026-11-27 | `9c7806d` | docs(seminar): add SE114 deep links slide source | Nhat Trung Nguyen Tran | — | Tú | App Links and deep links · same tree as [30c3c6a](https://github.com/trungdangtapcode/UIT-Mobile-kt/commit/30c3c6a1f5c13fd70b95c27c810508acc452c370) |

[Back to the index](#commit-review-index)
