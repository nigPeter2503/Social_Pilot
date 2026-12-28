# T1 / T2 / hook response — 28 December 2026

Source: f82daa097ee718534ad2f058e2f68301dbee8358, base 4e3f6642.

- T1 — **Đã sửa**. 128 KiB was a defensive read/memory budget, not a product
  restriction on article length. There is no site-size benchmark supporting use
  of that number as an entire-page rejection threshold. Keep bounded parsing,
  accept metadata in the first 128 KiB, read at most one additional byte to detect
  truncation, and close the response. Content-Length alone no longer rejects it.
  Missing metadata beyond the cap remains TOO_LARGE; no full article is imported.
- T2 — **Đã sửa**. Neither pagination nor an archive route exists behind the
  previous LIMIT20. Both list queries now retain every saved brief in stable
  newest-first order. Schema and stored data are unchanged.
- Hook in one complete json code fence — **Đã sửa**. Strip only the whole-response
  wrapper; preserve exactly-three, distinct, single-line string validation.
  Extra prose, incomplete fences and invalid choices still fail.

Checks run on the modified source before the source commit: app/test APK build,
1,141 JVM tests, zero failures/errors/skips, lint PASS. [Full build](build.txt).
API23 QA package com.socialpilot.app.qa.thienfix: BriefHistoryDeviceTest plus
BriefMigrationInstrumentedTest **5/5 PASS**, including 22 rows through both actual
LiveData queries, reopen, oldest brief load, retained sources and revision guards.
[Device output](api23.txt).

Network regression uses synthetic 350KB responses with Content-Length and chunked
transfer, preserves Vietnamese metadata, rejects late-only metadata and retains
login/private-host/redirect/charset checks. No live news-site success is claimed.
The supplied 12-article measurements were reported by the reviewer, not rerun here.
No real Meta/AI calls, OAuth, E100, Auto enablement or common-RC acceptance.

M1 remains Minh's publish duplicate prevention; N2/N8 remain Nghị's collection
and analytics work. This patch does not substitute for those changes.
