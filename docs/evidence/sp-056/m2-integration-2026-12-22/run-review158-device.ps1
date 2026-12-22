param([switch]$SkipRegular)
$ErrorActionPreference='Stop'
$root='D:/CNTT/mobile/tmp/tv4-review-158-20261222'
$out='D:/CNTT/mobile/tmp/tv4-review158-device-results'
$null=New-Item -ItemType Directory $out -Force
$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe'
$package='com.socialpilot.app.qa.tv4rv158'
$runner="$package.test/androidx.test.runner.AndroidJUnitRunner"
$apk="$root/android/app/build/outputs/apk"
$metadata=Get-Content "$apk/debug/output-metadata.json" -Raw|ConvertFrom-Json
if($metadata.applicationId -cne $package){throw 'Refuse ordinary package installation'}
function Invoke-Adb([string[]]$Arguments){$lines=@(& $adb -s emulator-5554 @Arguments 2>&1);if($LASTEXITCODE){throw ($lines-join "`n")};return $lines}
function Run([string]$Name,[string]$Select,[int]$Expected,[string[]]$Extra=@()){
    $arguments=@('shell','am','instrument','-w','-e','class',$Select)+$Extra+@($runner)
    $log=(Invoke-Adb -Arguments $arguments)-join "`n"
    $log|Set-Content "$out/$Name.log" -Encoding utf8
    Write-Host $log
    if($log -notmatch "OK \($Expected tests?\)" -or $log -match 'FAILURES!!!|INSTRUMENTATION_FAILED'){throw "Failed $Name"}
    return $log
}
$null=Invoke-Adb -Arguments @('install','-r',"$apk/debug/app-debug.apk")
$null=Invoke-Adb -Arguments @('install','-r',"$apk/androidTest/debug/app-debug-androidTest.apk")
$class='com.socialpilot.app.data.ai.pipeline.RoomAgentStoreDeviceTest'
$methods=@('guardedClaimAndScopedCleanupSurviveRestart','retryKeepsSeparatePrivateResultsUntilScopedDeletion','sensitiveSourceIsNeverCopiedToAttemptContent','deletionDoesNotReleaseMoneyOrRecreateHistory','sensitiveTextAndSignedLinksCannotBecomeRecoverable','oversizedCheckpointCannotMakeOtherSessionsUnreadable')
$selection=($methods|ForEach-Object {"$class#$_"})-join ','
if(!$SkipRegular){$null=Run -Name history -Select $selection -Expected 6}else{if((Get-Content "$out/history.log" -Raw) -notmatch 'OK \(6 tests\)'){throw 'Missing prior history proof'}}
$fixture=[guid]::NewGuid().ToString()
$seed=Run -Name seed -Select "$class#restoreNeverDispatchesAfterProcessDeath" -Expected 1 -Extra @('-e','agentPhase','seed','-e','agentFixture',$fixture)
if($seed -notmatch 'INSTRUMENTATION_STATUS: agentPid=(\d+)'){throw 'Missing seed PID'}
$seedPid=$Matches[1]
$null=Invoke-Adb -Arguments @('shell','am','force-stop',$package)
$restore=Run -Name recover -Select "$class#restoreNeverDispatchesAfterProcessDeath" -Expected 1 -Extra @('-e','agentPhase','recover','-e','agentFixture',$fixture,'-e','seedPid',$seedPid)
if($restore -notmatch 'INSTRUMENTATION_STATUS: agentPid=(\d+)'){throw 'Missing recovery PID'}
$restorePid=$Matches[1]
if($restorePid -eq $seedPid){throw 'Same recovery process'}
[ordered]@{sourceHead='3d8095f0ba00e214cf505aa9ee512c207ea33a29';package=$package;regularCases=6;seedCases=1;recoverCases=1;seedPid=$seedPid;restorePid=$restorePid;separateProcesses=$true;appSha256=(Get-FileHash "$apk/debug/app-debug.apk").Hash.ToLowerInvariant();testApkSha256=(Get-FileHash "$apk/androidTest/debug/app-debug-androidTest.apk").Hash.ToLowerInvariant();qaInitSha256=(Get-FileHash D:/CNTT/mobile/tmp/tv4-review-qa158.init.gradle).Hash.ToLowerInvariant();limits=@('AgentTestDatabase; no production migration','applicationId changed by external Gradle init only','no live provider or Meta calls','completed seed instrumentation followed by force-stop; not in-flight kill')}|ConvertTo-Json -Depth 6|Set-Content "$out/receipt.json" -Encoding utf8
Write-Output 'PASS six history cases plus two-process recovery'
