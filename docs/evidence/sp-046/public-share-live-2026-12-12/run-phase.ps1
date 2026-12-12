param([Parameter(Mandatory)][ValidateSet('PUBLIC_VS','NEW_VR','NEW_VC','NEW_T1R','NEW_T1C','NEW_T1S','NEW_T2R','NEW_T2C','NEW_T2S')][string]$Phase)
$ErrorActionPreference='Stop';$dir=$PSScriptRoot;$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe';$pkg='com.socialpilot.app.manualqa'
$approval=Get-Content "$dir/approval.json" -Raw|ConvertFrom-Json -DateKind String
if($approval.approvalId -ne 'SP046_PUBLIC_SHARE_RESUME_20261212_ONE_PLUS8' -or $approval.priorUsedGet -ne 8 -or $approval.cumulativeCeiling -ne 23){throw 'Approval mismatch STOP'}
$order=@($approval.phases.id);$index=[Array]::IndexOf($order,$Phase)
$ledger=if(Test-Path "$dir/ledger.json"){@(Get-Content "$dir/ledger.json" -Raw|ConvertFrom-Json)}else{@()}
if((Test-Path "$dir/stop.json") -or $ledger.Count -ne $index -or @($ledger|Where-Object phase -eq $Phase).Count -or (Test-Path "$dir/$Phase-intent.json")){throw 'Budget/order/retry mismatch STOP'}
if($index -gt 0){$previous=Get-Content "$dir/$($order[$index-1]).json" -Raw|ConvertFrom-Json;if(!$previous.phasePassed -or $previous.sentRequests -ne 1){throw 'Previous phase failed STOP'}}
$spec=$approval.phases|Where-Object id -eq $Phase;$url=$spec.url
if($index -ge 6){$baseline=Get-Content "$dir/$($spec.baseline).json" -Raw|ConvertFrom-Json;if([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()-$baseline.receivedAt -lt 60000){throw 'T2 too early; no GET started'}}
$null=& "$dir/local.ps1" -Phase postPrepare -Name "$Phase-grant-preflight"
$fresh=Get-Content "$dir/$Phase-grant-preflight.json" -Raw|ConvertFrom-Json
$initial=Get-Content "$dir/baseline-grants.json" -Raw|ConvertFrom-Json
foreach($key in @('currentGrants','channelsAfter','rootCountsAfter')){if(($fresh.$key|ConvertTo-Json -Depth 20 -Compress) -cne ($initial.$key|ConvertTo-Json -Depth 20 -Compress)){throw "Current $key mismatch STOP"}}
$null=& "$dir/local046.ps1" -Phase PREFLIGHT -Name "$Phase-target-preflight"
$target=Get-Content "$dir/$Phase-target-preflight.json" -Raw|ConvertFrom-Json
if($target.ownedTargetStatus -ne 'FOUND' -or $target.localPostId -ne $approval.target.localPostId -or $target.ownershipEvidenceRef -cne (Get-Content "$dir/preflight.json" -Raw|ConvertFrom-Json).ownershipEvidenceRef -or $target.publicShareApproval -ne $approval.approvalId){throw 'Owned target/approval mismatch STOP'}
foreach($old in @('O1','VR','VC','VS','VS2','RESOLVE_L1')){if(!$target.historicalPhaseReceipts.used.$old -or $target.historicalPhaseReceipts.passed.$old -ne ($old -in @('O1','VR','VC'))){throw 'Old receipt changed STOP'}}
for($i=0;$i -lt $order.Count;$i++){$id=$order[$i];$expected=$i -lt $index;if([bool]$target.phaseReceipts.used.$id -ne $expected -or [bool]$target.phaseReceipts.passed.$id -ne $expected){throw 'Follow-up receipt/order mismatch STOP'}}
if($target.currentGrantSha256 -ne $approval.target.grantSha256 -or $target.failedPrerequisites.newVsUsed -ne $true -or $target.failedPrerequisites.newVsPassed -or $target.failedPrerequisites.d1Used -ne $true -or $target.failedPrerequisites.d1Passed -or $target.failedPrerequisites.d1ReceivedAt -ne 1797060381836){throw 'Failed history/current grant mismatch STOP'}
if($Phase -eq 'PUBLIC_VS'){
 $initialRoom=Get-Content "$dir/preflight.json" -Raw|ConvertFrom-Json
 foreach($key in @('inventoryBefore','currentGrantSha256','localRootIdentities','roomHistory','historicalPhaseReceipts','phaseReceipts','failedPrerequisites')){if(($target.$key|ConvertTo-Json -Depth 40 -Compress) -cne ($initialRoom.$key|ConvertTo-Json -Depth 40 -Compress)){throw "Room/receipt $key changed STOP"}}
}
$manifest=Get-Content "$dir/test-manifest.json" -Raw|ConvertFrom-Json
foreach($package in @($pkg,"$pkg.test")){$location=(& $adb -s emulator-5592 shell pm path $package)-join '';if($location -notmatch '^package:(/[^\r\n]+)'){throw 'Package missing STOP'};$sum=(& $adb -s emulator-5592 shell sha256sum $Matches[1].Trim())-join '';$expected=if($package -eq $pkg){$manifest.productionAppSha256}else{$manifest.testApkSha256};if(($sum -split '\s+')[0] -cne $expected){throw 'APK mismatch STOP'}}
$listeners=@(Get-NetTCPConnection -LocalPort 18888 -State Listen -ErrorAction SilentlyContinue);$gateProcessId=[int](Get-Content "$dir/gate.pid" -Raw)
if($listeners.Count -ne 1 -or $listeners[0].OwningProcess -ne $gateProcessId){throw 'Gate listener mismatch STOP'}
if($Phase -eq 'PUBLIC_VS'){
 if([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()-$approval.userUiControl.checkedAt -gt 900000){throw 'UI evidence stale STOP before any GET'}
 Copy-Item "$dir/proxy-result.json" "$dir/proxy-initial-result.json"
 & "$dir/probes.ps1" > "$dir/probes-final-summary.txt"
 if((Get-Content "$dir/proxy-result.json" -Raw|ConvertFrom-Json).status -ne 'PASS_CLOSED_FAIL_CLOSED_OPEN_CONNECT_403'){throw 'Immediate probes failed STOP'}
}
$nonce=[guid]::NewGuid().ToString('N')
@{phase=$Phase;url=$url;nonce=$nonce;priorUsedGet=8;noRetry=$true}|ConvertTo-Json|Set-Content "$dir/$Phase-intent.json"
& $adb -s emulator-5592 shell run-as $pkg rm -f files/sp046-public-share-report.json
$arguments=@('-s','emulator-5592','shell','am','instrument','-w','-r','-e','class','com.socialpilot.app.core.Sp046PublicShareLiveTest','-e','sp046PublicShareLive','true','-e','sp046PublicShareApproval',$approval.approvalId,'-e','sp046Phase',$Phase,'-e','sp046ReleaseExistingEight','true','-e','sp046UiAction',$approval.userUiControl.action,'-e','sp046UiContext',$approval.userUiControl.context,'-e','sp046UiCount',([string]$approval.userUiControl.count),'-e','sp046UiCheckedAt',([string]$approval.userUiControl.checkedAt),'-e','metricRequestBudget','1','-e','metricWireNonce',$nonce,"$pkg.test/com.socialpilot.app.core.MetricLiveRunner")
$process=Start-Process $adb -ArgumentList $arguments -WindowStyle Hidden -PassThru -RedirectStandardOutput "$dir/$Phase-instrumentation.txt" -RedirectStandardError "$dir/$Phase.err"
$phasePassed=$false
try{
 $ready=$null;$deadline=[DateTime]::UtcNow.AddSeconds(40)
 while([DateTime]::UtcNow -lt $deadline -and !$process.HasExited){$raw=(& $adb -s emulator-5592 shell run-as $pkg cat files/sp046-public-share-ready.json 2>$null)-join '';try{$candidate=$raw|ConvertFrom-Json;if($candidate.nonce -eq $nonce){$ready=$candidate;break}}catch{};Start-Sleep -Milliseconds 250}
 if(!$ready -or $ready.phase -ne $Phase -or $ready.localPostId -ne $approval.target.localPostId -or $ready.channelId -ne $approval.target.channelId -or $ready.providerAccountId -ne $approval.target.pageId -or $ready.postId -ne $approval.target.postId -or $ready.revision -ne 1 -or $ready.limit -ne 1 -or $ready.approvedUrl -cne $url -or $ready.publicShareApproval -ne $approval.approvalId -or !$ready.releaseExistingApproved -or $ready.currentGrantSha256 -ne $approval.target.grantSha256 -or $ready.startup -ne 'ISOLATED_APPLICATION_IN_MEMORY_WORKMANAGER'){throw 'Ready/source/target mismatch STOP'}
 [IO.File]::WriteAllText("$dir/$Phase-ready.json",($ready|ConvertTo-Json -Depth 10)+"`n",[Text.UTF8Encoding]::new($false))
 $arm=@{phase=$Phase;url=$url;nonce=$nonce;limit=1;expiresAt=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()+30000}
 [IO.File]::WriteAllText("$dir/arm.json",($arm|ConvertTo-Json -Compress),[Text.UTF8Encoding]::new($false))
 & $adb -s emulator-5592 shell run-as $pkg touch "files/sp046-public-share-arm-$nonce";if($LASTEXITCODE){throw 'Arm delivery failed STOP'}
 if(!$process.WaitForExit(40000)){throw 'Phase timeout STOP; no retry'}
 [IO.File]::WriteAllText("$dir/arm.json",'{}')
 $raw=(& $adb -s emulator-5592 shell run-as $pkg cat files/sp046-public-share-report.json)-join '';if($LASTEXITCODE){throw 'Fresh report missing STOP'}
 if($raw -match '"(?:accessToken|refreshToken|Authorization|cursor|tokenReference)"'){throw 'Forbidden report field STOP'}
 [IO.File]::WriteAllText("$dir/$Phase.json",$raw+"`n",[Text.UTF8Encoding]::new($false));$report=$raw|ConvertFrom-Json
 $log=Get-Content "$dir/$Phase-instrumentation.txt" -Raw
 if($log -notmatch 'OK \(1 test\)' -or $log -match 'FAILURES!!!|Process crashed|INSTRUMENTATION_FAILED'){throw 'Phase instrumentation failed STOP'}
 if($report.pid -ne $ready.pid -or $report.phase -ne $Phase -or $report.approvedUrl -cne $url -or $report.admittedOperations -ne 1 -or $report.networkAttempts -ne 1 -or $report.sentRequests -ne 1){throw 'Phase counter/target anomaly STOP'}
 $after=@(Get-Content "$dir/ledger.json" -Raw|ConvertFrom-Json)
 if($after.Count -ne ($index+1) -or @($after|Where-Object{$_.phase -eq $Phase -and $_.url -ceq $url -and $_.nonce -eq $nonce}).Count -ne 1){throw 'Host ledger mismatch STOP'}
 $events=@(Get-Content "$dir/audit.jsonl"|ForEach-Object{$_|ConvertFrom-Json})
 if(@($events|Where-Object{$_.event -eq 'GRAPH_TLS_RESERVED' -and $_.phase -eq $Phase}).Count -ne 1 -or @($events|Where-Object{$_.event -eq 'UPSTREAM_CONNECTED' -and $_.phase -eq $Phase}).Count -ne 1 -or @($events|Where-Object{$_.event -in @('TLS_DENIED','UPSTREAM_FAILED')}).Count){throw 'Host audit anomaly STOP'}
 @{phase=$Phase;status=$report.status;passed=$report.phasePassed;admitted=$report.admittedOperations;network=$report.networkAttempts;sent=$report.sentRequests;adapterStatus=$report.adapterStatus;missingReasons=$report.missingReasons;shareWireShape=$report.shareWireShape;collectionId=$report.collectionId}|ConvertTo-Json -Depth 6
 if(!$report.phasePassed){throw 'Provider verify/collection failed STOP; no later phase'}
 if($Phase -eq 'PUBLIC_VS' -and (!$report.publicControlWire.positiveControlPassed -or !$report.verified -or $report.adapterStatus -ne 'SUCCESS' -or $report.measurementCreated -or $report.shareWireShape.httpStatus -ne 200 -or $report.shareWireShape.id -ne 'MATCH' -or $report.shareWireShape.errorPresent -or $report.shareWireShape.count -notin @('POSITIVE'))){throw 'NEW_VS missing/invalid metric STOP'}
 $phasePassed=$true
}finally{
 [IO.File]::WriteAllText("$dir/arm.json",'{}')
 & $adb -s emulator-5592 shell am force-stop $pkg
 & $adb -s emulator-5592 shell am force-stop "$pkg.test"
 if(!$process.HasExited){Stop-Process -Id $process.Id -Force}
 if(Test-Path "$dir/audit.jsonl"){Copy-Item "$dir/audit.jsonl" "$dir/host-audit.jsonl" -Force}
 if(Test-Path "$dir/ledger.json"){Copy-Item "$dir/ledger.json" "$dir/host-ledger.json" -Force}
 if(!$phasePassed){Stop-Process -Id $gateProcessId -Force -ErrorAction SilentlyContinue;@{phase=$Phase;status='STOPPED_PHASE_FAILED_NO_RETRY';priorUsed=8;currentUsed=@(Get-Content "$dir/ledger.json" -Raw -ErrorAction SilentlyContinue|ConvertFrom-Json).Count;gateClosed=$true}|ConvertTo-Json|Set-Content "$dir/stop.json"}
}
