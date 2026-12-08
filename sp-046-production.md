**Publication update:** source commit **37055c1b5929a308a26fbd235b471f2a0b4f138e** now pins the tested Android tree. User authorized push and short review comments; CI for the new PR head must be read separately. Capture-time manifests/results remain historical evidence.

# Current local checklist · 08/12/2026

- [x] Verify ACK 7→8 after main v7 SHA; do not activate production migration while gate is closed.
- [x] Compile/test candidate durable planner, exact subject refs, shared store/collector and callable lifecycle/retention.
- [x] New build/JVM 735/lint 0 errors, API23/API36 each27+6 and analytics75.
- [x] Source overlay/patch, evidence, live NOT_RUN, consumer contract and unsent PR/handoff drafts.
- [ ] WAIT_MAIN_V7_SHA: rebase onto exact v7 main, register7→8/export v8 and wire production adapters.
- [ ] Verify production fresh/all 1–7→8 and new consumer binding; authorized real T1/T2 reconciliation.

[Evidence](docs/sp-046-preparation-2026-12-08.md). Earlier combined-slot statements below are historical.

---

# SP-046 production continuation · 01/12/2026

Base fetched/remote verified: `8f1438f8a1a861d5bfd79a92b260ddc2e581ede5`.
Isolated branch `feat/sp-046-production-projection`; existing worktrees untouched.

- [x] Read CONTRIBUTING, TV4 brief, analytics/Room contracts and SP-041/045/047 handoffs.
- [x] Compare SP-045 candidate `bfa61be799ef96a1c4543c50c407d470c8405c94`; production Snapshot tables/slot absent on main v5.
- [x] Implement a frozen durable query commit, exact input references, replay and consistent readback.
- [x] Map Snapshot history and current PublishedPost metadata; expose SP-045 collection boundary without another provider collector.
- [x] Verify projection Room rollback/reopen, scope publication, partial/error and repository/consumer regression (735 JVM; 18 device invocation/API23/API36).
- [x] Update manifests/handoffs and both supplied plans with measured results and remaining gates.

Production enablement requires Đạt/Thiện to assign the shared Snapshot/projection schema slot and SP-045 to deliver its production DAO/collector. Never register another runtime database or use RAM as production. Live reconciliation remains NOT_RUN until a real compatible pair is delivered.
