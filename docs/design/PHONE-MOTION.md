# Phone motion and verification

## Interaction rules

A change in selection should make the destination easier to find. Each screen
keeps one active set of actions and semantics during the transition. The
[shared motion helpers](../../core/designsystem/src/main/kotlin/vn/edu/uit/mobile/designsystem/WorkspaceMotion.kt)
move the incoming content in the drawing layer. Fetching data and navigating
remain independent of animation completion.

| Interaction | What changes | What stays stable |
| --- | --- | --- |
| Schedule | A 160 ms cut-corner date indicator. Adjacent days and weeks enter from the travel direction with up to 12 dp of motion over 180 ms. | Header, controls and selected semantics. A rapid tap replaces the in-flight target. Today preserves filters and jumps directly. A widget starts at its requested date in the day view. |
| Bottom navigation and tabs | A short selection line moves to the active destination over 180 ms. | Hit targets and labels stay in place. |
| Forum | A topic enters forward and the list returns in the opposite direction. | The list keeps its scroll position, filters and search text. The visible origin row regains Compose focus. A new page or image in the same topic does not start another entrance. |
| Reminders | A single 650 ms fading line draws attention to the requested filter. | The list starts at the selected filter and the notification has one destination. |
| UIT Assistant and UMA | A short vertical entrance marks a new message or completed answer. | Existing history and the composer stay usable. Streaming tokens do not restart a whole-message entrance. |

The system animation duration scale applies to Compose transitions. A zero
scale keeps explicit selected states. No action, visibility decision, retry or
network call depends on elapsed animation time. Directional movement mirrors
in right-to-left layouts. The shape retains the large physical bottom-right cut.

## Review record, 2026-12-27 UTC

The comparison used native Compose on Robolectric API 35 and the test clock.
The pre-change and updated renderings used the same source inputs. Each video
pairs the earlier build on the left with the revised build on the right.
The 60 fps export includes short holds so the changes can be inspected.
The export rate says nothing about rendering speed on a phone.

- Reviewed 360 × 800, 390 × 844 and 412 × 915 dp in portrait and a 360 dp
  schedule at 1.3× font scale. Schedule data came from the app's layout tests.
- The Forum segment uses [the public latest list](https://forum.uit.edu.vn/latest.json?page=0)
  captured at 10:46 UTC and [topic 165458](https://forum.uit.edu.vn/t/165458.json)
  at 10:48 UTC. The guest transport, parser, Compose screen and remaining gaps
  are described in the [Forum review](../research/UIT-FORUM-PARITY.md).
- Reviewed consecutive moves, an interrupted date change, a jump to an empty
  day, a topic entrance and Back before the entrance finishes. The interrupted
  Forum test verifies the same row position, keyboard focus and a single load.
- At zero duration scale the settled date and topic frames remained stable.
  A physical TalkBack review and timing on a representative student phone are
  still required. The software emulator has no hardware acceleration and is
  unsuitable for measuring the target phone's rendering time.

Run the deterministic navigation checks locally.

```sh
./gradlew :app:testDebugUnitTest \
  --tests '*WorkspaceDesignTest.rapidCalendarNavigationKeepsOnlyTheLatestDayInSemantics' \
  --tests '*WorkspaceDesignTest.widgetScheduleFocusResetsAStoredModeAndFilter' \
  --tests '*ForumDesignTest.returningDuringTopicMotionRestoresTheOriginalRowWithoutReopening' \
  --tests '*WidgetNavigationTest'
```

## Measuring a physical phone

Record the device model, Android version, build commit, refresh rate, motion
scale, font scale and whether the list was already loaded. Use the same device
and settings for both builds. Avoid capturing private account or chat content.
Do not run screen recording or mirroring while collecting performance data.

1. Open Schedule in the installed build. Warm up the screen with two adjacent
   taps. Reset the app's graphics counters. For the preview package on a single
   USB device, use the following command in the portable ADB directory.

   ```bat
   adb.exe -d shell dumpsys gfxinfo vn.edu.uit.mobile.preview reset
   ```

2. Change the selected day several times, including a quick reversal. Collect
   the recent frames immediately after the interaction. On Windows the command
   below uses Command Prompt and the Python launcher. Run it from the checkout
   with ADB on PATH, or point to the script with its absolute path.

   ```bat
   adb.exe -d shell dumpsys gfxinfo vn.edu.uit.mobile.preview framestats | py -3 scripts\summarize-phone-frames.py
   ```

   A Linux checkout with a connected Android phone can use the same script.

   ```sh
   adb -d shell dumpsys gfxinfo vn.edu.uit.mobile.preview framestats | python3 scripts/summarize-phone-frames.py
   ```

3. Repeat three times per build. Repeat independently for entering an already
   loaded public Forum topic and going back. Test scale zero separately for
   readability, focus and navigation. Include the frame count with each result.
   The regular app uses package `vn.edu.uit.mobile`.

The [summary script](../../scripts/summarize-phone-frames.py) reads the header
names reported by [Android gfxinfo](https://developer.android.com/tools/dumpsys#graphics).
It prints only aggregate counts and nearest-rank p50, p95 and maximum times
from intended vsync to frame completion. It excludes flagged and incomplete
samples. The deadline comparison uses the frame's own deadline when present.
A missing deadline count remains unknown. Frame completion is different from
screen presentation time. Use [Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-metrics)
for controlled regression measurements across devices.

### Software emulator diagnostic

On 2026-12-29 UTC, an account-free Android 13 Google APIs x86_64 emulator
running Preview 0.1.13 under CPU emulation showed a
[System UI timeout](../research/evidence/android-13-software-emulator-anr.png).
Five rapid schedule moves passed selection assertions, but the screenshot API
returned no bitmap. The public Forum list did not load within 90 seconds.
Four measured frames on this host do not establish phone performance.
This attempt did not verify TalkBack or the zero-scale path on a device.
