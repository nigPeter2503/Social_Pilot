# SP-045 production continuation

## Continuation 01/12/2026

Fetched main `8f1438f8a1a861d5bfd79a92b260ddc2e581ede5`; candidate started clean at `a56ea01`.

- [x] Integrate main v5, retaining production builder/migrations, comment, editor, Channel and AI wiring.
- [x] Check latest local contracts and GitHub ACKs; only SP-041 4→5 is assigned. Prepare 5→6 in the test database, without changing production version.
- [x] Bind Snapshot ownership to the scoped SP-041 Room repository; test reconnect/revalidation, namespace and atomic writes.
- [x] Complete API23/36 verification (68 acceptance tests + 2 offline process phases per API), evidence/manifests/handoff and both local plans.
- [ ] After Đạt/Thiện assign the Snapshot slot, register production schema/DAO/migration and default collector; verify production upgrade paths.
- [ ] After exact app grants/targets are verified, activate schedule and collect real T1/T2 for SP-046.

The 30/11 checklist below is historical. Candidate schema v6 is a proposal, not an assigned production slot.

Base: `81b46d03dd60f341b9440984cac7f969d0866096`; branch `feat/sp-045-production-snapshots`.

- [x] Verify main, existing contracts, Channel/disconnect and historical worktrees.
- [x] Implement Room entities/DAO/store candidate; preserve production v4 until Đạt supplies a slot.
- [x] Bind follower through scoped Channel credentials; keep POST disabled without production ownership/grants.
- [x] Prepare default conditional wiring, retirement cancellation/cleanup and daily collection entry point.
- [x] Verify Room restart, constraints, rollback, read boundaries and regression; run Android gates/validators.
- [x] Update evidence, manifests, handoff and local plans with actual results and remaining gates.

Live collection depends on Minh's app Channel/grant and the production schema slot. No synthetic T1/T2.

Code `23cf3c6`; evidence `docs/sp-045-production-continuation-2026-11-30.md`. Production registration,
API23/36 migration, actual default collection and T1/T2 remain pending; completed boxes cover only the independent work authorized for this session.
