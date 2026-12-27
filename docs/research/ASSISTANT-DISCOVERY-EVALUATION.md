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
