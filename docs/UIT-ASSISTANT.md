# UIT Assistant

Updated 2026-12-27 for [#90](https://github.com/trungdangtapcode/UIT-Mobile-kt/issues/90).
The [initial proposal](research/UIT-ASSISTANT.md), [selected Forum topic flow](FORUM-AI.md)
and [evaluation record](research/ASSISTANT-DISCOVERY-EVALUATION.md) cover the
design, source boundaries and test evidence.

## Choose a source on your phone

From **Today → Ask UIT Assistant**, choose the path for your question.

| Question | Select | What happens |
| --- | --- | --- |
| Where can students collect the start-of-year gift? | Create workspace → Search public UIT sources online → Include public Forum topics | Read original public posts and supported related notices. Check the date and audience. |
| Which bank handles scholarship payments now? | Turn on online search, enable CTSV in Announcements and select CTSV | The public CTSV search gets a fixed campus phrase. Open a result to see the exact passage. |
| What is my GPA? | My UIT data → choose an account → Academic transcript | Read both reported metrics on the phone. Select a semester for detailed scores or a scenario. |
| What is due in the next 48 hours? | My UIT data → Moodle deadlines | Read the saved calendar for the selected account. Refresh explicitly to check available submission status. |

Connecting AI is optional for these flows. An online public workspace shows
verbatim passages when no provider is connected. With a provider configured,
the normal send action requests a summary. **Find excerpts without AI** runs
the public search alone and keeps the connection setting intact. This action
is also available after a failed provider turn. It requires an explicit tap.
**My UIT data** always runs locally. UMA has a separate university session
and sends questions directly to UIT.

A question recognized as personal in the ordinary composer opens the private
flow before the public workspace is written or a model is called. Detection
uses a limited set of Vietnamese and English phrases. Select **My UIT data**
explicitly for anything private, especially when phrasing is unusual. Avoid
entering credentials or student numbers in any chat.

Recognized questions that combine a score or first-person GPA reference with
scholarship rules open the private flow. The privacy check covers grade
abbreviations, score units and numbers more precise than the projection
editor accepts. General questions about scholarship policy can still use
public search. Older exchanges recognized as sensitive are hidden
in shared history and excluded from provider context. The student can
explicitly delete those exchanges. Updating the app does not silently delete
saved workspaces or withdraw anything already sent to an external provider.

## Delivered scope

Students can create, rename, reopen and delete encrypted device-local workspaces,
choose enabled official announcement sources, or attach a single notice from its
reader. Inside a workspace they can send questions, ask follow-ups, stop a request,
inspect exact source paragraphs and open the native original-announcement screen.
Successful verified responses can become explicitly reviewed, editable local
checklists. Creating a workspace or editing configuration never calls a model.

Public sources include Portal UIT, CTSV, OEP, Youth, the research office,
the Information Systems faculty and the UIT website. Each feed must be enabled
in Announcements and selected in the workspace. Enabling a feed changes the
local announcement preference. It does not grant access to private data.
Public workspaces can also attach an explicitly selected Forum post window.
Pinned URLs and topic windows stay narrow. Online search and general Forum
discovery require separate opt-ins. Course files, private messages and private
academic records are outside the model's tools.

The phone executes the tools. The optional model connection uses Direct OpenAI
or an HTTPS gateway with the matching discovery protocol.
The [ChatGPT account connection](CHATGPT-PLAN.md) additionally supports authorized
plan-backed Responses calls without entering an API key. It adapts the protocol
and namespaced local source tools while preserving source/evidence boundaries.

## Runtime decision: measured Koog compatibility

Koog is a credible Kotlin agent framework and advertises Android targets. Its
current quickstart lists Kotlin 2.2.0+, but the actual 1.3.0 artifacts resolved in
our isolated Android probe contained Kotlin 2.3 metadata. This repo uses Kotlin
2.1.20, AGP 8.9.2, minSdk 26, compileSdk 35 and Java target 17. The probe failed on
incompatible metadata in `agents-core`, `agents-tools`, `prompt-model` and other
transitive artifacts. This establishes incompatibility with the **current repo
configuration**, not that Koog cannot run on Android with a compatible toolchain.

We selected a bounded Kotlin/coroutine runtime over the existing Ktor Responses
transport. It uses the same workspace/tool contracts a later Koog adapter could
consume. We did not bypass metadata validation or upgrade Kotlin, KSP and Compose
as part of a student-facing feature. A coordinated toolchain migration is separate
work and should test all existing features before adopting Koog.

- [Recorded compiler observations](research/evidence/assistant-runtime-spike.json)
- Reproduce with `python3 scripts/research-koog-compatibility.py` after configuring
  JDK 21 and the Android SDK. The probe creates a temporary project and downloads
  public dependencies; it does not change the repository toolchain.
- [Koog overview](https://docs.koog.ai/), [quickstart](https://docs.koog.ai/quickstart/)

## Component boundaries

```mermaid
flowchart TD
    UI[Compose phone UI] --> ROUTE{Question and selected context}
    ROUTE -->|Public| VM[AssistantViewModel]
    ROUTE -->|Personal| PRIVATE[StudentChatViewModel]
    PRIVATE --> GRANT[Selected account and permitted categories]
    GRANT --> RECORD[AccountStudentContext]
    RECORD --> ROOM[Per-account Room snapshot]
    RECORD -->|Explicit refresh| READ[Origin-scoped UIT reads]
    PRIVATE --> MATH[StudentGrades on device]
    VM --> WR[AssistantRepository]
    WR --> DB[Encrypted device-local workspace store]
    WR --> LOOP[AssistantRunner: bounded tool loop]
    LOOP -->|No provider and online discovery| EXCERPT[Quoted excerpts]
    LOOP -->|Configured provider| MODEL[AssistantModel adapter]
    MODEL --> HTTP[Existing Ktor AI connection]
    HTTP --> DIRECT[Direct OpenAI Responses]
    HTTP --> GW[Optional HTTPS gateway]
    GW --> DIRECT
    LOOP --> TOOLS[Read-only evidence tools]
    TOOLS --> FORUM[Anonymous Forum context source]
    FORUM --> FP[Existing Forum parser / anonymous transport]
    TOOLS --> AR[AnnouncementRepository]
    AR --> CACHE[Public announcement cache]
    AR --> UIT[Verified public UIT adapters]
```

| Layer | Responsibilities |
| --- | --- |
| `core:domain/Assistant.kt` | Workspace, scope, turn, evidence, references, local checklist and limits; no provider JSON or Android dependency |
| `core:data/AssistantRepository.kt` | Durable lifecycle, interrupted-turn recovery, serialized requests, mutation fences and local deletion |
| `core:data/AssistantRunner.kt` | Multi-turn context, model/tool loop, call/time/context budgets and one evidence-repair opportunity |
| `core:data/AssistantEvidenceTools.kt` | Scope enforcement, local search and text extraction from allowed notices; no generic account or HTTP tool |
| `core:data/AssistantDiscovery.kt` | Bounded anonymous searches, per-turn handles and related public reads |
| `core:domain/CampusSearch.kt` | Vietnamese normalization, campus vocabulary and transient BM25 ranking |
| `core:data/AccountStudentContext.kt` | Selected service leases, section age, focused reads and minimal record types |
| `core:domain/StudentGrades.kt` | Reported fields, course attempts, decimal arithmetic and unresolved policy checks |
| `core:data/AssistantProtocol.kt` | Fixed tool declarations, strict final JSON, Responses continuation and structural validation |
| `ConnectedStudyAiRepository` | Existing encrypted connection and bounded HTTPS transport; connection identity is fenced across the whole run |
| `feature:dashboard/Assistant*` | Phone workspace list, chat, context inspection, source evidence, connection form and checklist review |
| `server/assistant_contract.*` | Optional gateway request validation and identical fixed provider contract; tools execute on the phone |

Feature modules remain independent. No shell executor or general URL fetcher is
registered. The model cannot call methods on the broader academic repository.

## Workspace, storage and lifecycle

A workspace has an ID, editable name, immutable source scope, creation time,
revision and ordered turns. Scope changes require creating a new workspace, so a
past answer cannot silently acquire a different trust boundary. Public workspaces
are device-local across SSO sign-ins, with no university account identifier in the
contract. Private chats use a separate in-memory state described below.

Each turn retains the question, status, verified facts/references, exact source
paragraph snapshots, source versions, source dates, retrieval times, completed tool
names/counts and any explicitly saved checklist. It does not retain API keys,
university cookies, provider reasoning, raw provider transcripts or debug traces.
Persistence format 3 adds online and public Forum discovery flags and a coverage
report. Format 1 and 2 records load with these new capabilities off.

The dedicated encrypted `assistant_workspaces` store uses existing Keystore AES-GCM
storage. Writes publish new state only after persistence succeeds. Unreadable
storage is protected until a confirmed reset. Deleting a workspace removes its
local source snapshots and checklist without deleting original announcements.

Before networking, a turn is durably saved as RUNNING. Completion stores a verified
answer; failed and cancelled questions remain visible for explicit reuse. On a new
repository/process, any RUNNING record is presented as INTERRUPTED. Generation
never resumes automatically after process death. Leaving the screen or switching
workspace cancels the active request. Deletion/reset and workspace revision checks
prevent late responses from recreating deleted state. A provider configuration
change stops the existing transcript from being sent to the new connection.

## Context and tools

Public model calls may include relevant titles and article excerpts from the
selected scope and up to three recent completed model turns. Search-only turns
are excluded from provider history. The context sheet lists sources and cache
coverage. Disabling or enabling a selected feed cancels the active request.
Opening or creating a workspace never sends a question.

The initial context includes the current Vietnam timestamp and cache coverage.
Historical answers are labelled as conversation context, not current evidence.
Every factual answer must reference evidence read during **this request**.

The client selects a fixed tool set for the workspace. The first three tools
serve the original selected-source mode. Online workspaces use the last two.

| Tool | Inputs | Result |
| --- | --- | --- |
| `search_announcements` | A query of at most 200 characters; empty lists recent notices | Up to ten cached BM25 matches, opaque source IDs and source coverage/freshness |
| `read_announcement` | An ID discovered by search in this request | Allowed versioned text paragraphs, original URL, publication/retrieval metadata and partial/offline flags |
| `read_forum_topic` | Empty object; topic and post-count scope are selected by the student | Bounded public post paragraphs, authors, revision metadata and explicit partial coverage |
| `search_uit` | Bounded query, permitted source, optional academic start year and zero-based page | Ranked current-turn handles, source groups and partial or offline status |
| `read_uit_source` | A handle returned in the same turn | Versioned article or Forum opening post and up to two approved public links |

Search uses a transient BM25 index over titles, excerpts and available bodies,
with Vietnamese accent folding and a versioned campus vocabulary. Each body
contributes at most 16,000 characters in a 320,000-character body budget.
The phone preserves accents and wording in evidence. A year range and multiple
topic matches influence ranking. An explicit current-period request penalizes
older announcements. The original publication date alone cannot prove that
a notice has been superseded.

Search may load pages 0–2 of an approved feed. It retains up to four feed
pages per turn. CTSV search and Forum discovery receive at most two compiled
topic phrases selected from the original question or follow-up. Arbitrary
model queries only affect local ranking. A turn allows at most ten remote
read operations, each with a 15-second limit. An operation may use multiple
HTTP requests for pagination, redirects or post loading. The client follows
only validated HTTPS articles from configured Portal, CTSV and UIT origins
or a public Forum topic when permitted. It does not follow arbitrary links,
run scripts or open student-service pages during search. The archive request
to [CTSV](https://ctsv.uit.edu.vn/) uses its public Drupal search route and
validates canonical article URLs. Search results alone never supply the quote.

Without a provider, the phone reads up to three new candidates per page. It
can stop after two relevant documents. If a page provides no usable passage,
the app follows an advertised next page, stopping at page 2 or the existing
request and document limits. The Forum adapter reads the server's pagination
flag. Exhausting a limit with no usable result produces an incomplete-search
message. Repeated links do not consume duplicate article reads.

For an explicit academic-year range the app excludes conflicting titles
before offering read handles. It rechecks the article or opening post after
reading it. A primary document must carry year evidence. A linked companion
notice with no other dates can use a compatible publication year. If the
checked results cannot confirm the requested year, the app discloses that
gap and returns no factual excerpt for it.

The phone selects original passages for timing, place, required items and
applicability where possible. To avoid presenting old
advice as current, this mode filters passages over one calendar year behind
an explicitly current request. For undated campus topics, a recent match
also suppresses articles over two calendar years old. An explicit historical
year keeps archive results eligible. These are retrieval heuristics. Always
check source dates, especially for older rules still in effect.

Reading uses the original announcement repository's safe public client and cache.
The tool does not mark the notice read or change university state. HTML is converted
to ordered visible text; paragraphs and long lines become bounded passages. No
image, PDF attachment, embedded frame or outbound link is fetched for AI context.
Presence of unprocessed media and text truncation is flagged. Missing or disabled
sources return a bounded tool error, allowing an explicit UNKNOWN response.

Evidence identity uses a source-permalink hash. Its version hashes the extractor
version (`assistant-text-v2`), URL, source, title, publication date and article HTML.
Citations include the evidence ID, zero-based paragraph index and short quote.
Stored answers preserve the exact paragraph version. The reader compares available
current cache versions and flags changes; it also warns on answers older than a
day. Opening a source can reveal newer content than the retained snapshot.

## Model protocol and validation

The runtime calls Responses with `store: false`, strict fixed function schemas,
parallel tool calls disabled and a strict final schema. The first step requires a
tool call. Later steps may search/read further or return the final answer. It
replays the complete provider output items, including opaque encrypted reasoning
items, with matching `function_call_output` IDs. No provider-side conversation ID
is used. See [OpenAI's function-calling guide](https://developers.openai.com/api/docs/guides/function-calling).

Unknown tool names, duplicate call IDs, oversized arguments and malformed output
fail closed. Valid tool failures return only a generic bounded error, without
cookies, raw exception details or credentials. Each tool invocation and final
commit rechecks the workspace generation/revision. Permission to read a source is
checked again before fetching and before accepting the final evidence.

The final response separates FACT, SUGGESTION and UNKNOWN. Every FACT requires at
least one reference. References must point to current-request evidence, a valid
paragraph and an exact quote after whitespace normalization. One repair request
is allowed within the same step budget; otherwise the result is not saved as an
answer. Refused/incomplete responses are rejected.

These checks establish reference integrity. They do **not** establish that a
claim follows semantically from the quote, that a student is eligible, or that an
older regulation has been superseded. Human/model quality evaluation remains a
separate release gate. The prompt asks for explicit conflicts, missing evidence
and audience restrictions, but a prompt alone is not a security boundary.

## Resource budgets

These are initial policy constants, not model-dependent magic values. Changing
them requires re-running storage, protocol and phone acceptance tests.

| Budget | Limit |
| --- | --- |
| Workspaces / turns per workspace | 12 / 12 |
| Scope / pinned articles | Selected enabled source set / at most 8 URLs; the article entry attaches one |
| Recent completed history sent | 3 turns, at most 4,000 characters of answer prose each |
| Model steps / tool calls | 6 / 8 per question |
| Evidence / paragraphs per source item | 6 announcements plus at most 40 Forum posts / 64 paragraphs |
| Passage / all extracted text | 1,800 characters / 32,000 characters |
| Serialized input | 110,000 UTF-8 bytes |
| Request timeout / overall runtime | Existing 60-second transport / 180 seconds |
| Provider output | 5,000 output tokens per call; 256 KiB response bytes |
| Durable workspace JSON | 12 MiB characters, with bounded record fields |
| Checklist | 20 items, at most 1,200 characters each |

A model request can fail on context, time, provider or workspace limits. There is
no hidden unlimited retry. A single question may incur multiple model calls.

## Phone navigation and actions

Enter from Today, the announcement list, **Ask about this article**, or
**Summarize / ask AI** in a Forum topic. Keep the
existing five bottom destinations. A workspace opens into one vertical chat with
a bottom composer and visible context controls. Back returns to the workspace
list; citation inspection opens a scrollable source sheet and the original action
opens the native source reader, with a route back to the assistant. Forum sources
use an isolated public citation mode even when a member session exists.

Provider configuration is shared with the existing course AI feature. Credentials
stay only in dialog memory until saved and are never saveable Compose state.
The provider context is public-only and explicitly disclosed. Request states expose
searching, reading, preparing, stopping and failure; credential rejection and
quota/busy errors have dedicated messages.

A checklist is initially a draft. Students can edit/remove lines before saving,
then toggle local completion. AI has no save tool and creates no tasks implicitly.
The original announcement reader retains the existing explicit local reminder
flow. No assistant action submits an application, pays tuition or registers courses.

## Personal records and what-if calculations

See [My UIT data](STUDENT-ASSISTANT.md) for the account and grant lifetime,
focused refresh endpoints, data minimization and the mathematics of each
scenario. The private flow is independent of all provider credentials.

## Validation and remaining gates

The [evaluation record](research/UIT-ASSISTANT-EVALUATION.md) records exact checks,
live-source provenance, Koog probe observations and model-access limitations.
Screenshots distinguish actual public-source context from synthetic behavior tests.
Do not publish a mock answer as a real model result or infer physical-device
execution from Robolectric renders.

Re-run deterministic checks:

```sh
./gradlew :core:data:testDebugUnitTest --tests '*AssistantRepositoryTest' --tests '*AssistantProtocolTest'
./gradlew :app:testDebugUnitTest --tests '*AssistantDesignTest'
python3 -m unittest discover -s server
./gradlew check :app:assembleDebug :app:compileDebugAndroidTestKotlin
```

Opt-in public-source capture and native phone rendering:

```sh
./gradlew :core:data:testDebugUnitTest --tests '*AssistantPublicCaptureTest' -PassistantLive=true
./gradlew :app:testDebugUnitTest --tests '*AssistantLiveDesignTest' -PassistantPreview=true -PrecordUi=true
```

Opt-in actual model evaluation (uses the process's key; never pass a key on the
command line). Preserve the owner's selected `gpt-6-luna` model unless changed by
explicit configuration:

```sh
./gradlew :core:data:testDebugUnitTest --tests '*AssistantLiveTest' -PassistantLive=true
```

Run the commands with JDK 21 and the Android SDK configured. Public captures and
model evaluation stay in ignored build output until reviewed for publication.

## Chat presentation and SSE transport

The phone conversation separates right-aligned, cut-corner user messages from
left-aligned assistant prose. A compact public-source selector replaces the large
context panel. Numbered citations open through a collapsed Sources control at the
end of each answer. Copy and checklist actions remain separate from generation;
checklist writes are still explicitly reviewed and device-local. The bottom
composer uses one Send/Stop control, with the existing app theme and navigation.

Direct OpenAI mode requests `stream=true` and `Accept: text/event-stream` on the
fixed Responses endpoint. The Ktor channel is consumed while the response is
arriving; there is no typewriter animation over a buffered answer. Typed
`response.output_text.delta` events produce transient previews of the structured
answer's text fields. Preview updates are throttled to at most one per 50 ms,
plus the final flush. Escaped strings and split Unicode escapes are handled.
Opaque reasoning and reference fields are not rendered as previews.

Previews are explicitly labelled as drafts with unchecked citations, held only in
`AssistantProgress`, and never persisted or offered as checklist/copy/source
results. Each model step resets the preview. Only `response.completed` reaches the
existing output and exact-reference validator. A failed, refused, incomplete,
truncated or canceled stream cannot become a completed answer; repair clears the
old preview. Connection-change checks apply before a request, during previews and
after completion. Leaving the screen cancels the request and clears transient UI
state through the existing ViewModel lifecycle.

SSE parsing accepts LF/CRLF, multi-line data and comments, bounds each data frame
to 262,144 characters, total wire data to 2 MiB, accumulated structured preview to
65,536 characters, and completed response JSON to 262,144 UTF-8 bytes. Existing
request and whole-turn deadlines remain. There is no automatic transport fallback
or extra paid retry after a broken stream. The optional Python gateway currently
returns a buffered response; its search/read activity still appears, but token
streaming is available in Direct API and ChatGPT account modes.

Official contract references, accessed 2026-11-04:
[Streaming responses](https://developers.openai.com/api/docs/guides/streaming-responses)
and [typed streaming events](https://developers.openai.com/api/reference/resources/responses/streaming-events).
