# PR197 nonblocking follow-up — Thiện — 28 December 2026

Execution source **d8fc03d3c96806f2b47effe12653f2cebafbaf28**, integrated
with main740a877c/shared UI189. PR197 is already merged and its approvals
are preserved; these are the three requested follow-ups.

1. **Đã sửa** — page the full persisted brief list20 cards per page with previous/
   next navigation and saved page position. Home's recent shortcut returns to
   page1. The DAO continues returning all saved items; none are hidden by LIMIT20.
   Renderer regression supplies300 fixture records, checks20 live cards on every
   page, reaches the oldest record and retains access after a list update. This
   is a bounded-work assertion, not a claimed millisecond/FPS benchmark.
2. **Đã ghi rõ giới hạn** — password detection covers only the downloaded prefix.
   HTTP200 login metadata may be shown if the form is later in the document.
   This is a preview, never a public-article/permission attestation or bypass.
   A regression preserves this explicitly documented behavior.
3. **Đã sửa** — if truncated before a closing title tag, drop that partial title.
   Decode the prefix using Jsoup's detected charset, preserve an earlier complete
   description, and do not suggest a title ending in a broken UTF8 character.
   Known Content-Length and chunked responses are covered.

App/test APK build, **1,148 JVM tests** with zero failure/error/skip, lint PASS.
[Build](build.txt). API36 **6/6 PASS**: bounded paging plus existing brief history/
migration/reopen guards [device output](api36.txt). No live news-site remeasurement,
Meta/AI/OAuth calls, E100 or RC acceptance.

The14 successful news previews out of15 were reported in Đạt's review of PR197;
they are not re-reported here as a new test by Thiện.
