# SP-056 historical validators

The seven 18 December scripts are historical, not current-head checks. Default invocation reports HISTORICAL_NOT_RUN; it does not report PASS or replace meaningful assertions. All original assertions remain. To reproduce, create a separate checkout at the source below and run the original script there. Preserve the original checkout byte convention; a historical raw-file hash failure must be investigated, never repaired by rewriting raw evidence. Current checks remain node docs/verify-sp-056.cjs and the affected supplement validators.

| Script | Original source |
|---|---|
| verify-sp056-ci-runtime-20261218.cjs | 58d0e139613faefe255ec9f8de793e23813fa556 |
| verify-sp056-current-composition-20261218.cjs | 808dab6c05c1cd24f96f1c021983bac1b79c9669 |
| verify-sp056-main-sync-20261218.cjs | b79def48722977df3782c35c541ec438f9af8586 |
| verify-sp056-lifecycle-20261218.cjs | d3d6493bb6181bc8ff29c854b053c80f8186cf23 |
| verify-sp056-continue-20261218.cjs | 8852aaca765af506529d5f3549db73d41fc3247d |
| verify-sp056-process-death-20261218.cjs | 6f68ac933b5eff2c0d327d7661285652acd935d5 |
| verify-sp056-handoff-20261218.cjs | fe733a93482484564ff6f1b47b95f193ef75f959 |

E091–E094 are defined by owner-qa-2026-12-19/supplement.json. Their occurrence in README, current timelines and captured GitHub comments is a reference, not a new definition. The owner validator still rejects another definition in another evidence array or a duplicate inside its own packet.

E101 receipt.json retains the original CRLF capture hashes. git-hashes.json separately pins Git blob bytes at the original publication. The validator checks those blobs plus exact LF/CRLF working-copy forms of the two text logs, and rejects real content edits. Binary/raw files are not normalized.

No new acceptance evidence: 44 required (33B + 11N), 2 optional, 0 accepted, 19 partial, 5 blocked, 20 undetermined; RC null and unlocked.
