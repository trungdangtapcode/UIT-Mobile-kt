# Evidence for UIT Mobile 0.1.8 (9)

Tests were run on the Linux host on 2026-12-30 JST. No production publishing or university mutation was performed for the candidate.

- The Gradle verification ran check, :app:bundleRelease, :app:lintRelease and :app:assembleDebugAndroidTest. A Kotlin formatting failure in the first pass was fixed. The final incremental run succeeded. Packaged instrumentation tests were not run on a physical phone.
- tests.json counts JUnit executions, including debug and release overlap. The distinct name counts use class and test name, with a separate list of skipped opt-in classes. Both Android lint reports were empty. The Python suite had 39 passing tests. The opt-in results below are reported separately.
- Three preview link tests passed. The host declaration contained the SHA-256 of the preview signing certificate. The tests cover parsing and cold/warm delivery. On-device verification still depends on the host and user preferences.
- artifacts.json records signed package checks, the full Git revision and the Git tree. The final merge aligned the base branch formatting. The source tree is identical to the snapshot cited by the report. The demo APK preceded only formatting and documentation changes.
- The preview and AAB are different packages. The upload key was verified against the signed v8 AAB. A locally derived universal APK was used for structure and alignment checks only. An upload certificate is not the Play-installed app signing certificate.

## Phone images

Files named search-* show real anonymous public records retrieved at 17:21 UTC on 2026-12-29. The screen captures replay those exact records on Robolectric API 35 in Vietnamese. The public search used no AI provider or student account. For every query the application cited two documents with zero stale references. See [the sources and assertions](https://github.com/trungdangtapcode/UIT-Mobile-kt/blob/4e952b850541cc45bac5ea9b7b24d7cefecbf36d/docs/research/ASSISTANT-DISCOVERY-EVALUATION.md#release-candidate-check-on-2026-12-29).

| Input | Width | Search elapsed | Result |
| --- | ---: | ---: | --- |
| U01 gift | 390 dp | 3,128 ms | Expected topic and details verified |
| U03 health | 360 dp | 1,280 ms | Forum and Portal evidence verified |
| B01 bank | 412 dp, 1.3× | 2,707 ms | Two CTSV notices verified |

The free-time, portal-response and widget images are local UI tests with controlled input, including intentionally invalid input. They do not represent a university account. The earlier emulator-system-ui-anr.png is a separate Android 13 software-emulator failure on Preview 0.1.13. It gives no evidence of v9 handset timing. See [#104](https://github.com/trungdangtapcode/UIT-Mobile-kt/issues/104#issuecomment-8192586427).

## Remaining device checks

Install the Play-delivered upgrade from v8 to v9 when a tester track exists. Smoke-test real sign-in, reconnect, schedule, saved blocks after process restart, deadline permission denial, widgets and privacy controls. Use a representative phone for TalkBack and frame timing. Keep [#90](https://github.com/trungdangtapcode/UIT-Mobile-kt/issues/90) and [#104](https://github.com/trungdangtapcode/UIT-Mobile-kt/issues/104) open until their complete criteria are met.

## Course document checks

The Word documents passed structural validation. The report uses A4 with 3 cm top, 3.5 cm bottom, 3.5 cm left and 2 cm right margins. Body paragraphs use Times New Roman at 13 pt with 1.5 line spacing. Tables, source notes and captions use dedicated styles.

A test copy with an extra page and edited headings and captions was refreshed in LibreOffice Writer. The table of contents and the lists of figures and tables updated their labels and page numbers. The final PDF was checked for all 53 destinations (31 contents entries, 9 figures and 13 tables), the 26 centered printed page numbers and the absence of font substitution. The rehearsal guide retains 43 source line links. The tests did not run in Microsoft Word.

### Report illustrations

[Five-page diagram review](SE114-So-do.pdf) reproduces full PDF pages 9, 10, 11, 17 and 21 of the report. These are the use cases, runtime architecture, date selection sequence, free-time comparison and document download flow. Each is an editable Word drawing with Times New Roman labels and monochrome lines. The PDF preserves vector graphics and selectable text.

Figure 3.2 uses the Vietnamese replay of the offline planner test at 390 dp on Robolectric API 35. The localized replay passed the same add, edit, save, reopen and delete checks. The pair in Phone/free-time-editor-390-phone.png and Phone/free-time-edited-390-phone.png uses local test input. No university session was involved. The other screenshots retain their original image bytes.
