# SP-045 continuous clone preflight · 10/12/2026

Owner: Tô Lãng Nghị (TV4). This is a 0-Meta-GET preflight for [Issue #47](https://github.com/nigPeter2503/Social_Pilot/issues/47), Facebook Page and Instagram Professional only. The proposed owner/POST live session has **0 GET approved and 0 used**.

## Source and clone

The starting branch and remote [PR #119](https://github.com/nigPeter2503/Social_Pilot/pull/119) were `291d53878fe75ca608aca53d41faeb6c443f1252`; the prior tested source was `8086308e0bb2525298d5df681ed4fc20c3654d06`. Main remains `b5dc95fee71c52e07222c64a8a8c05cc401e19b1`/AppDatabase v6. The only new code changes the isolated `postPrepare` report: it checks the current credential against each Channel's platform, account type, provider account ID and Graph version, then records a non-secret grant identity digest. The proxy probe also records only the exception class.

The original `Pixel_9.avd` userdata was 9,702,211,584 bytes with SHA-256 `D38F10A6082D61C4ABBB2E415071CED4E221DEEB25CA5FE3F007695874E970F5` and unchanged mtime `2026-12-09T10:44:22.921436Z` before and after cloning. One persistent clone, `SP045_Live`, is under `D:\CNTT\mobile\SP045-Live-AVD`; no source snapshot was copied. ACL readback on the clone directory, AVD directory and userdata permits only the current user and SYSTEM. The original AVD was not booted or written.

The clone installed `com.socialpilot.app.manualqa` and its isolated test APK with the same signer certificate (`f51587a9…4b3332d`), preserving the installed data. App APK SHA-256: `323242EFB9ACE5E41809E27EB24FACB50EF515621211344CCF21C6A0A884E7D0`; final manualqa test APK SHA-256: `A0457481F771B75174FD5DFFC254ADC5D6B4252D610A3DD7780642439AA99F6F`. The harness file SHA-256 is `A7AE4CD674DB517866B69F24E8BD4C5C05A86D0EF320CEB2D30A4EE6C257C69C`.

The final offline command under JDK 21 and the installed Android SDK was `gradlew.bat --offline --no-daemon --max-workers=1 -Dorg.gradle.jvmargs=-Xmx512m -Dfile.encoding=UTF-8 :app:assembleDebug :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest`: **PASS**, JVM **774/774 in 53 suites**, lint **0 errors/74 warnings**, app/test APK PASS. [Build log](evidence/sp-045/continuation-2026-12-10/live-clone-build.txt). Facebook 55 fixture checks, Instagram fixture/API, Draft and schema validators PASS, all simulated. API 23/36 on this source remain NOT_RUN because those images are absent.

After the clone and builds, D had about 19.39 GiB free and C about 4.86 GiB. The existing D clone has room for the planned session. API 23/36 images would need separate storage and download estimates before installation; none were installed.

## Local readback

`inventory` ran before Room opened: database v6, both Channels connected at revision 1/v27.0 with readable credentials, and 0 pending publish jobs. `postPrepare` used the production builder to migrate v6→v7. All **14/14 v6 root counts** survived, including 1 Facebook PublishedPost and 0 Instagram PublishedPost. It confirmed provider account `17841459976957663` for the Instagram Channel `38f06776-583a-44d1-8c70-1ef90b264a90`; grant digest `210863fc…d31082e`. Facebook account was `1427548503779474`, grant digest `f3fc29dc…70ee18b`. Both credential checks returned SUCCESS. The builder reopened v7 twice before and after emulator restart: 0 snapshots and 0 attempts for each Channel; 0 provider requests. The same clone retains v7 for a later approved owner→verify→T1→T2 session.

The current Instagram scopes include `instagram_basic` and `instagram_manage_insights`; Facebook has `pages_read_engagement` and `pages_read_user_content`. Effective credential expiry readback was `1804000084000` ms for Instagram and `1804000072000` ms for Facebook, both later than the preflight. The baseline inventory APK, migration/reopen APK and final diagnostic APK have separate hashes in the machine evidence. The final APK completed **5/5 focused invocations**; the earlier inventory and migration invocations are not added to that count.

## Proxy audit

Android selected `10.0.2.2:18888`. With the host listener closed, `https://sp045-probe.invalid/` failed with `ConnectException`; admitted/network/sent counters were **1/0/0**. With a host listener that rejects every connection with 403, it observed **one CONNECT to the probe**, 0 Graph CONNECTs, and 9 other background connections, all rejected. The probe failed with `IOException`, counters **1/0/0**. The host gate is closed again. This proves the probe's fail-closed route. It does not prove control of all app IO. A fresh audit and exact one-request allowlist are required immediately before each newly approved Meta phase.

## Remaining gate

POST owner import, capability verify, T1 and T2 are **NOT_RUN**. No local Instagram PublishedPost root has been created, no `AVAILABLE` metric decision or sample has been minted, and media remains `UNVERIFIED_CALLER_INPUT`. API 23/36 images and full UI tests remain unavailable on this host. The four proposed GETs, exact URLs and stop conditions are in [the continuation](sp-045-continuation-2026-12-10.md); each phase needs fresh user approval. PR #119 still needs Channel/OAuth consumer review and two human approvals. [Filtered machine evidence](evidence/sp-045/continuation-2026-12-10/live-clone-preflight.json) records the readback without tokens, Authorization headers or raw database data.
