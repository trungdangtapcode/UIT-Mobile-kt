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
