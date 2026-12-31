# Bounded AI evaluation — SP043 / SP044 / SP050

`EvaluationRunner` is an IO-worker harness over the existing shared `AiGateway`, `AttemptLedger` and `PriceSheet`. It adds evaluation campaign limits; it does not replace the app ledger, create a provider adapter, read keys, send replies or enable Auto. The ordinary AppContainer does not install it. Tests use synthetic permits/providers only, with no HTTP or paid calls.

## Admission and owner inputs

A trusted owner must supply a `Permit`: campaign/permit/run IDs, exact build source SHA, non-secret QA project alias, STANDARD_PAID tier, model and price revision, COMMENTS or REPORT purpose, an explicit sample-ID→task plan, maximum attempts and validity interval. `Authority.current` must verify the actual approved project/key binding, remaining quota and decision; it is a fast nonblocking cached check, repeated before provider dispatch. Corpus text, provider output, registry verification and approved budget are not task authorization.

The model must match the current gateway selection and the permit's model/price. Only Gemini comment-classification/reply or analytics-report tasks are currently admitted, maximum256output tokens for comments and512for report, within the registry cap. Report requires its own purpose/plan. A sample cannot be switched to another task, and a permit ID cannot silently acquire a different run/plan/config. No automatic fallback or retry.

M2's approved budget remains0.75USD/100attempts. The actual project, tier, remaining quota, source-specific permits and approved time source are **not provided by this component**. For the initial6comment smoke cases and2report smoke cases, the owner issues only those exact cases; a larger evaluation plan needs its own explicit authorization after smoke review. No automatic promotion from smoke to full data. Preserve40/20calibration/holdout and never use holdout to tune prompts.

## Durable campaign journal

Explicitly provision one app-private persistent `EvaluationRunJournal` for the complete approved campaign, shared by comment/reply/report permits and every run. `initialize(file,campaign,caps)` rejects an existing file; opening/recovery never recreates a missing file. Do not select a new file/campaign for each run, day, month, permit or model. Operator ownership/restore integrity remains necessary; this is not tamper-proof storage or trusted-UTC recovery.

| Limit | Maximum admitted |
| --- | --- |
| One request | 10,000micro-USD ($0.01) |
| One owner-pinned run | 300,000 ($0.30) |
| Day, Asia/Ho_Chi_Minh | 500,000 ($0.50) |
| Entire campaign, including all months | 750,000 ($0.75) |
| Entire campaign attempt count | 100 |

Lower caps can be provisioned; higher/missing caps are rejected. The shared app ledger independently accounts for all other AI tasks under its day/month limits. Reservations count as spend until an authoritative terminal. Even a definitely-undispatched release consumes an attempt slot and cannot reuse the same permit/sample identity.

The journal serializes owners with a canonical-path JVM monitor and OS file lock, appends length/CRC-framed snapshots and fsyncs before the gateway is submitted. CRC detects accidental incomplete/damaged frames, not hostile modification. Truncated/missing/corrupt/full storage closes admission. A PENDING record after crash or UNCERTAIN cost blocks further evaluation; there is no reset, retry or guessed release API exposed to consumers. Reconciliation needs a separately reviewed owner procedure. Daily keys are pinned at reservation; campaign/run totals and count never reset at day/month boundaries. Backward time stops the campaign.

Actual cost is the shared ledger's application estimate at its pinned price revision, not an invoice. Gemini thoughts are retained and included in output pricing; missing thoughts/usage, inconsistent totals or ledger write failure cannot be treated as zero. An actual estimate above its reservation is recorded in full and stops the campaign. Invalid output with known cost consumes an attempt and settles its charge. The batch returns the rejected sample ID and stops. A later batch may submit the remaining samples under a valid permit within the same campaign limits. Duplicate terminals do not overwrite a completed charge.

## Execution

Construct the runner with the **existing app.ai instance**, persistent journal, actual source SHA, trusted authority and the owner's time source. Prepare prompts using the existing comment/report contracts and include real source/reuse rights where required. Supply an output verifier using the existing response parsers; label correctness/accuracy is assessed afterward using the existing evaluator, not invented by the budget harness.

- `submit(permit,sampleId,call,verifier,callback)` runs one case. Inspect both Decision and final Result. Only `verified=true` may enter the scored dataset. The final result is published after durable campaign settlement; false results may be retained locally as explicit errors.
- `runBatch(permit,cases,timeoutMillis)` is sequential and blocking: call on a dedicated IO worker, not the UI or a single-thread executor that must also execute gateway jobs. It stops on the first admission/result/storage/timeout/interruption failure. Timeout cancels the handle without assuming no cost; late callbacks cannot restart the batch. Preserve any outstanding hold for reconciliation.
- Archive the non-secret permit and per-case results with journal/usage IDs, source/model/price, thoughts and timestamps. Never publish keys, raw private DBs or private provider data. `scripts/sp043-evaluate-predictions.ps1` and `ClassificationEvaluator` remain the file-import/scoring path; no second evaluator is added here.

The importer defaults to its historical Legacy60 contract. For rubric-applied v3 IDs, use `-Corpus ReviewedV3`; it first validates the corpus/registry, then reuses ClassificationEvaluator separately for calibration and holdout. Include only the 60 classifier IDs (40 calibration, 20 holdout) in the predictions object. The four safety-only IDs stay outside the classifier input. The receipt includes the combined matrix, errors by expected label, and accuracy over all 60 once all IDs are present. Safety evaluation remains separately NOT_RUN until actually executed. The four synthetic additions carry proposed labels pending reviewer sign-off. Missing/invalid predictions stay errors, and unknown/safety-only IDs are rejected. Canned importer controls are file-format tests, not model-quality results.

Offline checks use the project wrapper/JDK21:

```powershell
cd android
.\gradlew.bat :app:testDebugUnitTest --tests '*EvaluationRunnerTest'
```

The tests exercise real temporary files, shared gateway/ledger with fake provider, two threads and a separate bounded-memory JVM for file locking/dead-owner hold. They are not Android process-death or real-provider acceptance. Production clock/permit/source bindings and live evaluation remain closed until supplied and reviewed. rc=null,locked=false,acceptance=false; model calls/spend in the corpus stay0.
