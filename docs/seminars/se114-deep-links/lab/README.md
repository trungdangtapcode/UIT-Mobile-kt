# SE114 Android Deep Links demo

This standalone native Java app has one launcher screen and one event. It shows
which Activity callback received the last Android intent. It uses no account,
Internet permission, or service from the main project.

## Install and use on a phone

For the main seminar's real schedule link, follow the [phone demo](../DEMO.md).

Copy [SE114-App-Links-Demo.apk](https://github.com/trungdangtapcode/UIT-Mobile-kt/releases/download/se114-deep-links-2026/SE114-App-Links-Demo.apk) to an Android 6.0
or newer phone. Open the file and install it using Android's package installer.
If asked, allow the source application, such as Files, to install this local
APK. Open **SE114 App Links Demo** from the launcher.

| Action | Expected screen |
| --- | --- |
| Open from the launcher | **Choose a link to open**, with **onCreate()** on a fresh launch |
| Tap **Open event link · 114** | **Event #114 · Deep Links seminar** |
| Tap **Return to demo home**, then **Open unknown link · 999** | **Event not available** |

The home buttons send an implicit `ACTION_VIEW` request to Android. They do not
specify a package or component. They are useful when the phone has no attached
computer. A resolver prompt is possible if another installed app claims the
same custom scheme. With this activity still on top, the `singleTop` manifest
setting permits Android to deliver the next intent through `onNewIntent()`.
The label shows which callback actually ran.

## Observe Android's resolver with ADB

Connect the phone or a disposable Android emulator and authorize debugging.
To use a locally built APK, build it as described below before running these commands from the demo directory:

```sh
adb devices
adb install -r build/SE114-App-Links-Demo.apk

# Cold delivery. The event screen should show onCreate().
adb shell am force-stop vn.edu.uit.se114.applinksdemo
adb shell am start -W -a android.intent.action.VIEW \
  -c android.intent.category.BROWSABLE -d 'se114demo://event/114'

# Repeat while the event activity remains on top. Check the on-screen callback.
adb shell am start -W -a android.intent.action.VIEW \
  -c android.intent.category.BROWSABLE -d 'se114demo://event/114'

# The filter matches this path, then the app rejects the unknown event.
adb shell am start -W -a android.intent.action.VIEW \
  -c android.intent.category.BROWSABLE -d 'se114demo://event/999'
```

The VIEW commands leave the target package unspecified. A package or
component would constrain resolution and would show a different experiment.
If a chooser appears, report it before selecting the demo app.

## Follow the Intent through the code

The [seminar release](https://github.com/trungdangtapcode/UIT-Mobile-kt/releases/tag/se114-deep-links-2026) includes the source archive.

- [AndroidManifest.xml](AndroidManifest.xml) declares the default and browsable
  VIEW filter for `se114demo://event/` and the `singleTop` activity.
- [MainActivity.java](src/vn/edu/uit/se114/applinksdemo/MainActivity.java) receives
  the launch intent in `onCreate()` and the later intent in `onNewIntent()`.
  Both callbacks use `handleIntent()` and show which path ran.
- [LinkRouter.java](src/vn/edu/uit/se114/applinksdemo/LinkRouter.java) validates
  action, scheme, host and exact event path. The Android filter supplies an
  eligible activity. The app separately decides which event to display.
- [LinkRouterTest.java](test/LinkRouterTest.java) runs 19 cases against that
  production resolver, including the launcher route, events 114 and 999,
  bad hosts or URI fields, and the optional web variant.

## Build locally

Required: a JDK, Python 3, Android SDK Platform 35, and Android SDK Build-Tools
35.0.0. Set the paths for your JDK and Android SDK:

```sh
DEMO_JDK=/path/to/jdk DEMO_ANDROID_SDK=/path/to/android-sdk ./build.sh
```

The build creates the launcher and intent filter
metadata with `aapt2`, compiles Java, runs the JVM router tests,
packages with `d8`, aligns using `zipalign`, and signs with `apksigner`.
It generates a throwaway local key under `build/demo-signing.p12`. Keep the
same key for updates to your local install. The release APK and a local
build normally have different signers, so choose one install when rehearsing.
The source archive excludes the signing key.

The recorded build checks are the 19 JVM route cases, APK signature
verification, ZIP alignment and packaging of the public intent filter.
The build writes the certificate, packaged manifest and checksum under `build/`. The physical-phone observation in the [phone demo](../DEMO.md) concerns the UIT Mobile Preview.

## Optional verified HTTPS App Link

The default APK demonstrates a custom scheme and needs no web host. The
optional variant additionally declares a separate `android:autoVerify`
filter for an exact host and the path `/events/114`. Supply a DNS host
you control, without scheme, port or path:

```sh
APP_LINK_HOST=demo.example.org ./build.sh
```

`demo.example.org` is a placeholder. Replace it with the real demo host
before trying verification. The variant produces:

- `build/https/SE114-App-Links-Demo-HTTPS.apk`
- `build/https/website/.well-known/assetlinks.json`, generated from the actual
  APK certificate and package
- `build/https/website/event-114.html`, a browser destination for the same event

Serve the generated JSON from the **exact** HTTPS host at
`/.well-known/assetlinks.json`, with status 200, content type
`application/json` and no redirect. Serve the HTML at `/events/114`.
The filter declares both HTTP and HTTPS as Android documents. Use HTTPS for
the seminar link and statement. The demo only renders a local event screen
and makes no cleartext network request.

After installing the optional APK, allow time for Android to verify the host.
On Android 12 or newer, inspect the per-user status:

```sh
adb shell pm get-app-links --user cur vn.edu.uit.se114.applinksdemo
```

Then compare the same `https://<host>/events/114` URL with link handling
allowed and disallowed. When a regular web intent goes to the browser, it
should show the same event page. A placeholder-host build validates the
config and certificate JSON only. The project publishes no files and makes
no claim that a phone has verified the host.

[Verify App Links](https://developer.android.com/training/app-links/verify-applinks)
· [Configure website associations](https://developer.android.com/training/app-links/configure-assetlinks)
· [Android Activity launch modes](https://developer.android.com/guide/components/activities/tasks-and-back-stack)
