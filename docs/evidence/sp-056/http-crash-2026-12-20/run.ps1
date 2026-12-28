$ErrorActionPreference='Stop'
$root='D:/CNTT/mobile';$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe'
$package='com.socialpilot.app.qa.tv4sp043';$runner="$package.test/androidx.test.runner.AndroidJUnitRunner"
$apk="$root/tmp/tv4-room-v8-followup/pr149/android/app/build/outputs/apk"
function Adb([string[]]$arguments){$output=& $adb -s emulator-5554 @arguments;if($LASTEXITCODE){throw 'ADB operation failed'};return $output}
function Run-Test($class,$phase,$expected){
 $output=Adb @('shell','am','instrument','-w','-e','class',$class,'-e','fixturePhase',$phase,$runner)
 $joined=$output -join "`n";$joined|Set-Content -Encoding utf8 "$root/tmp/tv4-e104-$phase.log";Write-Output $joined
 if($joined -notmatch "OK \($expected tests?\)"){throw "Instrumentation failed: $phase"}
}
Adb @('install','-r',"$apk/debug/app-debug.apk");Adb @('install','-r',"$apk/androidTest/debug/app-debug-androidTest.apk");Adb @('shell','pm','clear',$package)
Run-Test 'com.socialpilot.app.ui.inbox.InboxScopeComposerFixtureTest,com.socialpilot.app.ui.inbox.InboxSendReceiptFixtureTest,com.socialpilot.app.feature.ReplyStoreDeviceTest,com.socialpilot.app.ui.inbox.InboxTouchRestoreFixtureTest#touchConfirmationAndReceiptSurviveActivityRecreation,com.socialpilot.app.data.repository.commentai.ReplyHttpIntegrationDeviceTest' 'device' 20
Run-Test 'com.socialpilot.app.ui.inbox.InboxTouchRestoreFixtureTest#processSeed' 'process-seed' 1
Adb @('shell','am','force-stop',$package)
Run-Test 'com.socialpilot.app.ui.inbox.InboxTouchRestoreFixtureTest#processRestore' 'process-restore' 1
$seedArgs=@('-s','emulator-5554','shell','am','instrument','-w','-e','class','com.socialpilot.app.data.repository.commentai.ReplyHttpCrashFixtureTest#seedAcceptedHttpBeforeReceiptCommit','-e','fixturePhase','crash-seed',$runner)
$seedHost=Start-Process $adb -ArgumentList $seedArgs -WindowStyle Hidden -PassThru -RedirectStandardOutput "$root/tmp/tv4-e104-crash-seed.log" -RedirectStandardError "$root/tmp/tv4-e104-crash-seed.err"
$deadline=[DateTime]::UtcNow.AddSeconds(45);$ready=$false
while([DateTime]::UtcNow -lt $deadline){
 & $adb -s emulator-5554 shell run-as $package test -f files/e104-crash-accepted.json 2>$null
 if($LASTEXITCODE -eq 0){$ready=$true;break}
 if($seedHost.HasExited){throw 'Crash seed exited before acceptance barrier'}
 Start-Sleep -Milliseconds 500
}
if(!$ready){Adb @('shell','am','force-stop',$package);throw 'Crash acceptance barrier timed out'}
$accepted=(Adb @('shell','run-as',$package,'cat','files/e104-crash-accepted.json')) -join ''
$proof=$accepted|ConvertFrom-Json
$livePid=((Adb @('shell','pidof',$package)) -join '').Trim()
if($livePid -ne [string]$proof.seedPid -or $seedHost.HasExited -or $proof.receipts -ne 0 -or $proof.state -ne 'DISPATCHING' -or $proof.providerAcceptedId -ne '789'){throw 'Live acceptance barrier proof mismatch'}
$accepted|Set-Content -Encoding utf8 "$root/tmp/tv4-e104-crash-accepted.json"
Adb @('shell','am','force-stop',$package)
if(!$seedHost.WaitForExit(10000)){throw 'Seed host did not exit after force-stop'}
Run-Test 'com.socialpilot.app.data.repository.commentai.ReplyHttpCrashFixtureTest#recoverUnknownInNewProcessWithoutResend' 'crash-restore' 1
$recovery=(Adb @('shell','run-as',$package,'cat','files/e104-crash-recovery.json')) -join ''
$recovery|Set-Content -Encoding utf8 "$root/tmp/tv4-e104-crash-recovery.json"
$r=$recovery|ConvertFrom-Json
if($r.seedPid -ne $proof.seedPid -or $r.restorePid -eq $proof.seedPid -or $r.state -ne 'UNKNOWN' -or !$r.sendDisabled -or $r.resends -ne 0 -or $r.attempts -ne 1 -or $r.receipts -ne 0){throw 'Crash recovery proof mismatch'}
[ordered]@{passed=23;newPassed=7;expectedInterruptedSeeds=1;seedPid=$proof.seedPid;livePidAtKill=$livePid;restorePid=$r.restorePid;forceStoppedAlive=$true;acceptedId='789';receiptBeforeKill=0;recoveredState=$r.state;resends=$r.resends;package=$package;api=37;realMetaCalls=0}|ConvertTo-Json|Tee-Object -FilePath "$root/tmp/tv4-e104-summary.json"
