#requires -Version 7.0
param(
    [Parameter(Mandatory)][string]$Sdk,
    [Parameter(Mandatory)][string]$ReportDirectory,
    [string]$Serial = 'emulator-5554'
)
$ErrorActionPreference='Stop'
if($Serial -notmatch '^emulator-\d+$'){throw 'This fixture runner requires an emulator'}
$root=(Resolve-Path "$PSScriptRoot/..").Path
$adb=Join-Path $Sdk 'platform-tools/adb.exe'
$apkRoot=Join-Path $root 'android/app/build/outputs/apk'
$package='com.socialpilot.app.qa.tv4m2'
$runner="$package.test/androidx.test.runner.AndroidJUnitRunner"
$null=New-Item -ItemType Directory -Path $ReportDirectory -Force
function Invoke-Adb([string[]]$Arguments){
    $result=@(& $adb -s $Serial @Arguments 2>&1)
    if($LASTEXITCODE){throw ($result -join "`n")}
    return $result
}
function Run-Case([string]$Name,[string]$Selection,[int]$Expected,[string[]]$Extra=@()){
    $caseArguments=@('shell','am','instrument','-w','-e','class',$Selection)+$Extra+@($runner)
    $log=(Invoke-Adb -Arguments $caseArguments)-join "`n"
    $log|Set-Content (Join-Path $ReportDirectory "$Name.log") -Encoding utf8
    Write-Host $log
    if($log -notmatch "OK \($Expected tests?\)" -or $log -match 'FAILURES!!!|INSTRUMENTATION_FAILED'){
        throw "Fixture failed: $Name"
    }
    return $log
}
$metadata=Get-Content "$apkRoot/debug/output-metadata.json" -Raw|ConvertFrom-Json
if($metadata.applicationId -cne $package){throw 'Refuse to install a non-isolated APK'}
$null=Invoke-Adb -Arguments @('install','-r',"$apkRoot/debug/app-debug.apk")
$null=Invoke-Adb -Arguments @('install','-r',"$apkRoot/androidTest/debug/app-debug-androidTest.apk")
$shared='com.socialpilot.app.feature.SharedReplyBindingDeviceTest'
$null=Run-Case -Name shared -Selection $shared -Expected 14
$classes=@('AutoReplyGateDeviceTest','QuotaStoreDeviceTest','ReplyStoreDeviceTest','ManualAutoClaimRaceDeviceTest')
$expected=0
foreach($class in $classes){
    $file=Join-Path $root "android/app/src/androidTest/java/com/socialpilot/app/feature/$class.java"
    $expected+=[regex]::Matches([IO.File]::ReadAllText($file),'@Test\b').Count
}
$selection=($classes|ForEach-Object {"com.socialpilot.app.feature.$_"})-join ','
$null=Run-Case -Name regression -Selection $selection -Expected $expected
$null=Run-Case -Name https -Selection 'com.socialpilot.app.data.repository.commentai.ReplyHttpIntegrationDeviceTest' -Expected 6
$id='m2-'+[guid]::NewGuid().ToString('N')
$class='com.socialpilot.app.feature.AutoReplyGateProcessDeathTest'
$seed=Run-Case -Name auto-seed -Selection $class -Expected 1 -Extra @('-e','phase','seed','-e','runId',$id)
if($seed -notmatch '(?m)^INSTRUMENTATION_STATUS: qaPid=(\d+)'){throw 'Missing seed PID'}
$seedPid=$Matches[1]
$null=Invoke-Adb -Arguments @('shell','am','force-stop',$package)
$restore=Run-Case -Name auto-recover -Selection $class -Expected 1 -Extra @('-e','phase','recover','-e','runId',$id)
if($restore -notmatch '(?m)^INSTRUMENTATION_STATUS: qaPid=(\d+)'){throw 'Missing restore PID'}
$restorePid=$Matches[1]
if($restorePid -eq $seedPid){throw 'Recovery reused the seed process'}
$receipt=[ordered]@{checkedAt=[DateTimeOffset]::Now.ToString('o');package=$package;serial=$Serial;api=((Invoke-Adb -Arguments @('shell','getprop','ro.build.version.sdk'))-join '').Trim();sharedCases=14;regressionCases=$expected;httpsCases=6;seedCases=1;recoverCases=1;seedPid=$seedPid;restorePid=$restorePid;forceStopBetweenPhases=$true;seedMayAlreadyHaveExitedAfterInstrumentation=$true;appSha256=(Get-FileHash "$apkRoot/debug/app-debug.apk").Hash.ToLowerInvariant();testApkSha256=(Get-FileHash "$apkRoot/androidTest/debug/app-debug-androidTest.apk").Hash.ToLowerInvariant();realMetaCalls=0;realAiCalls=0;productionBinding=$false}
$receipt|ConvertTo-Json -Depth 6|Set-Content (Join-Path $ReportDirectory 'device-receipt.json') -Encoding utf8
Write-Output 'PASS shared binding, regression, HTTPS and two-process auto recovery'
