param([ValidateSet('PREFLIGHT','READBACK')][string]$Phase='PREFLIGHT',[string]$Name='preflight')
$ErrorActionPreference='Stop';$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe';$pkg='com.socialpilot.app.manualqa'
$avdName=(& $adb -s emulator-5592 emu avd name)-join '';if($avdName -notmatch '^SP045_Live'){throw 'Wrong AVD STOP'}
& $adb -s emulator-5592 shell am force-stop $pkg
& $adb -s emulator-5592 shell am force-stop "$pkg.test"
& $adb -s emulator-5592 shell run-as $pkg rm -f files/sp046-public-share-report.json
& $adb -s emulator-5592 shell am instrument -w -r -e class com.socialpilot.app.core.Sp046PublicShareLiveTest -e sp046PublicShareLive true -e sp046PublicShareApproval SP046_PUBLIC_SHARE_RESUME_20261212_ONE_PLUS8 -e sp046Phase $Phase "$pkg.test/com.socialpilot.app.core.MetricLiveRunner" | Set-Content "$PSScriptRoot/$Name-instrumentation.txt"
$log=Get-Content "$PSScriptRoot/$Name-instrumentation.txt" -Raw
if($log -notmatch 'OK \(1 test\)' -or $log -match 'FAILURES!!!|Process crashed|INSTRUMENTATION_FAILED'){throw 'Local instrumentation failed STOP'}
$raw=(& $adb -s emulator-5592 shell run-as $pkg cat files/sp046-public-share-report.json)-join ''
if($LASTEXITCODE -ne 0){throw 'Fresh local report missing STOP'}
if($raw -match '"(?:accessToken|refreshToken|Authorization|cursor|tokenReference)"'){throw 'Forbidden report field STOP'}
$r=$raw|ConvertFrom-Json
if($r.phase -ne $Phase -or $r.channelId -ne '177aaa57-8803-4f30-ae25-68f82da5a07b' -or $r.sentRequests -ne 0 -or $r.admittedOperations -ne 0 -or $r.networkAttempts -ne 0){throw 'Local report/counter mismatch STOP'}
[IO.File]::WriteAllText("$PSScriptRoot/$Name.json",$raw+"`n",[Text.UTF8Encoding]::new($false))
& $adb -s emulator-5592 shell am force-stop $pkg
@{phase=$r.phase;status=$r.status;ownedTargetStatus=$r.ownedTargetStatus;localPostId=$r.localPostId;schema=$r.inventoryBefore.appDatabaseVersion;sentRequests=0}|ConvertTo-Json
if($r.status -notin @('LOCAL_PREFLIGHT_READY','OWNER_IMPORT_PREFLIGHT_READY')){throw 'Local mismatch STOP'}
