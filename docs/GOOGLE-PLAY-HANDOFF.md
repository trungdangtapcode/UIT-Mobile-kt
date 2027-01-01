# Google Play release handoff

This guide covers the first public Android release of UIT Mobile. The initial
audit took place on 2026-12-10. See the [current release checklist](#current-release-checklist)
for the handoff as of 2026-12-30.
Start release work on a dedicated branch from an agreed commit and record that
commit in the release notes. Build on the Linux VPS and use Play Console in a
browser for the upload.

## Initial audit findings

| Area | Verified in the audit | Open work |
| --- | --- | --- |
| Android SDK | The inspected `main` commit (`db16591`) and the local branch both declared `compileSdk = 35` and `targetSdk = 35`. AGP is `8.9.2`. | Play requires API 36 for new phone app submissions. Migrate and test the release variant. |
| Package and version | Production defaults to `vn.edu.uit.mobile`, version `0.1.6`, code `7`. A Gradle property switches to `vn.edu.uit.mobile.preview` for side-loading. | Confirm the permanent application ID and next version code with the owner before the first upload. |
| Signing and binary | The audit found debug APKs and the seminar preview APK. The inspected build has no release signing configuration and no Play-ready bundle was found. Native libraries in both examined APKs had 16 KB ELF load-segment alignment. The debug APK passed the 16 KB ZIP alignment check. | Build a signed release AAB and recheck its packaging and device APKs. |
| Identity and access | The launcher uses the official UIT emblem. Student features use existing UIT accounts. | Confirm permission for branding and service integration. Give Play reviewers a repeatable route through restricted features. |
| App content | The initial audit predates the public policy. See [the published policy](#4-complete-privacy-and-store-declarations). The code contains optional AI, Forum and health/insurance features. | Freeze the Play variant's scope, audit its data flows and complete declarations for that exact artifact. |
| Play Console | The owner reports having a developer account. | The owner must confirm account type, verification, app entry, signing state and Production access. |

Sources: [App build configuration](../app/build.gradle.kts) ·
[Manifest](../app/src/main/AndroidManifest.xml) ·
[Play target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878) ·
[AGP/API compatibility](https://developer.android.com/build/releases/about-agp#api-level-support).

## Branding update for Play review

Use **Campus Study Ledger** for English and **Sổ Lịch Sinh Viên** for Vietnamese.
The Play listing, Android launcher, widgets, and in-app marks use the independent
study-ledger artwork. References to the university identify the services the app
opens. The UIT Mobile name in the course handoff refers to the earlier version.

For version 0.1.9, confirm code 10 is unused before uploading. Use the upload
certificate registered for the existing `vn.edu.uit.mobile` package.
Publish the matching privacy text at the existing policy URLs, refresh the
listing graphics in each locale, and submit the revised release for review.

## 1. Confirm the release scope and account status

- The owner checks Play Console **Home** for pending identity, contact or Android
  device verification and confirms whether the developer account is **Personal**
  or **Organization**. If an app entry already exists, confirm its application ID,
  highest uploaded version code, signing configuration and available tracks.
  A new personal account may need verification through the Play Console mobile app
  using a physical Android device.
- For a personal account created after 2023-11-13, plan for at least **12 opted-in
  closed testers continuously for 14 days** before applying for Production access.
  Confirm the requirement on the app Dashboard. Keep real test feedback and record
  fixes. Internal testing does not count toward that closed-testing requirement.
- Proposed first Play release: **Today, timetable, course access, deadlines and
  reminders, widgets, and official announcements**. Defer native Forum, generative
  AI and health/insurance views unless their checks in section 5 are ready. This is
  a proposal for the Play build. Confirm it with the owner before changing feature
  availability. Keep a list of enabled screens, connectors and entry points.
- Confirm which UIT services the build may access and under what conditions.
  Decide whether UIT branding is authorized for public distribution. Keep written
  permission covering the name, logo and relevant in-app/store assets if it exists.
  Otherwise prepare an independent name and icon, and describe UIT compatibility
  accurately. Check the launcher, onboarding, sign-in screens, policy and store
  listing for consistent attribution. A community disclaimer does not grant
  permission to use an official logo.

**Acceptance:** The owner records the account/track status, application ID,
branding decision and included features. Any missing school permission or review
access is assigned an owner before release changes begin.

Sources: [Create an app](https://support.google.com/googleplay/android-developer/answer/9859152) ·
[Personal account testing requirements](https://support.google.com/googleplay/android-developer/answer/14151465) ·
[Device verification](https://support.google.com/googleplay/android-developer/answer/14316361) ·
[Impersonation](https://support.google.com/googleplay/android-developer/answer/9888374) ·
[Intellectual property](https://support.google.com/googleplay/android-developer/answer/9888072).

## 2. Produce and verify the release artifact

1. Install SDK Platform 36 on the VPS. Verify `compileSdk` and `targetSdk` in
   [the app module](../app/build.gradle.kts) and the shared compile SDK in
   [the Android library convention](../build-logic/src/main/kotlin/uit.android.library.gradle.kts).
   AGP 8.9.2 meets the published minimum for API 36. Keep `minSdk = 26` unless
   testing identifies a reason to change it.
2. Apply the confirmed ID and version code. Use a code higher than any code
   previously uploaded for the app. If the owner changes the application ID,
   check the FileProvider authority, widget behavior and any retained OAuth
   redirect registrations before signing. Test a fresh install and, if the same ID
   was distributed before, the real upgrade path with compatible signing.
3. Configure Play App Signing in Console. The release engineer signs the AAB
   using the designated **upload key**. Keep key material, passwords, local SDK
   configuration and generated binaries out of Git. Use the Play **app signing
   certificate** for any integration that checks the certificate of an installed
   Play APK. Build without `-PpreviewInstall=true`.
4. Validate on the VPS before pushing. Use the repository's
   [CI policy](CI.md) and [commit contract](COMMIT-CONTRACT.md). Run the Android
   release build, lint and focused tests. Check the AAB with `bundletool validate`
   and inspect its base manifest for package, version, target API and permissions.
   For the device APK, check `zipalign -c -P 16 -v 4` and verify native ELF load
   segments have at least 16 KB alignment on supported 64-bit ABIs. Smoke-test on
   an Android 16 device and a supported older version. Include a 16 KB Android
   environment in the release test evidence.

Example commands after release signing and SDK 36 are configured:

```sh
./gradlew :app:lintRelease :app:testReleaseUnitTest :app:bundleRelease
bundletool validate --bundle=app/build/outputs/bundle/release/app-release.aab
sha256sum app/build/outputs/bundle/release/app-release.aab
```

**Acceptance:** Record commit, app ID, version code, AAB SHA-256, target API,
signature verification, 16 KB results and device test details in the release
handoff. A release bundle and a successful Play-track install are separate
checkpoints. Verify the Play-delivered build during Internal testing, including
launch, sign-in, disconnect/reconnect, timetable, deadline reminders and widgets.

Sources: [Android 16 behavior changes](https://developer.android.com/about/versions/16/behavior-changes-16) ·
[App signing](https://developer.android.com/studio/publish/app-signing) ·
[Bundletool](https://developer.android.com/tools/bundletool) ·
[16 KB compatibility](https://developer.android.com/guide/practices/page-sizes).

## 3. Prepare reviewer access

The app connects directly to UIT. The preferred review identity is a
UIT-approved test student with representative, non-personal records in a
test course and Portal. Ask UIT to limit that identity to test data and
isolate submissions, posts, messages and other writes from live users. If a
service has separate authentication, arrange access with that service as
well. A Moodle login alone does not establish access to Portal, Forum or UMA.

If UIT cannot supply a test identity, a possible alternative is an explicit
offline demo available from the normal signed-out screen. A client-only
implementation can use a separate local repository with clearly marked
sample records and no university or provider credentials. Keep it isolated
from real sessions, sync, notifications, posting and AI calls. Do not build
a hidden credential, a special reviewer login or a way around UIT SSO. This
alternative has not been implemented. Confirm the review path covers the
submitted features and arrange separate access for any live integrations
that still need review.
- Write **App access** instructions in English with an exact path from first
  launch to each restricted feature. Access must be reusable and work from the
  reviewer's location. Test the instructions on a clean install. Cover any
  provider access needed by features included in the submitted build.
- Keep reviewer credentials in the designated Play Console fields. Use a dedicated
  account or demo data for reviews and screenshots. A student's own UIT account,
  academic records, API keys and OAuth tokens must stay out of the release bundle,
  public listing and Git.

**Acceptance:** A tester following the exact Play Console instructions reaches
each restricted feature from a clean install without the maintainer present.
Document provider access that is still pending before requesting review.

Source: [Google Play reviewer access requirements](https://support.google.com/googleplay/android-developer/answer/15748846).

## 4. Complete privacy and store declarations

Use [the public Privacy Policy](https://trungdangtapcode.github.io/uit-mobile/privacy/)
in Play Console. A [Vietnamese translation](https://trungdangtapcode.github.io/uit-mobile/privacy/vi/)
is also available. Both pages work without sign-in, scripts or third-party
resources. GitHub Pages [logs the visitor's IP address for security](https://docs.github.com/en/pages/getting-started-with-github-pages/what-is-github-pages#data-collection).
The Android reader works offline in **Profile → Privacy policy** when signed
out and in **Profile → Settings → Privacy policy** after linking an account.

The [English](../feature/auth/src/main/res/values/privacy.xml) and
[Vietnamese](../feature/auth/src/main/res/values-vi/privacy.xml) Android
resources supply the policy text. When data handling changes, update both
translations, version and effective date. Run the following locally.

```sh
python3 scripts/render-privacy-policy.py
python3 scripts/render-privacy-policy.py --check
./gradlew :app:testDebugUnitTest --tests '*PrivacyPolicyDesignTest' --tests '*WidgetNavigationTest.privacy*'
```

Review the [generated Markdown](PRIVACY-AND-TERMS.md). Deploy only
`uit-mobile/privacy/index.html` and `uit-mobile/privacy/vi/index.html`
from `build/play-site/` at the same paths in the existing
[Pages repository](https://github.com/trungdangtapcode/trungdangtapcode.github.io). Check both
deployed URLs without cookies and verify the contact link before submitting.
The release app must contain the corresponding policy version. Reading a
notice does not grant consent or accept the [proposed terms](TERMS-OF-USE.md).
For processing that requires consent, disclose the specific purpose, data
and recipients before processing and provide a real choice to decline.
Review applicable obligations under [Vietnam's personal data protection law](https://vanban.chinhphu.vn/?docid=214590&pageid=27160)
and [implementing decree](https://vanban.chinhphu.vn/?docid=216387&pageid=27160).

- Check whether the submitted build allows creating a new account and apply
  Play's account deletion requirements if it does. Removing linked services
  deletes local account data and leaves the university account intact.
- Create a data inventory from the release build. For every flow, record the
  data type, purpose, destination, whether it leaves the device, whether it is
  optional and how long it is retained. Check UIT SSO, Moodle, Portal, reminders,
  cached downloads, WebViews and SDKs. If enabled, include Forum, UMA, prompts and
  selected course context sent to OpenAI or a configured gateway. Use Play's
  definitions and exceptions when mapping those flows to Data safety answers.
  A client-side architecture still sends requests to third-party services.
- Complete **App access**, **Data safety**, **Health apps**, **Ads**, **Content
  rating** and **Target audience and content** in Console, plus applicable
  declarations shown for the app. Prepare the developer contact, app title,
  descriptions, independent or authorized icon, feature graphic and phone
  screenshots. Inspect all images for student IDs, contact information, private
  course content and credentials before upload.

**Acceptance:** A reviewer can open the policy from the listing and the app.
The policy, Data safety form and screenshots match the exact submitted feature set.
The owner reviews declarations before submission.

Sources: [Prepare an app for review](https://support.google.com/googleplay/android-developer/answer/9859455) ·
[User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311) ·
[Data safety definitions](https://support.google.com/googleplay/android-developer/answer/10787469) ·
[Account deletion requirements](https://support.google.com/googleplay/android-developer/answer/13327111).

## 5. Extra checks for features included on Play

| Feature | Work and acceptance evidence |
| --- | --- |
| Forum and messaging | Map the actual user-generated content surfaces, including publicly readable content and direct messages. Verify in-app reporting for content and users, blocking where applicable, terms before publishing, and who receives and acts on reports. Exercise the moderation path in an authorized test environment. [Forum behavior](FORUM-ACCOUNTS.md) · [Play UGC policy](https://support.google.com/googleplay/android-developer/answer/18265346) |
| Generative AI, including retained provider modes and UMA | Map which screens generate content, implement applicable restricted-content safeguards and in-app reporting, and confirm reports reach a responsible maintainer. Exercise each enabled mode and disclose the data it sends. [Assistant architecture](UIT-ASSISTANT.md) · [UMA integration](UMA.md) · [Play AI content policy](https://support.google.com/googleplay/android-developer/answer/18265346) |
| Health and insurance in the student profile | Review the actual health/insurance fields and scanned documents exposed in the build. Complete the Health apps declaration according to that access, update the privacy policy and verify storage, sharing and deletion behavior. Complete the declaration even if the submitted build has no health features. [Student profile](STUDENT-PROFILE.md) · [Play Health apps declaration](https://support.google.com/googleplay/android-developer/answer/14738291) |
| Deferred features | Enumerate and verify every entry point in the Play variant, including navigation, search, notifications, widgets and deep links. Check that the deferred feature cannot run or send data through another entry point. Keep feature availability and release claims consistent. |

## 6. Release sequence and handback

1. Upload the validated AAB to **Internal testing**. Install from Google Play,
   record the real-device smoke results and verify the submitted signing identity
   and version. Fix findings before promoting the artifact.
2. If required, publish a **Closed testing** release and invite real testers.
   Collect feedback, maintain the required opt-in period and apply for Production
   access from the Dashboard after the Console confirms eligibility.
3. The owner confirms the artifact, countries, store listing, declarations and
   Production access before submitting for review. After approval, verify the
   public listing and installation in a target country.
4. Hand back the artifact checksum, release commit, Console track/status,
   verification results, approved feature list, public policy URL, reviewer-access
   confirmation and outstanding follow-up work. Keep credentials and private
   tester information out of the handback notes.

Sources: [Set up testing tracks](https://support.google.com/googleplay/android-developer/answer/9845334) ·
[Prepare and roll out a release](https://support.google.com/googleplay/android-developer/answer/9859348).

## Current release checklist

### Verified

- [x] PR #106 merged, including the in-app privacy reader from #107.
- [x] The owner installed version 8 (0.1.7) through the internal track and confirmed the student profile fix. The package is `vn.edu.uit.mobile` and the target is API 36.
- [x] [Privacy Policy](https://trungdangtapcode.github.io/uit-mobile/privacy/) is live and readable without sign-in. The app bundles both translations for offline reading.

### Internal testing

- [x] The developer account, app entry, signing key and internal tester list were used for versions 7 and 8.
- [x] Version 8 replaced version 7 on the internal track. The owner reported submitting the app for review.
- [x] Version 9 (0.1.8) is a **local candidate**. See the [verified artifacts](SE114.md#candidate-verification-on-december-30-2026-jst) for the signing checks, hashes, and separate preview package.
- [ ] Confirm that 9 is still higher than all uploaded version codes. Verify the local checksum and upload only the signed AAB.
- [ ] On a Play-installed device, confirm the upgrade from v8 with retained accounts. Check sync, timetable, reminders, widgets, the privacy reader and a test-account removal.

### Before public release

- [ ] Confirm permission to use the UIT name and emblem or update the branding. Prepare the store listing, screenshots and support contact.
- [ ] Enter the public Privacy Policy URL and complete Data safety, Health apps, Ads, Content rating and Target audience declarations for the submitted build. Check the applicable requirements for any enabled Forum and generative AI features.
- [ ] Complete **App access** with English instructions and reusable reviewer access to restricted features. Use a UIT-approved test account with sample records. If using an offline demo, verify coverage and arrange access for any live integrations that reviewers still need to exercise.
- [ ] If the personal developer account was created after 13 November 2023, run Closed testing with at least 12 continuously opted-in testers for at least 14 days, then apply for Production access.
- [ ] Submit the verified build for review. After approval, confirm the store listing and installation from Google Play.
