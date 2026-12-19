# Presenter notes for the 22-slide seminar

Follow one question all the way through the talk. A user taps an address from outside an app. Which handler opens, and how does that handler recover the requested content? Reuse the same calendar link whenever the audience needs to see which component makes the next decision.

| Time | Slides | Delivery |
| --- | --- | --- |
| 00:00–01:25 | 1–2 | Show a schedule URL and the result of opening it. Ask which component knows the domain and which component knows the selected day. Keep the answer for the live demo. |
| 01:25–03:10 | 3–4 | Start from the document-finding problem at CERN. Explain how a public address identifies an individual resource. Identify scheme, host, path and query on the calendar URL. |
| 03:10–05:50 | 5–7 | Move the same address into Android. Describe a VIEW Intent and show the pieces an intent filter can match. Present overlapping custom schemes and the earlier search-to-app use case. |
| 05:50–08:55 | 8–10 | Explain Android 6 verification and draw the two claims. APK declares the host. Host declares an app ID and an accepted signing certificate. Walk through why a copied package ID alone cannot satisfy certificate matching. |
| 08:55–11:30 | 11–13 | Explain browser fallback and per-user overrides. Show which checks happen during association and which happen when a link is opened. Explain what Android 15 dynamic rules can narrow within the manifest scope. |
| 11:30–13:20 | 14–15 | Show the manifest and the host-root JSON. Then compare a complete entry from the public YouTube statement with the installed package's fingerprint. Say `system_configured` when that is the device output. |
| 13:20–16:30 | 16–19 | Trace the widget tap from PendingIntent to Activity to router to Lịch học. Show the relevant few lines for launch, warm receipt, and date validation. Explain how the HTTPS route reuses the same screen destination. |
| 16:30–19:35 | 20–21 | Show the widget and explain its tap target. Tap a class row if the widget has an approved, display-safe class to show. With a signed-out widget, show its profile entry instead. Tap the public links for 25 and 26 November and use the live browser fallback for the visual comparison. Keep ADB for illustrating explicit or implicit delivery. |
| 19:35–20:00 | 22 | Answer the opening question. Android resolves the receiving app. That app checks the date and chooses the screen. Point to the implementation and reproducible demo. |

## Set up before class

- Open the PDF, the [demo page](DEMO.md), and the public YouTube statement.
- Install the signed schedule Preview, project the phone, and confirm both target dates. Keep the device's unedited `pm get-app-links` output ready to show.
- Keep the phone on an empty account cache when showing it to an audience. The dates are visible without timetable data.
- If the wireless connection is unreliable, use the explicit widget URI demo and the attributed local captures. Describe which interactions were live and which results came from test renders.

## Questions to rehearse

**Can another app choose the same URI scheme?** Yes. An intent filter can declare a custom scheme. An HTTPS App Link adds the verification between the domain and an installed app certificate.

**Does changing a build machine affect links?** It can. A new signing key can yield a different fingerprint. Match the published certificate fingerprint to the installed package, especially with Play App Signing.

**Does verification make all URL data trustworthy?** The app still validates each route and input. Permission checks belong where protected data is read or state is changed.

**Why didn't typing the link in Chrome launch the app?** Chrome initially handles addresses typed in its own UI. The live demonstration taps a hyperlink from another origin to show Android's link handling.

**How do we know the callback path?** A fresh start delivers the launch Intent through `onCreate()`. If the top Activity is reused, Android delivers an Intent through `onNewIntent()`. Check the actual callback under the chosen task and launch flags.

**Can Dynamic App Links add a whole new host overnight?** The build's manifest provides the host scope. Supported devices can use the server declaration to refine routing within that scope.

Continue with [the knowledge notes](KNOWLEDGE.md), [sources](SOURCES.md) and [the phone demo](DEMO.md).
