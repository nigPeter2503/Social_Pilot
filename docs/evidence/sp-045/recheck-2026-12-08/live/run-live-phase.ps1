param(
    [ValidateSet('verify','collect','readback')][string]$Phase,
    [ValidateSet('FACEBOOK','INSTAGRAM')][string]$Platform,
    [ValidatePattern('^[A-Za-z0-9_-]{1,40}$')][string]$Label = 'VERIFY'
)
$ErrorActionPreference='Stop'
$adb='C:\Users\ASUS\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$package='com.socialpilot.app.manualqa'
$root=$PSScriptRoot
$evidence='D:\CNTT\mobile\Social_Pilot-SP045-production\docs\evidence\sp-045\recheck-2026-12-08\live'
$scope=@(Get-Content "$root/approved-scope.json" -Raw|ConvertFrom-Json) | Where-Object platform -eq $Platform
if(@($scope).Count -ne 1){throw 'Exactly one approved current-install scope required'}
$nonce=[guid]::NewGuid().ToString('N')
$name="$Platform-$Phase-$Label"
$out="$evidence/$name.txt"
$err="$root/$name.err"
function Gate([bool]$Armed){
    $value=@{armed=$Armed;nonce=$nonce;channelId=$scope.channelId;revision=$scope.revision;apiVersion=$scope.apiVersion;limit=1;expiresAt=([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()+30000)}
    [IO.File]::WriteAllText("$root/wire-gate.next",($value|ConvertTo-Json -Compress))
    Move-Item -LiteralPath "$root/wire-gate.next" -Destination "$root/wire-gate.json" -Force
}
Gate $false
& $adb -s emulator-5554 shell am force-stop $package | Out-Null
& $adb -s emulator-5554 shell am force-stop "$package.test" | Out-Null
$arguments=@('-s','emulator-5554','shell','am','instrument','-w','-r','-e','class','com.socialpilot.app.core.MetricLiveInstrumentedTest',
    '-e','sp045Live','true','-e','metricPhase',$Phase,'-e','metricChannel',$scope.channelId,'-e','metricLabel',$Label)
if($Phase -ne 'readback'){$arguments+=@('-e','metricRequestBudget','1','-e','metricWireNonce',$nonce)}
$arguments+="$package.test/com.socialpilot.app.core.MetricLiveRunner"
$process=Start-Process -FilePath $adb -ArgumentList $arguments -WindowStyle Hidden -PassThru -RedirectStandardOutput $out -RedirectStandardError $err
try {
    if($Phase -ne 'readback'){
        $ready=$null
        $deadline=[DateTime]::UtcNow.AddSeconds(45)
        while([DateTime]::UtcNow -lt $deadline -and !$process.HasExited){
            $raw=(& $adb -s emulator-5554 shell run-as $package cat files/sp045-wire-ready.json 2>$null) -join ''
            try{$candidate=$raw|ConvertFrom-Json;if($candidate.nonce -eq $nonce){$ready=$candidate;break}}catch{}
            Start-Sleep -Milliseconds 250
        }
        if(!$ready -or $ready.channelId -ne $scope.channelId -or $ready.revision -ne $scope.revision -or $ready.limit -ne 1 -or
            $ready.startup -ne 'ISOLATED_APPLICATION_IN_MEMORY_WORKMANAGER'){throw 'No matching isolated ready receipt; proxy remains closed'}
        $ready|ConvertTo-Json|Set-Content "$evidence/$name-ready.json"
        Gate $true
        & $adb -s emulator-5554 shell run-as $package touch "files/sp045-wire-arm-$nonce" | Out-Null
        if($LASTEXITCODE){throw 'Cannot arm isolated invocation'}
    }
    if(!$process.WaitForExit(40000)){throw 'Instrumentation timeout'}
    Gate $false
    $log=Get-Content $out -Raw
    if($log -notmatch 'OK \(1 test\)' -or $log -match 'FAILURES!!!|Process crashed|INSTRUMENTATION_FAILED'){throw "Instrumentation failed: $name"}
    $raw=(& $adb -s emulator-5554 shell run-as $package cat files/sp045-live-report.json) -join ''
    if($LASTEXITCODE){throw 'Cannot read current report'}
    $report=$raw|ConvertFrom-Json
    if($report.phase -ne $Phase -or $report.channelId -ne $scope.channelId -or $report.revision -ne $scope.revision){throw 'Report scope mismatch'}
    if($report.sentRequests -gt 1 -or $report.networkAttempts -gt 1 -or $report.admittedOperations -gt 1){throw 'Budget invariant violated'}
    if($raw -match '"(?:accessToken|refreshToken|Authorization|cursor|tokenReference)"'){throw 'Forbidden report field'}
    [IO.File]::WriteAllText("$evidence/$name.json",$raw)
    $report|Select-Object phase,status,verified,adapterStatus,collectionState,providerOperations,admittedOperations,networkAttempts,sentRequests,measurementSaved,collectionId,snapshotId,collectionStartedAt,pid|ConvertTo-Json
} finally {
    Gate $false
    & $adb -s emulator-5554 shell am force-stop $package | Out-Null
    & $adb -s emulator-5554 shell am force-stop "$package.test" | Out-Null
    if(!$process.HasExited){Stop-Process -Id $process.Id -Force}
}
