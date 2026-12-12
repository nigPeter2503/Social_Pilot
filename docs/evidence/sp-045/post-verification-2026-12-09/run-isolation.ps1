param([ValidateSet('emulator-5590','emulator-5582')][string]$Serial)
$ErrorActionPreference='Stop'
$adb='C:\Users\ASUS\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$api=((& $adb -s $Serial shell getprop ro.build.version.sdk)-join '').Trim()
if(($Serial -eq 'emulator-5590' -and $api -ne '23') -or ($Serial -eq 'emulator-5582' -and $api -ne '36')){throw 'Unexpected API'}
function Instrument([string]$Method,[string]$Runner,[string]$Log,[switch]$Inventory){
    $invocationArguments=@('shell','am','instrument','-w','-r','-e','class',$Method)
    if($Inventory){$invocationArguments+=@('-e','sp045Live','true','-e','metricPhase','inventory')}else{$invocationArguments+=@('-e','sp045QaIsolation','true')}
    $invocationArguments+="com.socialpilot.app.test/$Runner"
    & $adb -s $Serial @invocationArguments *> $Log
    if((Get-Content $Log -Raw) -notmatch 'OK \(1 test\)' -or (Get-Content $Log -Raw) -match 'FAILURES!!!|Process crashed'){throw "Failed $Log"}
}
$normal='androidx.test.runner.AndroidJUnitRunner'
$isolated='com.socialpilot.app.core.MetricLiveRunner'
$test='com.socialpilot.app.core.MetricStartupIsolationDeviceTest'
& $adb -s $Serial shell am force-stop com.socialpilot.app
& $adb -s $Serial install -r D:/CNTT/mobile/tmp/sp045-post-verification/normal-test.apk | Out-Null
if($LASTEXITCODE){throw 'Current normal test install failed'}
Instrument "$test#seed" $normal "$PSScriptRoot/startup-seed-api$api.txt"
& $adb -s $Serial shell am force-stop com.socialpilot.app
$algorithm=if($api -eq '23'){'md5sum'}else{'sha256sum'}
$files=@('databases/socialpilot.db','databases/socialpilot.db-wal','no_backup/androidx.work.workdb','no_backup/androidx.work.workdb-wal')
$before=(& $adb -s $Serial shell run-as com.socialpilot.app /system/bin/toybox $algorithm @files)-join "`n"
if($LASTEXITCODE -ne 0 -or @($before -split "`n"|Where-Object {$_ -match '^[a-f0-9]{32,64}\s'}).Count -ne 4){throw 'Four database checksums required'}
$before|Set-Content "$PSScriptRoot/startup-before-api$api.txt"
& $adb -s $Serial install -r D:/CNTT/mobile/tmp/sp045-post-verification/isolated-test.apk | Out-Null
if($LASTEXITCODE){throw 'Isolated test install failed'}
Instrument "$test#inspect" $isolated "$PSScriptRoot/startup-inspect-api$api.txt"
& $adb -s $Serial shell am force-stop com.socialpilot.app
$after=(& $adb -s $Serial shell run-as com.socialpilot.app /system/bin/toybox $algorithm @files)-join "`n"
$after|Set-Content "$PSScriptRoot/startup-after-api$api.txt"
if($before -cne $after){throw 'Persistent app/WorkManager files changed during isolated startup'}
Instrument 'com.socialpilot.app.core.MetricInventoryInstrumentedTest' $isolated "$PSScriptRoot/inventory-qa-api$api.txt" -Inventory
& $adb -s $Serial shell run-as com.socialpilot.app cat files/sp045-live-report.json | Set-Content "$PSScriptRoot/inventory-qa-api$api.json"
$inventory=Get-Content "$PSScriptRoot/inventory-qa-api$api.json" -Raw|ConvertFrom-Json
if($inventory.pendingPublishJobs -ne 1 -or $inventory.sentRequests -ne 0){throw 'Pending publish/read-only inventory proof missing'}
foreach($phase in @('seed','resume')) {
    & $adb -s $Serial shell am force-stop com.socialpilot.app
    & $adb -s $Serial shell am force-stop com.socialpilot.app.test
    $phaseLog="$PSScriptRoot/post-restart-$phase-api$api.txt"
    & $adb -s $Serial shell am instrument -w -r -e class com.socialpilot.app.data.repository.metrics.PostVerificationDeviceTest#processRestartRestoresOriginalJournal -e postPhase $phase com.socialpilot.app.test/com.socialpilot.app.core.MetricLiveRunner *> $phaseLog
    if((Get-Content $phaseLog -Raw) -notmatch 'OK \(1 test\)' -or (Get-Content $phaseLog -Raw) -match 'FAILURES!!!|Process crashed'){throw "Post restart $phase failed"}
}
& $adb -s $Serial install -r D:/CNTT/mobile/tmp/sp045-post-verification/normal-test.apk | Out-Null
if($LASTEXITCODE){throw 'Normal test install failed'}
Instrument "$test#cleanup" $normal "$PSScriptRoot/startup-cleanup-api$api.txt"
"PASS API$api pending-publish + persistent-WorkManager startup isolation, four DB checksums unchanged, standalone inventory, cleanup (4 invocations)"
