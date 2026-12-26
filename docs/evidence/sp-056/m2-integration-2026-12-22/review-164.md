# Local review #164 · usage reconciliation

Scope: correctness of the delta at `13817fc4c02ca047063a184ad95e71105733cfee`, compared with its parent. Read the PriceSheet producer/consumer boundary, AiUsage constructor, provider-specific reasoning semantics, AiGateway completion and reservation outcome. No GitHub review was submitted.

No blocking defect identified in the changed offline text pricing path. AiUsage.REPORTED guarantees nonnegative input/output/total fields; partial snapshots remain unpriceable. PriceSheet checks cached <= input, checked addition, provider-specific reasoning and exact totals before estimating. OpenAI reasoning remains a subset of output; Gemini thoughts are added once. AiGateway keeps an unpriceable final report UNCERTAIN, rather than settling a guessed zero or releasing the reservation.

Forced probes covered by the PR regressions and the local targeted run: partial usage with otherwise complete fields, reasoning larger than OpenAI output, inconsistent Gemini total, missing/overflow counts, valid Gemini thought totals and uncertain ledger outcome. Validation counts and toolchain are in the adjacent session receipt; fixture rates are not verified production prices.

Sources: [PriceSheet](https://github.com/nigPeter2503/Social_Pilot/blob/13817fc4c02ca047063a184ad95e71105733cfee/android/app/src/main/java/com/socialpilot/app/domain/contract/ai/PriceSheet.java), [ModelPricingTest](https://github.com/nigPeter2503/Social_Pilot/blob/13817fc4c02ca047063a184ad95e71105733cfee/android/app/src/test/java/com/socialpilot/app/domain/contract/ai/ModelPricingTest.java), [AiGatewayTest](https://github.com/nigPeter2503/Social_Pilot/blob/13817fc4c02ca047063a184ad95e71105733cfee/android/app/src/test/java/com/socialpilot/app/data/ai/AiGatewayTest.java).

Executed: 41 targeted JVM tests, zero failures/skips; lint 0 errors/113 warnings, source tree unchanged. Gradle9.3/JDK25 offline; local wrapper8.13 was not used with the incompatible JDK25 environment.

Limit: offline pricing and reservation correctness only. No provider call, account/tier verification, billing acceptance or production signoff. Existing wider migration/release gates are unchanged.
