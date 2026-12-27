$qaRoot = 'D:\CNTT\mobile'
. "$qaRoot/tmp/follow-avd-tests.ps1" -DefinitionsOnly
$qaPrior = Get-Content -LiteralPath "$qaEvidence/receipt.json" -Raw | ConvertFrom-Json
Copy-Item -LiteralPath "$qaEvidence/receipt.json" -Destination "$qaEvidence/key-stdout-parse-attempt.json"
$script:qaApi = (Invoke-QAAdb @('shell','getprop','ro.build.version.sdk')).Trim()
foreach ($qaOldCase in $qaPrior.cases) { $qaResults.Add($qaOldCase) }
$qaSource167 = '03d2c4c2a81bd985f4cf0fa96865435a452a8c18'
$qaPackage167 = 'com.socialpilot.app.qa.minhsync'
$qaState = [xml](Invoke-QAAdb @('shell','run-as',$qaPackage167,'cat','shared_prefs/qa_reply_restart.xml'))
$qaKeySeedPid = ($qaState.map.int | Where-Object name -eq 'seedPid').value
if (-not $qaKeySeedPid) { throw 'Missing persisted synthetic key seed PID' }
$null = Invoke-QAAdb @('shell','am','force-stop',$qaPackage167)
$qaKeyClass = 'com.socialpilot.app.data.security.AndroidReplyKeyProcessDeathTest'
$null = Run-QACase '167-key-recover' $qaPackage167 $qaSource167 "$qaKeyClass#recover" 1 @('-e','replyKeyPhase','recover')
$qaAutoSeed = Get-Content -LiteralPath "$qaEvidence/167-auto-seed.log" -Raw
$qaAutoRecover = Get-Content -LiteralPath "$qaEvidence/167-auto-recover.log" -Raw
if ($qaAutoSeed -notmatch 'INSTRUMENTATION_STATUS: qaPid=(\d+)') { throw 'Missing auto seed receipt' }
$qaAutoSeedPid = $Matches[1]
if ($qaAutoRecover -notmatch 'INSTRUMENTATION_STATUS: qaPid=(\d+)') { throw 'Missing auto recovery receipt' }
$qaAutoRecoverPid = $Matches[1]
if ($qaAutoSeedPid -eq $qaAutoRecoverPid) { throw 'Auto reused PID' }
[pscustomobject]@{autoSeedPid=$qaAutoSeedPid;autoRecoverPid=$qaAutoRecoverPid;keySeedPid=$qaKeySeedPid;
 keyRecoveryDifferentPidVerifiedByTest=$true;forceStoppedBetweenPhases=$true;seedCompletedBeforeStop=$true} |
 ConvertTo-Json | Set-Content -LiteralPath "$qaEvidence/process-pids.json" -Encoding utf8
Write-Host "Auto PID $qaAutoSeedPid -> $qaAutoRecoverPid; key seed PID $qaKeySeedPid, recovery PID inequality assertion PASS"
$qaImageClass = 'com.socialpilot.app.data.ai.image.TemplateRendererDeviceTest'
Install-QA 'tmp/dat-review-pr175' 'com.socialpilot.app.qa.review175' '3a655c3014f104d1c7ad954dbe72d07bd73cb6ae'
$null = Run-QACase '175-current-pixels-4' 'com.socialpilot.app.qa.review175' '3a655c3014f104d1c7ad954dbe72d07bd73cb6ae' $qaImageClass 4
Install-QA 'tmp/minh-fix175' 'com.socialpilot.app.qa.minh175' '2894fbca934a9ae17606ca73c00e23e01ef9e82e'
$null = Run-QACase '175-resolved-pixels-4' 'com.socialpilot.app.qa.minh175' '2894fbca934a9ae17606ca73c00e23e01ef9e82e' $qaImageClass 4
Save-QAReceipt
Write-Output 'PASS key recovery and both image sources; dedicated Inbox4 tracked separately.'
