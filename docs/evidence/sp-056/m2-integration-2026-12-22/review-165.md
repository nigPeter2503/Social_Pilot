# Local review #165 · image token mapping and rounding

Scope: correctness at `1682eb4a5f727ecfdd3f2a851b9e56cc324ddf99`, compared with its parent. Traced OpenAiImageProvider.parse → AiUsage summary → ImageTokenUsage → Response and the offline estimate. No GitHub review was submitted.

No blocking defect identified within the explicit offline scope. Input text/image counts must reconcile exactly with input total; output/overall totals must agree. Ambiguous or partial categories produce no estimate while the valid decoded image remains SUCCEEDED. Subtraction checks use nonnegative bounded long values; estimation uses BigDecimal and a single final ceiling to integer micro-units, with overflow rejected. The unit conversion is consistent: tokens × currency per million yields micro-currency.

Forced probes in the targeted run cover mixed text/image input, explicit output breakdown, fractional/string/unknown categories, contradictory totals, null/negative/overflow rates and a fraction that must round only once. Validation counts and toolchain are in the adjacent session receipt.

Sources: [ImageTokenUsage](https://github.com/nigPeter2503/Social_Pilot/blob/1682eb4a5f727ecfdd3f2a851b9e56cc324ddf99/android/app/src/main/java/com/socialpilot/app/data/ai/image/ImageTokenUsage.java), [parser](https://github.com/nigPeter2503/Social_Pilot/blob/1682eb4a5f727ecfdd3f2a851b9e56cc324ddf99/android/app/src/main/java/com/socialpilot/app/data/ai/image/OpenAiImageProvider.java), [tests](https://github.com/nigPeter2503/Social_Pilot/blob/1682eb4a5f727ecfdd3f2a851b9e56cc324ddf99/android/app/src/test/java/com/socialpilot/app/data/ai/image/ImageTokenUsageTest.java).

Executed: 37 image JVM tests including the two new token tests plus ImageServiceTest and ImageStoreAndProviderTest, zero failures/skips; lint 0 errors/113 warnings. Source tree unchanged; Gradle9.3/JDK25 offline.

Limit: the breakdown is in-memory and the estimator is offline. The PR does not connect token-based production image settlement, verify real rates/tier or authorize image generation. No live API was called.
