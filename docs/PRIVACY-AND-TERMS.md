# Campus Study Ledger Privacy Policy

Version 1.1 · Effective 2 January 2027

[English](https://trungdangtapcode.github.io/uit-mobile/privacy/) · [Tiếng Việt](https://trungdangtapcode.github.io/uit-mobile/privacy/vi/)

Campus Study Ledger is an independent Android app for students at the University
of Information Technology, VNU-HCM (UIT). Nguyễn Trần Nhật Trung maintains it with
community contributors. UIT operates the university services.

You choose which services to connect. Your phone retrieves records directly from
UIT and keeps local copies for offline use. The project does not run a central
student database. Courses, schedules and reminders work without an external AI
provider.

## Connecting to UIT

Campus Study Ledger uses existing university accounts. It does not create a
separate Campus Study Ledger account. For Courses (Moodle) and Portal, you enter
your password on a UIT page in a temporary browser. The app saves session cookies,
account identifiers and your display name so it can reconnect. It does not capture
your SSO password.

UIT Forum uses a separate sign-in. The Forum form temporarily handles your
username, password and any verification code and sends them over HTTPS to UIT
Forum. It saves the resulting session and discards the password and code.

## Courses and academic records

To show your schedule, progress and account services, the app retrieves and caches
records from the UIT services you link. These can include your name, student
number, date of birth, faculty, program, courses, rooms, exam dates, course
materials, grades, credits, tuition, procedures and graduation status.

Background updates can check changes, deadlines and submission status, including
individual extensions. If you enable notifications or add a home-screen widget,
people with a view of your screen may see course or assignment details. You can
disable notifications in Android settings and remove widgets from your home
screen.

## Detailed student profile

When you open your profile, Portal can return contact and family information,
health and insurance records, bank details, awards, a portrait and document scans.
The detailed viewer uses these records in memory for display and clears its
working copy when you close the profile. The basic student and academic records
described above can remain in the local cache.

## Messages, submissions and Forum

When you submit coursework, send a message, publish or edit a post, react, save a
Forum bookmark or vote, the app sends the relevant files, text or selection and
your session to the selected service. That service determines who can see the
result and how long it stays available.

Signed-in Forum content is held in memory. One encrypted local draft per Forum
account can survive disconnection. Use Discard to remove it. Public Forum pages,
saved topics and reading positions use a separate device cache. Use Clear Forum
data to remove those local copies.

## Public sources and network activity

The app can refresh enabled public announcement feeds in the background, including
Portal by default. Public searches, opened pages and images can send search terms
or topic identifiers to the relevant UIT site. Study Assistant uses predefined
phrases for public discovery. Announcements you save and your read status stay on
this device until cleared or replaced.

Services you contact can receive your IP address, request time and technical
details needed to answer the request. External links open with the app or browser
you choose. The project does not sell personal data, display ads or include
third-party advertising or analytics SDKs.

If you open the online policy, GitHub Pages logs your IP address for security. The
policy bundled with the app can be read offline.

## Private questions and public chats

My UIT data reads only the categories you allow for the selected account. It
calculates answers on your phone. Refreshing an answer can contact UIT. Questions,
results and grade estimates stay in memory. Revoking access clears the
conversation. Clearing the chat leaves the underlying academic cache intact.

When you refresh upcoming deadlines, the app considers earlier deadlines from the
last 30 days and checks submission details for up to eight assignments to find
extensions. It can cache the extended date and check time. It checks permission to
submit again on a new request.

Public-source chat history is encrypted on this device and shared across sign-ins.
Other people who use this installation may see those conversations. Delete
individual turns or clear the workspace to remove it. Automatic routing can miss
personal wording. Use My UIT data for private questions. Keep credentials and
student records out of public chats.

## UMA and optional AI services

UMA uses a separate UIT single sign-on session and may answer from university
records you are allowed to see. When you ask UMA, the app sends the question,
selected source settings and up to three previous exchanges to UIT. The app keeps
its local conversation in memory. UIT may retain its own logs.

External AI starts disconnected. If you connect a provider, it receives the
credentials for that connection. When you use Direct OpenAI, a connected ChatGPT
account or an HTTPS gateway, your chosen service can receive your prompt, relevant
history and selected text, such as course excerpts, code, public posts, author
labels or source links. A gateway operator can forward this content to another
model provider. The app does not attach UIT credentials to these requests.

ChatGPT authorization happens in your browser. The app keeps tokens, account
labels and registration identifiers for the connection. Keyword search within
downloaded materials runs locally. If you choose semantic search, the app sends
the passages you confirm and search queries you submit to OpenAI. It stores the
resulting document index on your phone.

External providers apply their own retention and processing rules. They may
process data outside Vietnam. Disconnecting a provider does not erase previous
requests. Signing out of ChatGPT removes local tokens and attempts remote
revocation. Registration information can remain for later sign-in.

## Local storage and security

The app uses HTTPS for remote service requests. It uses Android Keystore keys and
AES-256-GCM to encrypt saved sessions, AI credentials and selected feature stores.
Android isolates app storage from other apps. Some caches, databases and downloads
rely on that protection without additional app encryption.

Local sessions can remain until you disconnect or replace them, even after server
access expires. Saved files, reading positions, bookmarks, notes, checklists,
study plans, practice materials, maps and search indexes can remain until replaced
or deleted. The app disables Android Auto Backup. Device transfers can depend on
your phone manufacturer. Protect your phone with a screen lock.

## Manage or delete data

In account settings, remove a linked account to delete its local session, cached
records, downloads and account-specific study data. Remove each service
separately. Announcement history, public-source chats, Forum drafts and AI
connections have separate controls.

To remove all local app data for this installation, clear storage for Campus Study
Ledger in Android settings or uninstall it. Files, images, calendars and notes you
export or share can remain in another app or storage location. Delete those copies
at the destination.

Removing a local connection does not delete your UIT account, cancel a submission
or erase server records. Contact UIT for university records and the relevant
provider for its own data. To end a remote session, use that service’s account
controls.

## Your choices and policy changes

You may ask about access, correction, deletion, restrictions or withdrawal of
consent as applicable. The maintainers cannot remotely inspect or erase data held
only on your phone. Use the contact below for questions about the app.

We publish revisions with a version and effective date. Where a new use requires
your consent, we will ask before that use begins.

## Privacy contact

Contact Nguyễn Trần Nhật Trung about how Campus Study Ledger handles your
information. Describe the feature and the help you need. Do not send passwords,
verification codes, session tokens, student records or scans.

[tcuong1000@gmail.com](mailto:tcuong1000@gmail.com)

If you email us, we use your address and the information you provide to respond
and resolve the request. We keep correspondence for as long as needed to handle
the request and meet applicable legal obligations. Your email provider and Gmail
also process the message.

## Terms of Use

The [Terms of Use](TERMS-OF-USE.md) are a separate document.
