# SE114 live edit guide

Study guide for the room schedule feature built on d389f79. This guide is separate from the course report. Line numbers can move. Search for the named symbol if your checkout differs.

In VS Code press **Ctrl+P** and paste the filename and line from a link. Use **Ctrl+Shift+F** to find usages and tests. For XML files use **Ctrl+Shift+F** with the resource key in the correct feature module. Start with one observable change, predict the result, then check a normal case and a boundary case.

## Trung · Assistant, GPA and architecture

| Request | Start here | Check after editing |
| --- | --- | --- |
| Change public chat turn limit from 12 to 15 | [`Assistant.kt:116`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/Assistant.kt#L116) → [`AssistantComposer.kt:35`](../feature/dashboard/src/main/kotlin/vn/edu/uit/mobile/dashboard/AssistantComposer.kt#L35) → [`AssistantRepository.kt:105`](../core/data/src/main/kotlin/vn/edu/uit/mobile/data/AssistantRepository.kt#L105) | Change AssistantRules.TURNS. The [history reader](../core/data/src/main/kotlin/vn/edu/uit/mobile/data/AssistantCodec.kt#L132) uses that limit too. With 14 existing turns, accept one more. At 15, block another public turn. WORKSPACES limits a different object. |
| Change question length from 1,200 to 800 | [`AssistantComposer.kt:70`](../feature/dashboard/src/main/kotlin/vn/edu/uit/mobile/dashboard/AssistantComposer.kt#L70) → [`Assistant.kt:137`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/Assistant.kt#L137) | Keep input and validation aligned. Check the [saved question limit](../core/data/src/main/kotlin/vn/edu/uit/mobile/data/AssistantCodec.kt#L135) before raising the limit. Preserve readability of older questions if lowering it. Check 800 and 801 characters. Do not globally replace 1200 in checklists or saved history. |
| Trace a personal GPA question | [`AssistantComposer.kt:29`](../feature/dashboard/src/main/kotlin/vn/edu/uit/mobile/dashboard/AssistantComposer.kt#L29) → [`StudentContext.kt:150`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/StudentContext.kt#L150) → [`AssistantRepository.kt:93`](../core/data/src/main/kotlin/vn/edu/uit/mobile/data/AssistantRepository.kt#L93) | Keep both privacy checks. Without a personal handler, the question must stay out of public search. |
| Explain the difference between at least 9 and above 9 | [`StudentGrades.kt:182`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/StudentGrades.kt#L182) → [`StudentGrades.kt:187`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/StudentGrades.kt#L187) | For 3 credits at 8 and 4 pending credits, the thresholds 9.00 and 9.01 require 9.75 and 9.77 respectively. The official Portal GPA stays unchanged. |
| Change BM25 defaults | [`PassageSearch.kt:9`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/PassageSearch.kt#L9) → [`PassageSearch.kt:137`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/PassageSearch.kt#L137) | Check configuration bounds and any saved settings. Compare rankings on the same passages. |
| Find how the schedule gets its data | [`WorkspaceModule.kt:44`](../app/src/main/kotlin/vn/edu/uit/mobile/WorkspaceModule.kt#L44) → [`ScheduleViewModel.kt:34`](../feature/schedule/src/main/kotlin/vn/edu/uit/mobile/schedule/ScheduleViewModel.kt#L34) → [`UitGraph.kt:48`](../core/data/src/main/kotlin/vn/edu/uit/mobile/data/UitGraph.kt#L48) | Identify the activity-owned model and the shared repository. Keep I/O out of the composable. |

## Quốc · Schedule and offline storage

| Request | Start here | Check after editing |
| --- | --- | --- |
| Change the initial buffer from 15 to 10 minutes | [`FreeTimeState.kt:34`](../feature/schedule/src/main/kotlin/vn/edu/uit/mobile/schedule/FreeTimeState.kt#L34) → [`FreeTime.kt:7`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/FreeTime.kt#L7) | The first value initializes the form. Change the second only if domain defaults should follow. Reopen the planner. A 12:00–13:00 block excludes 11:50–13:10. |
| Change the allowed buffer or minimum duration | [`FreeTime.kt:9`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/FreeTime.kt#L9) → [`FreeTimeState.kt:47`](../feature/schedule/src/main/kotlin/vn/edu/uit/mobile/schedule/FreeTimeState.kt#L47) → VI [`free_time.xml:68`](../feature/schedule/src/main/res/values-vi/free_time.xml#L68) · EN [`free_time.xml:68`](../feature/schedule/src/main/res/values/free_time.xml#L68) | MINIMUM_RANGE and BUFFER_RANGE govern valid values. Update the corresponding messages, including ft_invalid_buffer for buffer changes. Test just below, at and above the bound. |
| Raise the personal block limit from 10 to 15 | [`FreeTime.kt:15`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/FreeTime.kt#L15) → VI [`free_time.xml:62`](../feature/schedule/src/main/res/values-vi/free_time.xml#L62) · EN [`free_time.xml:62`](../feature/schedule/src/main/res/values/free_time.xml#L62) | Check add, edit at capacity, save and reopen. The editor and storage use MAX_COUNT. Check the old count in validation text. Review the 10-item assertions in FreeTimePlannerTest. |
| Change the block title length | [`FreeTime.kt:16`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/FreeTime.kt#L16) → [`PersonalBlockEditor.kt:77`](../feature/schedule/src/main/kotlin/vn/edu/uit/mobile/schedule/PersonalBlockEditor.kt#L77) → VI [`free_time.xml:63`](../feature/schedule/src/main/res/values-vi/free_time.xml#L63) · EN [`free_time.xml:63`](../feature/schedule/src/main/res/values/free_time.xml#L63) | The storage reader validates the same limit. Shortening it can invalidate older records. |
| Locate draft, save and reload | [`FreeTimePlanner.kt:131`](../feature/schedule/src/main/kotlin/vn/edu/uit/mobile/schedule/FreeTimePlanner.kt#L131) → [`FreeTimePlanner.kt:76`](../feature/schedule/src/main/kotlin/vn/edu/uit/mobile/schedule/FreeTimePlanner.kt#L76) → [`PrivateFreeTimeBlockStorage.kt:28`](../core/data/src/main/kotlin/vn/edu/uit/mobile/data/PrivateFreeTimeBlockStorage.kt#L28) | Apply changes to the draft, save, close, reopen. A failed save must be retryable. |
| Explain the overlapping-period scan | [`FreeTime.kt:59`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/FreeTime.kt#L59) → [`FreeTime.kt:68`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/FreeTime.kt#L68) | For 09:00–12:00 and 10:00–11:00 with no buffer, the cursor must remain at 12:00. |
| Change the room filter on the current branch | [`RoomScheduleEngine.kt:117`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/RoomScheduleEngine.kt#L117) | The room schedule was added after the archived v9 source. |

## Tú · Phone UI, login and reminders

| Request | Start here | Check after editing |
| --- | --- | --- |
| Rename the schedule action only | VI [`strings.xml:6`](../feature/schedule/src/main/res/values-vi/strings.xml#L6) · EN [`strings.xml:6`](../feature/schedule/src/main/res/values/strings.xml#L6) → [`ScheduleScreen.kt:212`](../feature/schedule/src/main/kotlin/vn/edu/uit/mobile/schedule/ScheduleScreen.kt#L212) | The chip uses sched_free_time. The destination heading uses a different key. |
| Rename the planner heading only | VI [`free_time.xml:4`](../feature/schedule/src/main/res/values-vi/free_time.xml#L4) · EN [`free_time.xml:4`](../feature/schedule/src/main/res/values/free_time.xml#L4) → [`FreeTimeScreen.kt:60`](../feature/schedule/src/main/kotlin/vn/edu/uit/mobile/schedule/FreeTimeScreen.kt#L60) | Verify the heading and the unchanged navigation chip separately. |
| Change an eight-hour reminder to twelve hours | [`AssignmentReminders.kt:6`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/AssignmentReminders.kt#L6) → [`AssignmentReminders.kt:11`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/AssignmentReminders.kt#L11) → [`AssignmentReminderWorker.kt:86`](../core/data/src/main/kotlin/vn/edu/uit/mobile/data/AssignmentReminderWorker.kt#L86) | Change intervalSeconds to 12 * 3600L. Leave the 15-minute worker request alone. Reject at 11:59:59, allow at 12:00:00 if otherwise eligible. Review AssignmentReminderPolicyTest, AssignmentReminderDeliveryTest and AssignmentReminderNotificationTest. |
| Change a seven-day window | [`AssignmentReminders.kt:6`](../core/domain/src/main/kotlin/vn/edu/uit/mobile/domain/AssignmentReminders.kt#L6) → [`DashboardScreen.kt:73`](../feature/dashboard/src/main/kotlin/vn/edu/uit/mobile/dashboard/DashboardScreen.kt#L73) → [`WorkspaceScreen.kt:157`](../app/src/main/kotlin/vn/edu/uit/mobile/WorkspaceScreen.kt#L157) | Choose the reminder policy, Today list, or badge according to the request. The Today list can include overdue assignments. The badge starts at the current time. |
| Trace login and renewal | [`AccountsViewModel.kt:46`](../feature/auth/src/main/kotlin/vn/edu/uit/mobile/authui/AccountsViewModel.kt#L46) → [`AccountsViewModel.kt:57`](../feature/auth/src/main/kotlin/vn/edu/uit/mobile/authui/AccountsViewModel.kt#L57) | One refresh after a successful save, zero on failed save. Renewing an unchanged account ID must still refresh. |
| Trace a widget tap | [`MainActivity.kt:52`](../app/src/main/kotlin/vn/edu/uit/mobile/MainActivity.kt#L52) → [`MainActivity.kt:59`](../app/src/main/kotlin/vn/edu/uit/mobile/MainActivity.kt#L59) → [`WorkspaceScreen.kt:112`](../app/src/main/kotlin/vn/edu/uit/mobile/WorkspaceScreen.kt#L112) | Try both cold and warm launches. Do not replace the launcher intent on a warm delivery. |
| Change the panel corner cuts | [`TechnicalShapes.kt:19`](../core/designsystem/src/main/kotlin/vn/edu/uit/mobile/designsystem/TechnicalShapes.kt#L19) | Panel is shared across screens. Use a local shape for a one-screen request. Check narrow screens and large text. |

## Focused checks

Run just the matching command from the repository root. For a copy-only edit, inspect the diff and the affected screen.

~~~sh
./gradlew :core:domain:test --tests '*AssignmentReminderPolicyTest'
./gradlew :app:testDebugUnitTest --tests '*FreeTimePlannerTest'
./gradlew :app:testDebugUnitTest --tests '*AssistantDesignTest'
./gradlew :feature:auth:testDebugUnitTest --tests '*AccountsViewModelTest'
~~~
