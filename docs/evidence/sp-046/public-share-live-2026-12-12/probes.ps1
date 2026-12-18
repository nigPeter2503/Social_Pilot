$ErrorActionPreference='Stop';$dir=$PSScriptRoot;$passed=$false
function Start-DenyListener {
 $process=Start-Process (Get-Command node).Source -ArgumentList "$dir/gate.cjs" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$dir/gate-open.out" -RedirectStandardError "$dir/gate-open.err"
 $deadline=[DateTime]::UtcNow.AddSeconds(8)
 do{Start-Sleep -Milliseconds 200;$listeners=@(Get-NetTCPConnection -LocalPort 18888 -State Listen -ErrorAction SilentlyContinue)}while(!$listeners.Count -and [DateTime]::UtcNow -lt $deadline)
 if($listeners.Count -ne 1 -or $listeners[0].OwningProcess -ne $process.Id){throw 'Open listener identity mismatch STOP'}
 $process.Id|Set-Content "$dir/gate.pid"
}
try{
 if((Get-Content "$dir/arm.json" -Raw).Trim() -ne '{}' -or (Test-Path "$dir/ledger.json")){throw 'Unexpected Graph gate state STOP'}
 $listeners=@(Get-NetTCPConnection -LocalPort 18888 -State Listen -ErrorAction SilentlyContinue)
 $gateProcessId=[int](Get-Content "$dir/gate.pid" -Raw)
 if($listeners.Count -ne 1 -or $listeners[0].OwningProcess -ne $gateProcessId){throw 'Closed probe initial listener mismatch STOP'}
 Stop-Process -Id $gateProcessId -Force
 Start-Sleep -Milliseconds 300
 if(@(Get-NetTCPConnection -LocalPort 18888 -State Listen -ErrorAction SilentlyContinue).Count){throw 'Closed listener still present STOP'}
 $null=& "$dir/local.ps1" -Phase proxyProbe -Name probe-closed
 $closed=Get-Content "$dir/probe-closed.json" -Raw|ConvertFrom-Json
 if($closed.status -ne 'PROXY_PROBE_REJECTED' -or $closed.failureType -ne 'ConnectException' -or $closed.admittedOperations -ne 1 -or $closed.networkAttempts -ne 0 -or $closed.sentRequests -ne 0){throw 'Closed probe/counter anomaly STOP'}
 $lineCount=@(Get-Content "$dir/audit.jsonl").Count
 Start-DenyListener
 $null=& "$dir/local.ps1" -Phase proxyProbe -Name probe-open
 $open=Get-Content "$dir/probe-open.json" -Raw|ConvertFrom-Json
 $audit=@(Get-Content "$dir/audit.jsonl"|Select-Object -Skip $lineCount)
 $audit|Set-Content "$dir/probe-open-host-audit.jsonl"
 $events=@($audit|ForEach-Object {$_|ConvertFrom-Json})
 if($open.status -ne 'PROXY_PROBE_REJECTED' -or $open.admittedOperations -ne 1 -or $open.networkAttempts -ne 0 -or $open.sentRequests -ne 0){throw 'Open probe/counter anomaly STOP'}
 if(@($events|Where-Object {$_.event -eq 'CONNECT_OBSERVED' -and $_.target -eq 'sp045-probe.invalid'}).Count -ne 1 -or @($events|Where-Object {$_.event -eq 'CONNECT_REJECTED_403' -and $_.target -eq 'sp045-probe.invalid'}).Count -ne 1){throw 'Open probe lacks exact host CONNECT and 403 STOP'}
 if(Test-Path "$dir/ledger.json"){throw 'Probe unexpectedly consumed Graph budget STOP'}
 $passed=$true
 @{status='PASS_CLOSED_FAIL_CLOSED_OPEN_CONNECT_403';closed=$closed;open=$open;usedMetaGet=0;wholeAppZeroIoClaim=$false}|ConvertTo-Json -Depth 8|Set-Content "$dir/proxy-result.json"
 Get-Content "$dir/proxy-result.json"
}finally{
 if(!$passed){
  [IO.File]::WriteAllText("$dir/arm.json",'{}')
  $idPath="$dir/gate.pid";if(Test-Path $idPath){$idToStop=[int](Get-Content $idPath -Raw);Stop-Process -Id $idToStop -Force -ErrorAction SilentlyContinue}
  @{status='STOPPED_PROXY_PROBE';usedMetaGet=0;ownerRootImported=$false}|ConvertTo-Json|Set-Content "$dir/stop.json"
 }
}
