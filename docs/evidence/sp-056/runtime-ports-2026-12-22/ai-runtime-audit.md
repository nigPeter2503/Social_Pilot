# AI metadata check — 22 December 2026

No inference/provider API, Meta request, reservation or spend. Runtime remains UNVERIFIED for SP-043,
SP-044 and SP-050. Source: M2 continuation `f8ccd529a4048d566d0613ff3816e9a05072d096`.
Registry `android/app/src/main/assets/ai_model_registry.json` still has revision
`2026-11-23-candidates-unverified-image`; all rows UNVERIFIED, price null and capability UNKNOWN.
No registry/config change in this patch. Blob/hash comparison is in `ai-source-audit.json`.

| Model / official source checked today | Public metadata | Effect / owner action |
|---|---|---|
| [GPT-4.1 mini model](https://developers.openai.com/api/docs/models/gpt-4.1-mini) and [deprecations](https://developers.openai.com/api/docs/deprecations) | Text input/output, streaming and structured output listed; Standard uncached USD0.40 input / USD1.60 output per million. Deprecated; schedule lists shutdown 14 January 2027 | Minh's SP-013 choice is not SP-044/050 authorization. Đạt must pin supported exact model/snapshot, project/tier/quota/priceRevision and task permission before enabling; don't auto-switch replacement |
| [Gemini deprecations](https://aistudio.google.com/docs/deprecations#gemini-2.5-flash-models) and [Standard prices](https://aistudio.google.com/docs/pricing#gemini-3.5-flash-lite) | `gemini-2.5-flash` routes to `gemini-3.5-flash-lite` from 1 December 2026. Destination Standard USD0.30 input / USD2.50 output per million, output includes thinking | Existing registry alias can price/log the wrong model. Đạt's reviewed direct-model update and project-specific usage reconciliation are needed. Owner's SP-013 direct-model decision is already received; no repeat budget request |

Illustrative estimate only: 1,024 billable input + 256 billable output tokens, uncached Standard,
no tool/retry/fallback. Round up once per request: OpenAI ceil(1024×0.40+256×1.60)=820 micro-USD;
Gemini ceil(1024×0.30+256×2.50)=948 micro-USD. These limits are assumed test-planning inputs,
not actual usage or a hard provider billing guarantee. A 100-request identical planning batch would
be USD0.082 / USD0.0948 respectively; that does not allocate a budget to any task.

Existing AiGateway/HttpTextProvider route admission through BudgetLedger. BudgetLedger pins the
price revision/currency/day/month at reserve and leaves mismatched settlement held. Gemini final
usage must include the billable thinking category without double counting; partial/inconsistent totals
must retain UNCERTAIN. #164 `13817fc4` contains owner usage fixes; receipt compares that source with
this candidate rather than claiming that the candidate already incorporates all those changes.

Missing runtime receipt: non-secret project identity, exact model/adapter/registry SHA, tier, quota
remaining, current task-specific permit, caps including thinking, sourced priceRevision/currency,
normalized final usage and ledger mapping. Public docs do not verify project entitlement or quota.
Minh/Đạt supply that receipt; Nghị then runs only the specifically authorized evaluation. General
SP-013 budget approval is not reused as permission for SP-044/050. Existing corpus/rubric/smoke IDs
are reused, with no extra canned fixture or paid call to make this audit appear complete.
