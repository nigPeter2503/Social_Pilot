# SP-056 validator maintenance, 26 December 2026

Input PR #153 `d86c6dcf568c012b1fbc9f304fe28e1d333c71dd`; current integration base
`5937170f0559de1a9cea0ec925ec21c55da8b301` (released Room v11). This is validator
maintenance, not a new acceptance run or a new numbered evidence entry.

Baseline: all seven 18 December validators failed assertions on the current checkout;
owner-qa failed `duplicate evidence ID E091`; inbox-send passed CRLF but its captured
hashes depend on that checkout convention. Full diagnostic output is retained locally
in `D:/CNTT/mobile/tmp/tv4-current-evidence-baseline.json`.

- Seven scripts now explicitly report `HISTORICAL_NOT_RUN`, with original source SHAs
  and all assertions preserved. They do not report a current-head PASS. See
  [historical-source instructions](../sp-056-validator-history.md).
- E091–E094 remain the canonical definitions in the owner-qa supplement. References
  in later README/review/timeline captures are no longer counted as definitions.
  Definitions in other evidence arrays and duplicates within the packet still fail.
- E101 receipt and raw logs are unchanged. Separate metadata pins original Git blob
  bytes at `92a3014a7a5ebbe27cf1c114c61fcf6866aad8d8`. Only the two named UTF-8 text
  logs permit complete LF or CRLF checkout forms. Real content edits fail; binary/raw
  material elsewhere is not normalized.

Actual checks: `node docs/verify-sp-056.cjs`, owner-qa `verify.cjs`, inbox-send
`verify.cjs`, `node docs/test-sp056-validator-portability.cjs`, and `git diff --check`
PASS. Portability regression uses copied LF/CRLF fixtures, verifies both pass, verifies
real edits fail in both, verifies a true duplicate definition fails and references
pass, and checks seven explicit historical statuses. No historical Android/device
execution was repeated or reattributed. No Android/backend product changes in this
maintenance delta; main v11 integration is tracked separately.

Matrix unchanged: 44 required = 33B+11N; 2 optional separate; 0 accepted, 19 partial,
5 blocked, 20 undetermined. RC null, unlocked, Auto OFF. Minh/Thiện review the new
documentation/validator head; approval of an older head does not apply automatically.
