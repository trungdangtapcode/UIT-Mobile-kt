# UIT Assistant discovery and personal-record evaluation

The evaluation protocol for [#90](https://github.com/trungdangtapcode/UIT-Mobile-kt/issues/90) was set on 2026-12-27 before changing retrieval. The [manual question bank](../UIT-ASSISTANT-LIVE-TESTS.md) remains the broader end-to-end test set.

## Public retrieval

Compare the previous title/excerpt token-count ranker with the new ranker on the same fixed public corpus. Include older-year and promotional distractors, a correction, a body-only match, accented and unaccented text, and a previously unknown acronym. Measure recall at five by query, source correctness and stale results separately. Record failures, query latency, bytes and request counts. A fixture is useful for the deterministic ranking check. Live endpoints are independently measured and may drift.

- Require the expected relevant source in the first five results on at least 90% of the frozen cases. Require a usable body-only result and deterministic ordering.
- A fresh opted-in workspace must find the actual [gift announcement](https://forum.uit.edu.vn/t/164929) and [health clarification](https://forum.uit.edu.vn/t/164602) from U01 and U03. The latter must expose the [linked public Portal notice](https://portal.uit.edu.vn/bai-viet/thong-bao-dang-ky-kham-suc-khoe-sinh-vien-nam-hoc-2026-2027) when that source is enabled. The identifiers are evaluation labels only.
- Require zero cross-scope reads, opaque-ID escapes, account credentials in public transport, or accepted invented citations. Only a read document or post can supply a citation.
- Distinguish a result with stale or omitted content, a source that failed or was disabled, and an empty search. Keep exact topic and article selections narrow. Test cancellation and changed permissions.

## Personal records and calculations

Use offline snapshots from two synthetic owners for deterministic tests. Include stale and partial snapshots, session expiry, removal, mid-request revocation, and account changes. Private questions and results must stay out of public transcripts, network requests to search services, and diagnostics. Compare the selected account's reported summary against the corresponding Portal field. The personal path must work without a configured AI provider.

Test academic-year and semester selection, a missing score, zero credits, unmatched rules, duplicate attempts, non-graded statuses, precision at rounding boundaries, and the difference between an official result and a hypothetical projection. Require an explicit unresolved result when official rules or inputs are insufficient. Never rely on generated arithmetic. Student health appointments and eligibility require an independently established read contract.

## Phone evidence

Render real Compose flows at 360, 390 and 412 dp including large text. Use test records in development. Account-backed acceptance reports may contain only the endpoint contract, aggregate pass/fail status and nonidentifying counts. Keep private payloads, grade values and session material out of screenshots, logs and the repository.

## Observations on 2026-12-27 UTC

The fixed ten-query regression corpus contains accented and unaccented prompts, university abbreviations, other years, a job fair and two body-only results. The former title/excerpt matcher returned the expected document in the first five for 5/10 queries. The updated ranker returned it for 10/10, with the expected document first in all ten. This small implementer-labeled corpus tests regressions. Independent blind ranking on a larger archive remains open.

A separate opt-in JVM run used a fresh in-memory announcement repository for each anonymous question. The Forum transport measured UTF-8 JSON bytes, excluding headers and downloads from other hosts. Latency includes reading the returned topic and linked documents. Cache sizes refer to the serialized announcement inbox. The per-turn Forum index was transient.

| Query | Expected Forum topic | Rank | Forum GETs | Forum bytes | Elapsed | Evidence documents | Inbox bytes |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Gift, unaccented | 164929 | 1 | 3 | 157389 | 2759 ms | 2 | 0 |
| Health exam, accented | 164602 | 2 | 2 | 114549 | 1294 ms | 2 | 5209 |

Both searches found the expected topic. The health read also retrieved the linked Portal article. The [UIT website](https://www.uit.edu.vn/thong-tin-thong-bao) returned 12 distinct list entries per page for the first two pages. A sampled article yielded 1911 HTML characters from the main article body. These are discovery and reading results. The separate live model run stopped at provider authentication before returning an answer. Model correctness, stale-rate measurement on a changing corpus and real-phone latency remain unmeasured.

To repeat discovery with anonymous reads only, run:

```sh
./gradlew :core:data:testDebugUnitTest --tests '*AssistantDiscoveryLiveTest.publicGiftAndHealthSourcesAreDiscoverableFromACleanLibrary' -PdiscoveryLive=true
```

The optional model test additionally requires an authorized Direct model credential and `-PassistantLive=true`. Select only the intended live test method to bound the requests. Use `AssistantDiscoveryTest` for local fixture and protocol checks.

## Public search in the running repository, 2026-12-27 UTC

A second evaluation exercised the normal search-only turn from an empty
library through the production network adapters, on-device ranking,
document reads, verified excerpts, serialization and native Compose replay.
It used no AI provider, account session, prompt-supplied answer or preselected
topic. The two Forum checks enabled Portal and public Forum search. B01
enabled CTSV alone and asked which bank handles scholarships, without naming
the bank. Vocabulary version 2 maps that question to general banking and
scholarship phrases.

| Question | Last read UTC | Read / cited sources | Verified output | Elapsed | Workspace / notice bytes |
| --- | --- | --- | --- | --- | --- |
| U01 gift collection | 12:30:50 | 2 / 2 | Both dates, locations for the two groups and the card requirement | 2,843 ms | 8,898 / 0 |
| U03 health examination | 12:30:51 | 2 / 2 | External-examination and electronic-record conditions, plus the Portal notice | 1,348 ms | 8,010 / 5,209 |
| B01 scholarship payment bank | 12:30:54 | 3 / 2 | Bank and year in the school-budget instruction, with the separate Decree 179 notice | 2,715 ms | 9,794 / 11,071 |

No cited document came from the offline fallback in these three runs.
The figures are individual Linux JVM samples. The byte counts refer to
serialized UTF-8 records from the test store before encryption. The earlier
transport-level timing table uses different prompts and a different stopping
point. Neither table measures latency on a student phone.

| Case | Retrieved version prefixes and original sources |
| --- | --- |
| U01 | [Gift notice](https://forum.uit.edu.vn/t/164929) `8b12dc2b3544` and [earlier list check](https://forum.uit.edu.vn/t/164719) `6746a31b57e3` |
| U03 | [Forum clarification](https://forum.uit.edu.vn/t/164602) `df4c3c83bfe1` and [Portal notice](https://portal.uit.edu.vn/bai-viet/thong-bao-dang-ky-kham-suc-khoe-sinh-vien-nam-hoc-2026-2027) `937ed6400856` |
| B01 | [Change of payment bank](https://ctsv.uit.edu.vn/bai-viet/thong-bao-vv-thay-doi-ngan-hang-nhan-cac-loai-hoc-bong-cho-sinh-vien-tu-nam-2026) `ee31da70ade6` and [Decree 179 clarification](https://ctsv.uit.edu.vn/bai-viet/thong-bao-ve-viec-cap-nhat-tai-khoan-ngan-hang-de-nhan-hoc-bong-theo-nd-179) `ff6014aa38ad` |

Initial review caught two failures that a topic-ID test missed. The first
gift result quoted a greeting without the collection details. Generic term
overlap also promoted old bank-sponsored events and a student question from
2014. The final checks require the time, place and required document inside
the selected passages. Dating is rechecked on the actual article after a
search because the CTSV index can omit publication dates. B01 read one old
article that did not enter the two-source answer. The returned excerpts
remain bounded. They cannot establish a student's eligibility or prove that
a past event is still open.

The production screens were inspected on Robolectric API 35 at 360, 390 and
412 dp, including 1.3× type on the large public-source capture. The private
screens used synthetic data at all three widths, including 1.3× on the compact
phone. A second layout pass kept the grant and revoke actions visible with
large text. No private student screenshot was published.

To refresh the anonymous artifacts and replay only that gallery locally,
run the following commands. The JSON and PNG files remain in ignored build
directories.

```sh
./gradlew :core:data:testDebugUnitTest --tests '*AssistantDiscoveryLiveTest.publicSearchOnlyAnswersUseRealSourcesWithoutAnAiConnection' -PdiscoveryLive=true
./gradlew :app:testDebugUnitTest --tests '*AssistantLiveDesignTest.actualSearch*' -PassistantPreview=true -PrecordUi=true
```

## Account and academic checks

An owner-authorized read-only login on 2026-12-27 used the existing UIT
SSO flow and the signed-in [Portal transcript](https://portal.uit.edu.vn/sinh-vien/bang-diem).
The Portal client code identified the labels assigned to the two GPA fields.
A separate check at 11:48 UTC passed the response from
`GET /api/sinh-vien/bang-diem` to a local JVM through standard input. The
production parser and reported-value code matched both summary values
independently. Semester and attempt coverage matched the source, and the
supplied numeric course inputs parsed successfully. The current term was
ambiguous, so the app requires a selection. The comparison did not establish
an official denominator or program-specific calculation rule. No student
number, grade, session, transcript or screenshot was saved as test evidence.

These checks exercise the actual data contract. They do not establish a
complete owner-account phone walkthrough. Account replacement, two-account
isolation, delayed reads after revocation, expired and missing records,
selector follow-ups, late submission access and the projection equations
were exercised with controlled inputs. The [personal reader guide](../STUDENT-ASSISTANT.md)
describes the data path and arithmetic.

The optional live Direct generation check with `gpt-6-luna` returned HTTP
401 with `expired_secret_key`. It produced no answer. The discovery tools,
validation and local search checks above remain separate from that release
gate. Live generation under a valid credential, physical-phone performance
and the full manual question matrix remain open.

## PR #106 regression review, 2026-12-27 UTC

Review baseline `c714a79` reproduced ten issues with 14 failing assertions
and two passing controls. The same 16 supplemental checks passed after
the fixes. Permanent tests cover the following boundaries.

| Area | Expected result | Regression test |
| --- | --- | --- |
| Mixed score and policy question | No public callback, provider request or shared turn. Protect old turns from display and replay. | `AssistantDiscoveryTest`, `AssistantDesignTest`, `StudentChatDesignTest` |
| Two linked students | A partial summary retains A's course rows with their own date. Academic cannot fill a missing field from B. | `StudentServicesRepositoryTest`, `StudentChatDesignTest` |
| Discovery before sync | The feed still queues each eligible notification, including an image-only notice with no excerpt. A read acknowledgment remains effective. | `AnnouncementRepositoryTest` |
| Personal extension | A due date moved from yesterday into the next 48 hours appears once. A subsequent offline read retains the date and discards the submission permission. | `StudentServicesRepositoryTest`, `RoomSnapshotStoreTest` |
| Session expiry | Unverified quizzes cannot trigger new alerts. A later failed forum cannot undo an earlier successful read. | `OfflinePortalRepositoryTest` |
| Semester and goal changes | A current-term question clears the historical selection. A follow-up on the same snapshot uses edits. Changing the source invalidates them. | `StudentGradesTest`, `StudentChatDesignTest` |
| Public archives | Follow the next advertised page when needed. Withhold a conflicting year and disclose an incomplete search. | `AssistantDiscoveryTest` |

An independent integer search enumerated possible scores in hundredths for
5,000 seeded combinations of credit counts, targets, scores and strictness.
All matched the decimal solver. A separate 2,880-case deadline matrix covered
all month starts from 2024 through 2028, two account identities with the same
assignment ID, and the inclusive start and exclusive end of the 48-hour window.
A supplemental 3,240-case matrix used three consecutive months from every
month start over the same five years. Each month returned rows, an empty
response or a failure. Both processing orders preserved the untouched
account, kept only unresolved rows stale and recovered on a successful retry.
These checks describe calculation and filtering behavior on controlled data.

The question bank also passed a routing check for all 24 prompts. The check
separated public questions from personal deadline and grade reads and checked
the grade follow-up sequence. It did not evaluate 24 provider answers. A second
set of ten first-person score questions and six public controls exposed seven
missed disclosures in the initial fix. All 16 took the intended paths after
adding grade abbreviations, self-reported scores and higher-precision values.
These examples are a small regression set. Unrecognized phrasing remains a
risk in the public composer.

At 14:54 UTC, a fresh run of the production public clients returned the
expected gift and health topics in first place for the retrieval probes.
The separate search-only conversation tests found the required passages for
U01, U03 and B01, with two cited sources for each question. U01 took 1,120 ms,
U03 took 1,005 ms and B01 took 2,471 ms on this host. All six source versions
matched the earlier table. The checks used anonymous reads and no provider.
The screens were replayed through native Compose at 360, 390 and 412 dp.
The tests opened the quote for each of the six sources, scrolled to the
close action, reopened the source and checked the URL passed to the original
article action. The 412 dp test used 1.3× text. The callback captured URLs
without launching a browser.

Run the focused permanent regressions locally with JDK 21 and the Android SDK.

```sh
./gradlew --continue :core:domain:test --tests '*StudentGradesTest' \
  :core:database:testDebugUnitTest --tests '*RoomSnapshotStoreTest' \
  :core:data:testDebugUnitTest --tests '*AnnouncementRepositoryTest' \
  --tests '*AssistantDiscoveryTest' --tests '*OfflinePortalRepositoryTest' \
  --tests '*StudentServicesRepositoryTest' \
  :app:testDebugUnitTest --tests '*StudentChat*Test' \
  --tests '*AssistantDesignTest' --tests '*WidgetNavigationTest'
```

## Focused acceptance follow-up (2026-12-29 UTC)

The Linux JVM used the production Portal transport and account-scoped reader
for an owner-authorized read of the selected student's transcript. The
reported cumulative and overall metrics, semester count and course-attempt
count matched a separate authenticated Portal response. An offline re-read
preserved the result and provenance. The same grades-only grant denied the
timetable category. There were no university writes or provider calls in
this check. No personal values, prompt history or session material are
retained in this report.

The anonymous public-source run passed U01, U03 and B01 with two valid cited
sources each and no stale sources. An unaccented R05 gift question asking
whether a student card was needed initially missed the card requirement.
Recognizing explicit Vietnamese card names and the abbreviation `thẻ SV`
now selects its supporting paragraph along with the location. The unaccented
gift and scholarship-bank questions both passed the follow-up live search
with two cited sources each. The selector regression covers Vietnamese,
unaccented Vietnamese and English with synthetic paragraphs.

A sequential no-model run on the public CTSV notices also exercised B01,
B04 and B07 in one workspace. B01 matched the bank-change notice. Initially
B04 and B07 cited the applicable Decree 179 clarification but missed the
specific passages on other branches and the account-number format. The
selector now uses the latest question for these details. The three cases
passed with verified citations after the change. This is evidence of
substantive excerpt retrieval and citation integrity. It does not test a
provider's interpretation, dates for an individual payment or personal
eligibility. The public Portal health notice also explicitly links to the
same official appointment route that the app offers when a personal read
is unavailable. No authenticated appointment access is claimed.

The same public conversation subsequently passed B05, B06 and B08 at
the excerpt level. B05 surfaced the exact account-update cutoff and B08
surfaced the instruction that enrolling in fee benefits is separate.
B06 originally surfaced the account-update cutoff in response to a
payment-date question. It now quotes the notice's statement that the
payment timing was unknown and omits the unrelated cutoff. A synthetic
regression also checks that a source with an explicitly announced
payment date can still supply a quote and that a cutoff-only source
produces an unknown result for payment timing. These excerpt checks do
not independently verify a transfer date or present-day eligibility.

U05 and U06 reproduced two public retrieval misses. The production Portal
adapter now searches the verified public announcement listing with `q`
using a compiled campus phrase. Filtered pagination stays inside the
existing search budget. It forwards no question text, identifier or
session. A title that names a conflicting semester cannot answer an
explicit semester query, even within the same academic year. For
registration questions that ask about a cohort, the excerpt selector
includes dated cohort and adjustment rows from the retrieved source.

The anonymous rerun cited the [Portal scholarship registration notice](https://portal.uit.edu.vn/bai-viet/thong-bao-danh-sach-dang-ky-hoc-bong-kkht-hk1-2026-2027-va-hoc-bong-ngoai-ngan-sach-hk1-2026-2027)
for U05 and the [second HK1 registration amendment](https://portal.uit.edu.vn/bai-viet/thong-bao-dieu-chinh-thoi-gian-dang-ky-hoc-phan-hoc-ky-1-nam-hoc-2026-2027-lan-2)
for U06, with two and five citation references respectively. This
exercises the evidence path. Individual eligibility, applicability to
a specific student's cohort and generation through a live model remain
separate acceptance checks.

The follow-up verified B03 and U04 with current public pages. B03 cited
the instructions for the bank-account field in Portal. U04 initially
found the health announcement but missed the dated registration window.
The selector now recognizes questions about whether registration is
still open and preserves the cutoff from the announcement as a
verbatim quote. It did not infer current availability or personal
appointment status.

The first provider check returned HTTP 401 `expired_secret_key`. A later
authorized run on 2026-12-29 at 11:54 UTC used a fresh environment and
`gpt-6-luna`. The JVM test `publicAnswersUseRetrievedParagraphsThroughTheConfiguredModel`
verified the returned citations against the retrieved paragraphs. Both
answers cited their expected public Forum topic.

| Public question | Topic | Model calls | Elapsed |
| --- | ---: | ---: | ---: |
| Gift pickup | 164929 | 2 | 10,035 ms |
| Health exam | 164602 | 2 | 9,223 ms |

These two results describe the earlier discovery branch before the release
refactor. They cover citation validity for those questions only. The full
manual question matrix and physical-phone walkthrough remain open.

The focused #104 host checks passed rapid date selection, widget date focus,
and interrupted Forum return and focus restoration. They ran in Robolectric.
Physical Android frame timing and TalkBack remain unverified. Follow the
[phone motion procedure](../design/PHONE-MOTION.md) on a representative
handset before closing #104.

### Release candidate check on 2026-12-29

At 17:21 UTC, the search-only test started with empty memory and used the
production anonymous readers. It queried the public sources listed below.
The model factory throws if called in this test. All three questions met
the source and excerpt assertions. Each returned two cited documents, with
zero stale documents. The times include real network requests on this host.

| Scenario | Source pair | Time | Compose capture | Source detail |
| --- | --- | ---: | --- | --- |
| U01 | [Gift](https://forum.uit.edu.vn/t/164929/1) and [related post](https://forum.uit.edu.vn/t/164719/1) | 3,128 ms | [390 dp](../design/assistant/discovery/search-u01-390.png) | [Reference](../design/assistant/discovery/search-reference-u01-390.png) |
| U03 | [Health discussion](https://forum.uit.edu.vn/t/164602/1) and [Portal notice](https://portal.uit.edu.vn/bai-viet/thong-bao-dang-ky-kham-suc-khoe-sinh-vien-nam-hoc-2026-2027) | 1,280 ms | [360 dp](../design/assistant/discovery/search-u03-360.png) | [Reference](../design/assistant/discovery/search-reference-u03-360.png) |
| B01 | [Scholarship bank](https://ctsv.uit.edu.vn/bai-viet/thong-bao-vv-thay-doi-ngan-hang-nhan-cac-loai-hoc-bong-cho-sinh-vien-tu-nam-2026) and [account update](https://ctsv.uit.edu.vn/bai-viet/thong-bao-ve-viec-cap-nhat-tai-khoan-ngan-hang-de-nhan-hoc-bong-theo-nd-179) | 2,707 ms | [412 dp at 1.3×](../design/assistant/discovery/search-b01-412-large.png) | [Reference](../design/assistant/discovery/search-reference-b01-412-large.png) |

Robolectric API 35 rendered those same records with the Vietnamese UI. The
phone tests opened each cited source group and verified the original-link
callback. A matching passage establishes what a source says. It cannot
establish whether a particular student qualifies or whether a date is still
current.
