# SE114 phone demonstration

Open this GitHub page on the Android phone, then tap one of the links below. GitHub renders ordinary HTTPS links from `github.com` to the demo host on `github.io`. This demonstrates a real tap from a different site. Pasting the target URL into Chrome's address bar demonstrates the browser destination instead. [Chromium external navigation](https://chromium.googlesource.com/chromium/src/+/main/components/external_intents/README.md)

- [Open UIT Mobile Schedule for 25 November 2026](https://trungdangtapcode.github.io/se114/schedule/?date=2026-11-25)
- [Open UIT Mobile Schedule for 26 November 2026](https://trungdangtapcode.github.io/se114/schedule/?date=2026-11-26)

The standalone [Java lab](lab/README.md) is a separate way to study intent delivery. The two schedule links above target the Kotlin app.

## Prepare the phone

1. Download [UIT-Mobile-SE114-AppLinks.apk](https://github.com/trungdangtapcode/UIT-Mobile-kt/releases/download/se114-deep-links-2026/UIT-Mobile-SE114-AppLinks.apk). Install it as **UIT Mobile Preview**, package `vn.edu.uit.mobile.preview`. No student account is needed to show the selected day.
2. Connect the phone to the internet. In the Preview's app settings, allow **Open supported links**. Give Android time to verify the domain. The domain-state ADB commands below require Android 12 or later.
3. For projection on Windows, connect USB, authorize debugging, and run `scrcpy.exe -d --no-audio` from the extracted scrcpy folder. The following commands run in Windows Command Prompt on the computer connected to the phone.

```bat
adb.exe -d install -r "UIT-Mobile-SE114-AppLinks.apk"
adb.exe -d shell pm verify-app-links --re-verify vn.edu.uit.mobile.preview
adb.exe -d shell pm get-app-links --user cur vn.edu.uit.mobile.preview
```

Wait for the asynchronous verifier before running the last command. Look for `trungdangtapcode.github.io: verified` and `Verification link handling allowed: true`. The public JSON includes the package and the APK signer's certificate SHA-256 fingerprint. [Android verification steps](https://developer.android.com/training/app-links/verify-applinks) · [Live statement](https://trungdangtapcode.github.io/.well-known/assetlinks.json)

## Present the three observations

| Demonstration | What to show and say |
| --- | --- |
| Tap an HTTPS link in this GitHub page or a regular SMS | Android resolves the domain to the Preview. Within the app, the URI's date selects the correct schedule day. Return to this page and tap the 26 November link. |
| Paste the same HTTPS URL into the Chrome address bar | Chrome can load the fallback. It displays the date from the link and uses public demo content. |
| Tap a saved class row in the timetable widget | The widget delivers a PendingIntent to the app and reuses the schedule route. Add the widget from the launcher picker. On a signed-out phone the widget's sign-in action opens the profile. Use the public links for the date demonstration on that phone. |

When a messaging app uses an in-app browser, use this GitHub page in Chrome or the implicit command below. Preserve the trailing slash in `/se114/schedule/`.

## Compare implicit and explicit delivery

This HTTPS intent lets Android pick the destination. Use it to inspect the result if tapping an external link behaves differently.

```bat
adb.exe -d shell am start -W -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "https://trungdangtapcode.github.io/se114/schedule/?date=2026-11-25"
```

The widget walkthrough demonstrates explicit delivery. The component after `-n` is the Preview package and the app's fully qualified Activity class.

```bat
adb.exe -d shell am start -W -a android.intent.action.VIEW -n vn.edu.uit.mobile.preview/vn.edu.uit.mobile.MainActivity -f 0x34000000 -d "uit-mobile://widget/schedule?date=2026-11-25"
```

Use the explicit command a second time with `2026-11-26` while the Activity is on top. Compare the requested date on screen. This command tests delivery and routing. A physical widget tap also exercises the launcher and PendingIntent setup.

## Compare against YouTube

```bat
adb.exe -d shell pm get-app-links --user cur com.google.android.youtube
```

Find the statement for `com.google.android.youtube` in the exact host's file. The seminar phone reported `system_configured` for both `www.youtube.com` and `youtu.be`, meaning the device configuration already approved those associations. Compare `Signatures` with a complete entry under `sha256_cert_fingerprints`. Record the Preview's actual status separately. [www.youtube.com statement](https://www.youtube.com/.well-known/assetlinks.json) · [youtu.be statement](https://youtu.be/.well-known/assetlinks.json)

## Observations recorded for the seminar

| Check | Evidence |
| --- | --- |
| Website and certificate | GitHub Pages delivered the matching statement with HTTP 200, JSON content type and zero redirects. Google's Digital Asset Links check reported `linked: true`. |
| Web fallback | Chromium rendered the correct date for both public URLs. Chrome on the Itel displayed the fallback when the link was opened in its address bar. |
| Kotlin navigation | Nine local Android tests passed, including cold and warm schedule selection from the public URL with an empty account cache. |
| Physical phone | The presenter reported that the implicit HTTPS ADB command opened UIT Mobile Preview on the Itel. A pasted Preview domain-verification status was unavailable when these notes were written. |

The dated screenshots in [asset provenance](assets/demo/PROVENANCE.md) were rendered with Robolectric and empty schedule data.

## Build a Preview with your own host

From the Android project at the seminar release tag, supply a hostname you control when building the debug Preview:

```sh
./gradlew :app:assembleDebug -PpreviewInstall=true -PpreviewAppLinkHost=demo.example.org
apksigner verify --print-certs app/build/outputs/apk/debug/app-debug.apk
```

Replace the example host with yours. Put the built package and its signing-certificate SHA-256 fingerprint in the host-root `/.well-known/assetlinks.json`. Publish your web fallback at `/se114/schedule/`. The release download already matches the current public demo host. An APK signed with another key needs its own published fingerprint.
