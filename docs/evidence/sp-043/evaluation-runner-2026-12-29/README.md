# Evaluation harness — Tasks1–2, 29 December 2026

Base main5f4e1d16862753fdccf10fbb24066d3c53ba3abd / Room13. Corpus correction24e087ef0ce9050dc5608717e872139a006a7f28; executable/workflow source **acad7352be53c78084155a5333c75ebd8ec43efe**. The containing receipt commit is docs-only. [Machine receipt](receipt.json), [operator/API and gate documentation](../../../ai-evaluation-runner.md).

Task1 changes only corpus v3 priceRevision to the current stored registry revision. The existing protocol validator first fails the actual mismatch, then passes. All60safety cases/56classifier labels,40/20split,8smoke IDs,parent bytes/caps/live flags remain unchanged. This does not reverify provider prices or grant a task permit.

Task2 adds a conditional sequential runner over the existing shared AiGateway/AttemptLedger/PriceSheet. An explicit trusted permit pins source/project/tier/model/price/purpose/sample→task plan/run/count/expiry. A separate persistent campaign journal adds per-request/run/day/all-month total/count limits without replacing app budgets. It fsyncs a hold before submission, serializes JVM/process owners, refuses damaged/missing/uncertain state and never resets/retries automatically. Actual estimates above reserve are booked in full; missing thoughts/usage and backward time stop verification. No default app installation, new provider adapter, key reader or HTTP path.

## Self-run results

- Final wrapper app/testAPK/fullJVM/lint PASS, JBR21.0.13.1/Gradle8.13. **1176JVM/115suites,0failure/error/skip; lint0errors166warnings.** Runner25and importer3are subsets, not extra totals. Secondary-JVM file-lock/dead-owner assertions are inside one runner test, not separate counted model cases.
- API37 Pixel_9, owned read-only emulator, isolated `.qa.nghieval`, offline: **4selected=3PASS0FAIL1phaseSKIP**. Covers native file locks/concurrency/metadata, full overrun accounting and corrupt/missing file denial. Same archived app/test APKs equal final build outputs; signer/manifests/hashes are in the receipt.
- Separate **one scenario**: synthetic PENDING file seed→completed instrumentation→force-stop→recover, persisted seedPID6961 and in-test new-PID inequality PASS. No model/gateway was invoked. Host pidof after seed was empty, so no live-kill or in-flight-AI crash claim is made. Do not count the two phases as two independent tests.
- Existing prediction-import CLI passed `-Corpus ReviewedV3`, validated registry/corpus first, restored both environment variables, and reused ClassificationEvaluator separately for38calibration+18holdout classifier cases.60safety corpus split remains40/20. Input was an explicit gold-roundtrip **file-format fixture**, not model output/accuracy; safety model evaluation stays NOT_RUN. Legacy60 behavior remains covered.

## Retained failures and limits

The initial15test RED run failed explicit unimplemented setup, not15old product defects. Expanded tests found and fixed clock-back delivery of a verified flag and a missing sample-ID NPE. Three batch stubs failed until sequential execution was implemented. A separate overlapping-lock error in the JVM probe and6unsupported Files.readString test helper compile errors were corrected without changing production limits or library versions. All attempts remain source/log-hash identified in the receipt.

The first native invocation completed0methods: Android exit-info reports LOW_MEMORY,pid3717,rss117MB; same binaries passed after build/cold boot settled. UWB service boot aborts are not app-cause evidence. Raw logs/APKs stay local; the receipt's hashes do not imply public artifact downloads.

The evaluation QA package was force-stopped. PID/start ticks/path/arguments/live AVD ownership checks passed; original guest network0/1 was restored and the owned emulator was stopped. Host volume/user apps/data unchanged. Report14 is an independent task and is not implemented by this PR.

**Real AI calls/spend0, AutoOFF, default runner not bound.** M2 still supplies actual project/key binding,tier,quota and separate evaluation/report permits. No permission is inferred from the approved0.75USD/100budget or registry/corpus metadata. Production source/reuse/time authority and commonRC/video are independent gates. No self merge; rc=null,locked=false,acceptance=false,actual hours chưa có số liệu.
