param([ValidateSet('M1','F1','I1','F2','I2','F3','I3')][string]$Phase)
$ErrorActionPreference='Stop'
$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe'
$package='com.socialpilot.app.manualqa'
$channel=if($Phase.StartsWith('F')){'177aaa57-8803-4f30-ae25-68f82da5a07b'}else{'38f06776-583a-44d1-8c70-1ef90b264a90'}
$evidence='D:/CNTT/mobile/Social_Pilot-SP045-production/docs/evidence/sp-045/seven-get-resume-2026-12-11'
$phaseMap=@{M1='metadata';F1='verify';I1='verify';F2='collect';I2='collect';F3='collect';I3='collect'}
$account=if($Phase.StartsWith('F')){'1427548503779474'}else{'17841459976957663'}
$url=if($Phase -eq 'M1'){'https://graph.facebook.com/v27.0/18111630677338097?fields=id%2Cowner%7Bid%7D%2Cmedia_type%2Cmedia_product_type'}else{"https://graph.facebook.com/v27.0/$account`?fields=id%2Cfollowers_count"}
& "$PSScriptRoot/local.ps1" -Phase postPrepare -Name "$Phase-preflight" | Out-Null
$pre=Get-Content "$PSScriptRoot/$Phase-preflight.json" -Raw | ConvertFrom-Json
$baseline=Get-Content "$PSScriptRoot/old-grants.json" -Raw | ConvertFrom-Json
if(($pre.currentGrants|ConvertTo-Json -Compress) -ne ($baseline.currentGrants|ConvertTo-Json -Compress) -or ($pre.rootCountsAfter|ConvertTo-Json -Compress) -ne ($baseline.rootCountsAfter|ConvertTo-Json -Compress)){throw 'Current grant/root mismatch STOP'}
& $adb -s emulator-5592 shell run-as $package rm -f files/sp045-live-report.json
if(Test-Path "$evidence/$Phase.json"){throw 'Phase already executed; no retry'}
$nonce=[guid]::NewGuid().ToString('N')
$argsList=@('-s','emulator-5592','shell','am','instrument','-w','-r','-e','class','com.socialpilot.app.core.MetricLiveInstrumentedTest','-e','sp045Live','true','-e','metricPhase',$phaseMap[$Phase],'-e','metricChannel',$channel,'-e','metricRequestBudget','1','-e','metricWireNonce',$nonce,'-e','metricLabel',"RESUME_20261211_$Phase","$package.test/com.socialpilot.app.core.MetricLiveRunner")
$process=Start-Process $adb -ArgumentList $argsList -WindowStyle Hidden -PassThru -RedirectStandardOutput "$evidence/$Phase-instrumentation.txt" -RedirectStandardError "$PSScriptRoot/$Phase.err"
try {
 $ready=$null;$deadline=[DateTime]::UtcNow.AddSeconds(40)
 while([DateTime]::UtcNow -lt $deadline -and !$process.HasExited){
  $raw=(& $adb -s emulator-5592 shell run-as $package cat files/sp045-wire-ready.json 2>$null)-join ''
  try{$candidate=$raw|ConvertFrom-Json;if($candidate.nonce -eq $nonce){$ready=$candidate;break}}catch{}
  Start-Sleep -Milliseconds 250
 }
 if(!$ready -or $ready.phase -ne $phaseMap[$Phase] -or $ready.channelId -ne $channel -or $ready.revision -ne 1 -or $ready.limit -ne 1 -or $ready.startup -ne 'ISOLATED_APPLICATION_IN_MEMORY_WORKMANAGER'){throw 'Ready receipt mismatch'}
 [IO.File]::WriteAllText("$evidence/$Phase-ready.json",($ready|ConvertTo-Json)+"`n")
 $arm=@{phase=$Phase;url=$url;nonce=$nonce;limit=1;expiresAt=([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()+30000)}
 [IO.File]::WriteAllText("$PSScriptRoot/arm.json",($arm|ConvertTo-Json -Compress))
 & $adb -s emulator-5592 shell run-as $package touch "files/sp045-wire-arm-$nonce"
 if($LASTEXITCODE){throw 'Arm failed'}
 if(!$process.WaitForExit(40000)){throw 'Instrumentation timeout'}
 [IO.File]::WriteAllText("$PSScriptRoot/arm.json",'{}')
 $log=Get-Content "$evidence/$Phase-instrumentation.txt" -Raw
 if($log -notmatch 'OK \(1 test\)' -or $log -match 'FAILURES!!!|Process crashed|INSTRUMENTATION_FAILED'){throw 'Instrumentation failed'}
 $raw=(& $adb -s emulator-5592 shell run-as $package cat files/sp045-live-report.json)-join ''
 if($LASTEXITCODE){throw 'Readback failed'}
 $report=$raw|ConvertFrom-Json
 if($report.pid -ne $ready.pid -or $report.phase -ne $phaseMap[$Phase] -or $report.channelId -ne $channel -or $report.revision -ne 1){throw 'Report mismatch'}
 if($raw -match '"(?:accessToken|refreshToken|Authorization|cursor|tokenReference)"'){throw 'Forbidden field'}
 [IO.File]::WriteAllText("$evidence/$Phase.json",$raw+"`n")
 $raw
 if($report.admittedOperations -ne 1 -or $report.networkAttempts -ne 1 -or $report.sentRequests -ne 1){throw 'Abnormal counters: STOP'}
 if($Phase -eq 'M1' -and $report.status -ne 'EXACT_MEDIA_OWNER_TYPE_READBACK'){throw 'Metadata failure STOP'}
 if($phaseMap[$Phase] -eq 'verify' -and (!$report.verified -or $report.adapterStatus -ne 'SUCCESS')){throw 'Provider verification failed STOP'}
 if($phaseMap[$Phase] -eq 'collect' -and (!$report.measurementSaved -or @($report.attempts|Where-Object status -ne SUCCESS).Count -gt 0 -or $report.attempts.Count -ne 1 -or $report.samples.Count -ne 1)){throw 'Collection missing/unavailable STOP'}
 $ledger=@(Get-Content "$PSScriptRoot/ledger.json" -Raw|ConvertFrom-Json)
 if(@($ledger|Where-Object phase -eq $Phase).Count -ne 1){throw 'Host ledger mismatch: STOP'}
} finally {
 [IO.File]::WriteAllText("$PSScriptRoot/arm.json",'{}')
 & $adb -s emulator-5592 shell am force-stop $package
 & $adb -s emulator-5592 shell am force-stop "$package.test"
 if(!$process.HasExited){Stop-Process -Id $process.Id -Force}
 Copy-Item -LiteralPath "$PSScriptRoot/audit.jsonl" -Destination "$evidence/host-audit.jsonl" -Force
 if(Test-Path "$PSScriptRoot/ledger.json"){Copy-Item -LiteralPath "$PSScriptRoot/ledger.json" -Destination "$evidence/host-ledger.json" -Force}
}
