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
