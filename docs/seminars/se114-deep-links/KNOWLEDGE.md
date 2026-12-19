# Deep Links and Android App Links

SE114 seminar notes on how Android delivers a URL and how an app turns that URL into a screen. A timetable example follows the same idea from a launcher widget to a shareable HTTPS address. See the [seminar materials](README.md), [device demo](DEMO.md) and [source credits](SOURCES.md).

## A link names the content

The launcher icon starts an app. A deep link starts a flow at a particular destination, such as a video, a product or the schedule for a date. Take `https://trungdangtapcode.github.io/se114/schedule/?date=2026-11-25`. The scheme is `https`, the host is `trungdangtapcode.github.io`, the path is `/se114/schedule/` and the query carries `date=2026-11-25`. The same URL can name the content on the web and in the app. The host and path help Android find a handler. The app's route determines what to do with the supplied date. [URI syntax](https://www.rfc-editor.org/rfc/rfc3986.html#section-3) · [Android deep links](https://developer.android.com/training/app-links/create-deeplinks)

## Why the mechanism changed

| Milestone | What it introduced or clarified |
| --- | --- |
| 1989–1990 · Web at CERN | Tim Berners-Lee proposed linking information across teams and systems. He and Robert Cailliau jointly proposed the WorldWideWeb project in 1990. A link could identify the specific document someone needed. [1989 proposal](https://www.w3.org/History/1989/proposal.html) · [1990 proposal](https://www.w3.org/Proposal.html) |
| 1994–2003 · URLs and web deep linking | RFC 1738 specified URL syntax. W3C later discussed deep linking as pointing directly into a website. [RFC 1738](https://www.rfc-editor.org/rfc/rfc1738) · [W3C finding](https://www.w3.org/2001/tag/doc/deeplinking-20030911) |
| 2008–2009 · Android Intents | `ACTION_VIEW` has existed since API level 1. The 2009 OpenTable example showed another app opening the reservation flow for a specific restaurant through a custom `RESERVE` action and URI. [ACTION_VIEW reference](https://developer.android.com/reference/android/content/Intent#ACTION_VIEW) · [OpenTable example](https://android-developers.googleblog.com/2009/11/integrating-application-with-intents.html) |
| 2013 · App Indexing in Google Search | Google experimented with opening indexed content in installed apps directly from search results. Search supplied the entry point. Android still had to resolve the request. [Google Search announcement](https://developers.google.com/search/blog/2013/10/indexing-apps-just-like-websites) |
| 2015 · Android 6 App Links | Website association gave Android evidence about which app should handle a web URL. The AOSP change authored by Fabrice Di Meglio describes reducing disambiguation dialogs. Jamal Eason announced the feature in Android M Developer Preview. [AOSP change](https://android.googlesource.com/platform/frameworks/base/+/1c1b47125da018b44240739db75f8898e064a948) · [Announcement](https://android-developers.googleblog.com/2015/05/android-m-developer-preview-tools.html) · [Android 6](https://developer.android.com/about/versions/marshmallow/android-6.0#app-linking) |
| 2021 onward · Browser policy and dynamic rules | Android 12 clarified where an ordinary web intent goes when no app is approved for the domain. On Android 15 and later devices with Google services, Dynamic App Links can refine eligible URLs with periodically refreshed website rules inside the static manifest's scope. Google announced availability in 2025. [Android 12 web intent resolution](https://developer.android.com/about/versions/12/behavior-changes-all#web-intent-resolution) · [Dynamic App Links](https://developer.android.com/blog/posts/dynamic-app-links-elevating-your-android-deep-linking) |

## Address type and delivery are separate choices

| Entry point | How Android finds a receiver | What the user can expect |
| --- | --- | --- |
| Custom URI, such as `demo://schedule/25` | An implicit intent can match a registered filter. Multiple apps can claim the same custom scheme. | The URI requires a handler. A custom scheme alone provides no browser destination. |
| Regular HTTP or HTTPS URL | Android 12+ resolves a generic web intent to an app only when the app is approved for the domain and a suitable component can handle the request. | The default browser handles the URL when no app qualifies. |
| Android App Link | Android derives a website association from Digital Asset Links and applies URL matching and user link settings when resolving the request. | An eligible request can open the corresponding app screen. The same URL still has a browser destination. |
| Widget or notification with an explicit `PendingIntent` | The creator sets the destination component in advance. The launcher or notification UI executes that prepared action when clicked. | The action can carry a URI to a known Activity. It requires no website association. |

The first three rows describe public address options. The last row illustrates a separate delivery mechanism. An `Intent` can carry an action such as `ACTION_VIEW`, URI data and a component. An explicit intent names the component. An implicit intent lets Android look for matching filters. A `PendingIntent` authorizes a future operation under its creator's identity. For a fixed widget action, set an explicit component and prefer `FLAG_IMMUTABLE`. The creator can still update extras with `FLAG_UPDATE_CURRENT` when retrieving the same pending intent. [Intents and filters](https://developer.android.com/guide/components/intents-filters) · [Android 12 rules](https://developer.android.com/about/versions/12/behavior-changes-all#web-intent-resolution) · [PendingIntent reference](https://developer.android.com/reference/android/app/PendingIntent)

## Set up the website association

At installation or re-verification, the verifier reads the app's declared host and looks for the site's public statement. At tap time, Android uses stored verification state, URL matching and user preferences. Keep these stages separate when debugging. [About App Links](https://developer.android.com/training/app-links/about) · [Verification workflow](https://developer.android.com/training/app-links/verify-applinks)

1. **Declare a matching Activity.** The following is a small manifest example for one exact route. The receiving Activity must be exported where Android needs to start it from outside the app. Substitute the host you manage. Keep custom schemes in a separate intent filter. Elements within a single filter combine, so separate filters are appropriate when different scheme, host or path combinations must remain distinct. [Manifest filters for App Links](https://developer.android.com/training/app-links/add-applinks)

   ```xml
   <intent-filter android:autoVerify="true">
       <action android:name="android.intent.action.VIEW" />
       <category android:name="android.intent.category.DEFAULT" />
       <category android:name="android.intent.category.BROWSABLE" />
       <data android:scheme="http" />
       <data android:scheme="https" />
       <data android:host="example.org" android:path="/se114/schedule/" />
   </intent-filter>
   ```

2. **Publish the declaration from the host.** Serve `https://example.org/.well-known/assetlinks.json` with HTTP 200 and `Content-Type: application/json`, directly and over HTTPS. Use the root of the exact hostname even if the content lives under a path. Include the application ID and SHA-256 signing-certificate fingerprint of the actual APK in a statement of this form. [Website association requirements](https://developer.android.com/training/app-links/configure-assetlinks#publishing-json)

   ```json
   [
     {
       "relation": ["delegate_permission/common.handle_all_urls"],
       "target": {
         "namespace": "android_app",
         "package_name": "org.example.schedule",
         "sha256_cert_fingerprints": ["REPLACE_WITH_SIGNING_CERT_SHA256"]
       }
     }
   ]
   ```

3. **Check the device and send an implicit URL.** Use `pm get-app-links --user cur <applicationId>` on Android 12 or later to read the actual state. Keep the device online. Verification is asynchronous. Send an implicit `ACTION_VIEW` with the exact canonical URL, then check the displayed app or browser and the selected content. Connect the user gesture and source app to what you demonstrate, since a browser or in-app browser can handle a navigation itself. See the exact commands in the [device demo](DEMO.md). [Verification workflow](https://developer.android.com/training/app-links/verify-applinks)

### Why the statement needs a name and a fingerprint

Digital Asset Links identifies an Android target by its application ID and signing certificate. Suppose a website authorizes application P signed with certificate B. These rows represent independent installations or distinct packages.

| Installed build | Application ID | Signer certificate fingerprint | Result against P and B |
| --- | --- | --- | --- |
| Debug build with a different signer | P | A | Only the ID matches. |
| Intended release build | P | B | Both fields match. |
| Another app signed by the same publisher | Q | B | Only the fingerprint matches. |

During installation, Android verifies the APK's digital signature. During App Links verification, the site's statement is compared with the installed app's identity. The fingerprint is SHA-256 of the DER-encoded X.509 signing certificate. It differs from the hash of the APK file and from the website's TLS certificate. The certificate and fingerprint can be shared publicly. Signing a new APK under that identity requires the corresponding private signing key. If Play App Signing distributes the APK, use the certificate Play uses to sign that build for users. During a signing-key change, account for every deployed signer the website needs to authorize. [Digital Asset Links identity and certificate fields](https://developers.google.com/digital-asset-links/reference/rpc/google.digitalassetlinks.v1#androidappasset) · [APK signature verification](https://source.android.com/docs/security/features/apksigning/v2#verification) · [Play App Signing](https://developer.android.com/studio/publish/app-signing#app-signing-google-play)

## Route safely after the Activity receives the URI

A website association helps Android choose a handler. The receiving app still checks whether the URI matches a supported route and whether the active account may read the requested content. Use an explicit set of permitted hosts and paths. Parse parameters into typed values, and give malformed or unsupported requests a predictable outcome. Avoid putting secrets or private records into a URL. A link can select the screen where an action is offered. Sensitive changes still need normal application authorization and any required confirmation. [Secure deep link handling](https://developer.android.com/privacy-and-security/risks/unsafe-use-of-deeplinks)

A new Activity normally gets its launch intent through `onCreate()`. When Android reuses an Activity instance, `onNewIntent()` receives the new request. Activity flags, launch mode and task state affect whether reuse occurs. Both entry points should call the same parser and apply the resulting destination once. If a new link opens the app and leaves the previous date selected, check the received intent, both callback paths and the router's state transition. The selected screen alone cannot tell you which callback ran. [Tasks and back stack](https://developer.android.com/guide/components/activities/tasks-and-back-stack)

## UIT Mobile case study

- **Widget route.** The rendered schedule row gives the launcher a `PendingIntent` pointing to `MainActivity` with a URI like `uit-mobile://widget/schedule?date=2026-11-25`. The app reads the route, opens Schedule and focuses the date. A widget route without a date can use today.
- **Web route.** The debug Preview built with the seminar App Link option also receives `https://trungdangtapcode.github.io/se114/schedule/?date=2026-11-25`. Its web adapter expects the configured host, the exact trailing-slash path and one valid `YYYY-MM-DD` date. A missing, duplicated or impossible date fails the web parser. A valid web request becomes the same internal schedule destination as the widget.
- **Browser fallback.** Try the [25 November page](https://trungdangtapcode.github.io/se114/schedule/?date=2026-11-25) and the [26 November page](https://trungdangtapcode.github.io/se114/schedule/?date=2026-11-26). The public page presents the date without publishing a student's timetable.

The team observed that an implicit ADB launch of the 25 November HTTPS URL opened the app on the presentation Itel phone. Typing the same URL in Chrome opened the public fallback. These actions enter different navigation paths. Chrome can retain an address-bar or in-browser navigation, while an implicit web intent asks Android to choose its target. This establishes routing behavior on that phone. A report of `verified` for the Preview still requires the phone's domain-state output. In separate checks, the hosted declaration matched the signed APK, Google's Digital Asset Links API returned `linked: true`, and Chromium rendered both requested fallback dates. [Demo steps and observations](DEMO.md) · [Chromium external navigation](https://chromium.googlesource.com/chromium/src/+/f5101995acd21bd1d1bd8447087112e09bacfcbb/components/external_intents/) · [Digital Asset Links Check API](https://developers.google.com/digital-asset-links/reference/rest/v1/assetlinks/check)

### YouTube as a comparison

The [public declaration for `www.youtube.com`](https://www.youtube.com/.well-known/assetlinks.json) includes `com.google.android.youtube`. On the checked installation, one declared 32-byte certificate fingerprint matched the package's `Signatures` entry. The device reported `www.youtube.com: system_configured`. Android defines that state as approval provided by the device configuration. The state `verified` records successful verification for the declaring app. An enabled or disabled entry under `Selection state` describes manual selection for the current user. Read it separately from the host's verification state and `Verification link handling allowed`. These observations apply to the exact host and checked installation. A different YouTube hostname or device needs its own check. [Android domain states](https://developer.android.com/training/app-links/verify-applinks#review-the-verification-results) · [AOSP domain-state output](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-15.0.0_r1/services/core/java/com/android/server/pm/verify/domain/DomainVerificationDebug.java#260)

## Test what each step establishes

| Test | Expected observation or diagnostic |
| --- | --- |
| Fetch only the host's `assetlinks.json` | Confirms what the website publishes. Check HTTP status, content type, package and certificate. |
| Read `pm get-app-links --user cur` | Shows the host status and the current user's link settings. Only the literal state `verified` confirms that verifier outcome. |
| Send an implicit HTTPS `ACTION_VIEW` | Android chooses a receiver. Read the target and the resulting screen. An ADB status alone cannot show that the requested date was selected. |
| Typing the URL into Chrome | Exercises browser navigation and displays the web content when Chrome stays in the browser. |
| Open on a device without the Preview, or turn off its supported links on the rehearsal phone | With no other approved handler, the URL reaches the browser. Restore the setting after the comparison. |
| Send the widget URI to a named Activity | Exercises the app's URI parsing and routing. The explicit component skips the HTTPS resolution question. |
| Exercise a new Activity, then send `date=2026-11-26` to the already running app | Check that the selected day changes. Use callback instrumentation if the test must establish whether the existing Activity was reused. |
| Send the exact web path with a missing, repeated or impossible date | The app's URL adapter rejects the route and should avoid applying a new date. Filter matching and application validation can produce different answers. |
| Change the host or path, or check a build signed by a different certificate | Route and website association are distinct gates. Confirm the exact URI, the installed app and its signer before changing settings or rebuilding. |

Record the Android version, app build, exact initial URL, source of the launch, domain state, user preference and visible destination. That gives enough information to distinguish an association issue, an Android or browser routing decision, and an app navigation issue. [Android test and troubleshooting guidance](https://developer.android.com/training/app-links/troubleshoot)
