# Thiện consumer QA — 28 December 2026

Execution source **523268486a0504717470b60e4199f52979473654**,
integrating main **adb0bf69** (reply Room12 + API192/193).
Documentation commits after this source do not alter executable inputs.
Performed by Thiện on private API23 AVD emulator-5582; synthetic sources,
zero live Meta/provider AI/OAuth calls, Auto OFF. This is not common-RC acceptance.

## Current composition

- App/testAPK build, **1,140 JVM tests**, zero failure/error/skip, lint PASS.
  [Wrapper output](build-composition.txt).
- **52/52 instrumentation methods PASS**, zero skip/failure: Goal form5,
  Goal store/subscription8, Report UI/store9, shared reply/quota24,
  reply migration/production wiring6. [Full output](composition-api23.txt).
  These counts belong to one invocation on this composition. Do not add the
  independent PR runs below as new unique coverage.
- Goal form covers unavailable inputs; edited count after recreation and CAS
  conflict; invalid count never reaching write; saved form cannot submit twice;
  cancel/onStop rejects a queued callback; and actual
  GoalFormAccess→API192 editor→SqlGoalStore→subscription→exact progress delivery.
  Fixture baseline100/target101/current101 delivers actual101/rawProgress100
  without UI arithmetic. Candidate SQLite version13 is explicitly a test fixture,
  not production Room13 migration signoff.
- Report tests cover gateway→SQL→scoped history, offline reuse without inference,
  background return/current authority and late-dialog/cancel fences.
- Reply tests verify quota release only before handoff, UNKNOWN retains holds,
  fresh manual approval/CAS, rollback, fresh production12 and supported upgrades.

## Process boundary, offline

Network state on the private AVD remained Wi-Fi0/mobile-data0.
Two separate storage recovery scenarios, not extra unique UI methods:

| Scenario | Seed PID | Recover PID | Result |
| --- | --- | --- | --- |
| Goal candidate cache/read identity | 4509 | 4558 | PASS |
| Report candidate scoped history | 4598 | 4647 | PASS |

[Goal seed](goal-final-seed.txt) / [recover](goal-final-recover.txt);
[Report seed](report-final-seed.txt) / [recover](report-final-recover.txt).
Each host boundary explicitly force-stops the QA package and the recovery test
requires a distinct process and preexisting seed DB. These demonstrate candidate
store/cache restoration; they do not prove a production form resumes after every
OS death, an in-flight SQLite commit, or live provider reconciliation.

## Artifact identity

[Package/version/hash/signer](qa-artifact.json), [signer output](signer.txt),
[installed APK pullback hash comparison](installed-apk.txt).
Package com.socialpilot.app.qa.thiengoal, version0.1.0/code1.
APK SHA256 e306327981981bd859514f9f84d1dc10f2dd5611fec65fda7991551fcdf4adec.
APK and test binaries stay local, not committed.

[Goal saved state view render](goal-form-qa.png) is a real Android View render
from the synthetic UI test, not a production screenshot or source measurement.

## Independent / earlier attempts

- #186 head7dc3f248: own build/unit/lint and24 API23 shared-binding/quota PASS.
  [Device log](review186-api23.txt).
- #187 head6cfc2e09: own build/unit/lint and6 API23 migration/wiring PASS.
  [Device log](review187-api23.txt).
- #193 head248e4251: separate QA package thienreport,9 UI/store PASS
  [log](report-ui-store-api23.txt), plus old candidate storage
  seed3849→recover3899 [seed](report-seed-api23.txt)/[recover](report-recover-api23.txt).
  These are historical independent-source receipts, not the composition above.
- Initial report attempt used a package whose QA DB had already been upgraded to12
  by the migration tests, then installed a v11 candidate. It failed before tests
  with missing downgrade12→11 [log](report-initial-environment-failure.txt).
  Corrected by an isolated QA package; no DB deletion/destructive migration added.
- Initial local Goal harness had11 pass/1 failure in12 methods because UiAutomation
  screenshot connection was invoked on UI thread [log](goal-initial-harness-api23.txt).
  Replaced that test-only screenshot helper with View.draw and added SQL-adapter
  integration coverage. The later13-method form/store group passed; final52-method
  composition is the current result. No initial failure is counted as a pass.

## Remaining release inputs

See [consumer callsites and exact input contract](../../../handoffs/thien-consumer-delta-2026-12-28.md).
Goal13 / Weekly14 registrations, authoritative Goal baseline/current and report
P1/P2 datasets/rights remain required. Conditional AppContainer bind methods do
not release these gates. Inbox exact APK/preflight and common RC/machine2/signoff/
video remain WAIT; QA72 and mapping ACK26/12 are not requested again.
