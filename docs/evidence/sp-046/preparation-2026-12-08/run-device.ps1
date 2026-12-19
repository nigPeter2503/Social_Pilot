param([ValidateSet('emulator-5590','emulator-5582')][string]$Serial)
$ErrorActionPreference = 'Stop'
$adb = 'C:\Users\ASUS\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$repo = (Resolve-Path "$PSScriptRoot/../../../..").Path
$api = ((& $adb -s $Serial shell getprop ro.build.version.sdk) -join '').Trim()
if (($Serial -eq 'emulator-5590' -and $api -ne '23') -or ($Serial -eq 'emulator-5582' -and $api -ne '36')) { throw 'Unexpected QA API' }
$log = "$PSScriptRoot/api$api.txt"
"Serial=$Serial API=$api Candidate=ProjectionPreparationDatabase/private-v1 Production=AppDatabase-v5 Provider=FAKE MetaRequests=0" | Set-Content $log
function AdbCheck([string[]]$Arguments) {
    $output = & $adb -s $Serial @Arguments 2>&1
    $output | Add-Content $log
    if ($LASTEXITCODE -ne 0) { throw "ADB failed: $Arguments" }
    return $output
}
function Instrument([string]$Classes, [string]$Phase = '') {
    $arguments = @('shell','am','instrument','-w','-r','-e','class',$Classes)
    if ($Phase) { $arguments += @('-e','planPhase',$Phase) }
    $arguments += 'com.socialpilot.app.test/androidx.test.runner.AndroidJUnitRunner'
    "COMMAND: adb -s $Serial $arguments" | Add-Content $log
    $result = AdbCheck $arguments
    $joined = $result -join "`n"
    if ($joined -notmatch 'OK \(\d+ tests?\)' -or $joined -match 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed') { throw "Instrumentation failed; see $log" }
    ($joined | Select-String 'OK \(\d+ tests?\)').Matches.Value
}
AdbCheck @('shell','am','force-stop','com.socialpilot.app') | Out-Null
# Isolated disposable QA AVDs only. SP-045's production-v7 verification is already archived;
# #127's unchanged production-v5 APK must start with fresh app data to avoid a downgrade.
AdbCheck @('shell','pm','clear','com.socialpilot.app') | Out-Null
AdbCheck @('install','-r',"$repo/android/app/build/outputs/apk/debug/app-debug.apk") | Out-Null
AdbCheck @('install','-r',"$repo/android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk") | Out-Null
Instrument 'com.socialpilot.app.data.local.analytics.RoomAnalyticsSourceDeviceTest,com.socialpilot.app.data.local.analytics.ProjectionPreparationDeviceTest'
$wifi = ((& $adb -s $Serial shell settings get global wifi_on) -join '').Trim()
$data = ((& $adb -s $Serial shell settings get global mobile_data) -join '').Trim()
try {
    AdbCheck @('shell','svc','wifi','disable') | Out-Null
    AdbCheck @('shell','svc','data','disable') | Out-Null
    $offline = $false
    for ($i=0; $i -lt 15; $i++) {
        $connectivity = (& $adb -s $Serial shell dumpsys connectivity) -join "`n"
        if ($connectivity -match 'Active default network: none') { $offline = $true; break }
        Start-Sleep -Seconds 1
    }
    $connectivity | Set-Content "$PSScriptRoot/api$api-offline-connectivity.txt"
    if (!$offline) { throw 'Offline state not confirmed' }
    Instrument 'com.socialpilot.app.data.local.analytics.ProjectionProcessDeathDeviceTest#seed'
    AdbCheck @('shell','am','force-stop','com.socialpilot.app') | Out-Null
    AdbCheck @('shell','am','force-stop','com.socialpilot.app.test') | Out-Null
    Instrument 'com.socialpilot.app.data.local.analytics.ProjectionProcessDeathDeviceTest#read'
    foreach($method in @('offlineProcessDeathKeepsFrozenRequestUuidAndExactInputIds','pendingFrozenPlanSurvivesProcessDeathBeforeFirstExecution')) {
        Instrument "com.socialpilot.app.data.local.analytics.ProjectionPreparationDeviceTest#$method" 'queue'
        AdbCheck @('shell','am','force-stop','com.socialpilot.app') | Out-Null
        AdbCheck @('shell','am','force-stop','com.socialpilot.app.test') | Out-Null
        Instrument "com.socialpilot.app.data.local.analytics.ProjectionPreparationDeviceTest#$method" 'resume'
    }
} finally {
    $wifiAction = if ($wifi -eq '1') { 'enable' } else { 'disable' }
    $dataAction = if ($data -eq '1') { 'enable' } else { 'disable' }
    AdbCheck @('shell','svc','wifi',$wifiAction) | Out-Null
    AdbCheck @('shell','svc','data',$dataAction) | Out-Null
}
"PASS $Serial API$api" | Add-Content $log
"PASS $Serial API$api"
