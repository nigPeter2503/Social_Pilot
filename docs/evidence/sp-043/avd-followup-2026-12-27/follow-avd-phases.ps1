$qaRoot = 'D:\CNTT\mobile'
. "$qaRoot/tmp/follow-avd-tests.ps1" -DefinitionsOnly
$qaPrior = Get-Content -LiteralPath "$qaEvidence/receipt.json" -Raw | ConvertFrom-Json
Copy-Item -LiteralPath "$qaEvidence/receipt.json" -Destination "$qaEvidence/runner-pid-parse-attempt.json"
Copy-Item -LiteralPath "$qaEvidence/167-auto-seed.log" -Destination "$qaEvidence/initial-167-auto-seed.log"
$script:qaApi = (Invoke-QAAdb @('shell','getprop','ro.build.version.sdk')).Trim()
foreach ($qaOldCase in $qaPrior.cases) { if ($qaOldCase.name -ne '167-auto-seed') { $qaResults.Add($qaOldCase) } }
$qaSource167 = '03d2c4c2a81bd985f4cf0fa96865435a452a8c18'
$qaPackage167 = 'com.socialpilot.app.qa.minhsync'
$qaRunId = 'follow-' + [guid]::NewGuid().ToString('N')
$qaAutoClass = 'com.socialpilot.app.feature.AutoReplyGateProcessDeathTest'
$qaSeed = Run-QACase '167-auto-seed' $qaPackage167 $qaSource167 $qaAutoClass 1 @('-e','phase','seed','-e','runId',$qaRunId)
if ($qaSeed -notmatch 'INSTRUMENTATION_STATUS: qaPid=(\d+)') { throw 'Missing auto seed PID' }
$qaSeedPid = $Matches[1]
$null = Invoke-QAAdb @('shell','am','force-stop',$qaPackage167)
$qaRecovered = Run-QACase '167-auto-recover' $qaPackage167 $qaSource167 $qaAutoClass 1 @('-e','phase','recover','-e','runId',$qaRunId)
if ($qaRecovered -notmatch 'INSTRUMENTATION_STATUS: qaPid=(\d+)') { throw 'Missing auto recover PID' }
$qaRecoveredPid = $Matches[1]
if ($qaSeedPid -eq $qaRecoveredPid) { throw 'Auto recovery reused seed PID' }
Write-Host "Auto seed/recover PID $qaSeedPid -> $qaRecoveredPid"
$qaKeyClass = 'com.socialpilot.app.data.security.AndroidReplyKeyProcessDeathTest'
$qaKeySeed = Run-QACase '167-key-seed' $qaPackage167 $qaSource167 "$qaKeyClass#seed" 1 @('-e','replyKeyPhase','seed')
if ($qaKeySeed -notmatch 'QA_REPLY_KEY_SEED_PID=(\d+)') { throw 'Missing key seed PID' }
$qaKeySeedPid = $Matches[1]
$null = Invoke-QAAdb @('shell','am','force-stop',$qaPackage167)
$qaKeyRecover = Run-QACase '167-key-recover' $qaPackage167 $qaSource167 "$qaKeyClass#recover" 1 @('-e','replyKeyPhase','recover')
if ($qaKeyRecover -notmatch 'QA_REPLY_KEY_RECOVER_PID=(\d+)') { throw 'Missing key recover PID' }
$qaKeyRecoverPid = $Matches[1]
if ($qaKeySeedPid -eq $qaKeyRecoverPid) { throw 'Key recovery reused seed PID' }
Write-Host "Key seed/recover PID $qaKeySeedPid -> $qaKeyRecoverPid"
[pscustomobject]@{autoSeedPid=$qaSeedPid;autoRecoverPid=$qaRecoveredPid;keySeedPid=$qaKeySeedPid;keyRecoverPid=$qaKeyRecoverPid;forceStoppedBetweenPhases=$true;seedCompletedBeforeStop=$true} |
    ConvertTo-Json | Set-Content -LiteralPath "$qaEvidence/process-pids.json" -Encoding utf8
$qaImageClass = 'com.socialpilot.app.data.ai.image.TemplateRendererDeviceTest'
Install-QA 'tmp/dat-review-pr175' 'com.socialpilot.app.qa.review175' '3a655c3014f104d1c7ad954dbe72d07bd73cb6ae'
$null = Run-QACase '175-current-pixels-4' 'com.socialpilot.app.qa.review175' '3a655c3014f104d1c7ad954dbe72d07bd73cb6ae' $qaImageClass 4
Install-QA 'tmp/minh-fix175' 'com.socialpilot.app.qa.minh175' '2894fbca934a9ae17606ca73c00e23e01ef9e82e'
$null = Run-QACase '175-resolved-pixels-4' 'com.socialpilot.app.qa.minh175' '2894fbca934a9ae17606ca73c00e23e01ef9e82e' $qaImageClass 4
Save-QAReceipt
Write-Output 'PASS remaining phases and both image sources; dedicated Inbox4 still tracked separately.'
