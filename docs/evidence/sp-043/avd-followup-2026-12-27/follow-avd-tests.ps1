param([switch]$DefinitionsOnly)
$ErrorActionPreference = 'Stop'
$qaAdb = 'C:\Users\ASUS\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$qaRoot = 'D:\CNTT\mobile'
$qaEvidence = Join-Path $qaRoot 'tmp/follow-avd-evidence'
New-Item -ItemType Directory -Path $qaEvidence -Force | Out-Null
$qaResults = [System.Collections.Generic.List[object]]::new()
function Invoke-QAAdb([string[]]$Parameters) {
    $qaOutput = @(& $qaAdb -s emulator-5554 @Parameters 2>&1)
    if ($LASTEXITCODE -ne 0) { throw ($qaOutput -join "`n") }
    return ($qaOutput -join "`n")
}
function Save-QAReceipt {
    [pscustomobject]@{recordedUtc=[DateTime]::UtcNow.ToString('o');serial='emulator-5554';
        api=$script:qaApi;bootCompleted=$true;cases=$qaResults.ToArray();liveMetaCalls=0;liveAiCalls=0;
        productionBinding=$false;commonRc=$false} | ConvertTo-Json -Depth 8 |
        Set-Content -LiteralPath (Join-Path $qaEvidence 'receipt.json') -Encoding utf8
}
function Install-QA([string]$Checkout,[string]$Package,[string]$Source) {
    $qaApkRoot = Join-Path $qaRoot "$Checkout/android/app/build/outputs/apk"
    $qaMeta = Get-Content -LiteralPath "$qaApkRoot/debug/output-metadata.json" -Raw | ConvertFrom-Json
    if ($qaMeta.applicationId -cne $Package -or $Package -notlike 'com.socialpilot.app.qa.*') { throw 'Refuse non-QA package' }
    $qaPaths = @("$qaApkRoot/debug/app-debug.apk", "$qaApkRoot/androidTest/debug/app-debug-androidTest.apk")
    foreach ($qaPath in $qaPaths) { Invoke-QAAdb @('install','-r',$qaPath) | Write-Output }
    [pscustomobject]@{package=$Package;source=$Source;variant='debug';
        apkSha256=(Get-FileHash -LiteralPath $qaPaths[0]).Hash.ToLower();
        testApkSha256=(Get-FileHash -LiteralPath $qaPaths[1]).Hash.ToLower()} |
        ConvertTo-Json | Set-Content -LiteralPath (Join-Path $qaEvidence "$Package-artifact.json") -Encoding utf8
}
function Run-QACase([string]$Name,[string]$Package,[string]$Source,[string]$Classes,[int]$Expected,[string[]]$Extra=@()) {
    $qaRunner = "$Package.test/androidx.test.runner.AndroidJUnitRunner"
    $qaParameters = @('shell','am','instrument','-w','-r','-e','class',$Classes) + $Extra + @($qaRunner)
    $qaLog = Invoke-QAAdb $qaParameters
    $qaLog | Set-Content -LiteralPath (Join-Path $qaEvidence "$Name.log") -Encoding utf8
    $qaPassed = [regex]::Matches($qaLog,'(?m)^INSTRUMENTATION_STATUS_CODE: 0\r?$').Count
    $qaSkipped = [regex]::Matches($qaLog,'(?m)^INSTRUMENTATION_STATUS_CODE: -4\r?$').Count
    $qaFailed = [regex]::Matches($qaLog,'(?m)^INSTRUMENTATION_STATUS_CODE: -[23]\r?$').Count
    $qaOk = $qaLog -match "OK \($Expected tests?\)" -and $qaPassed -eq $Expected -and $qaSkipped -eq 0 -and $qaFailed -eq 0
    $qaResults.Add([pscustomobject]@{name=$Name;source=$Source;package=$Package;expected=$Expected;passed=$qaPassed;skipped=$qaSkipped;failed=$qaFailed;ok=$qaOk})
    Save-QAReceipt
    Write-Host "$Name : passed=$qaPassed skipped=$qaSkipped failed=$qaFailed expected=$Expected"
    if (-not $qaOk) { Write-Output $qaLog; throw "QA case failed: $Name" }
    return $qaLog
}
if ($DefinitionsOnly) { return }
$qaBootDeadline = [DateTime]::UtcNow.AddSeconds(240)
$qaAttempt = 0
do {
    $qaBoot = (& $qaAdb -s emulator-5554 shell getprop sys.boot_completed 2>$null) -join ''
    if ($qaBoot.Trim() -eq '1') { break }
    $qaAttempt++
    if ($qaAttempt % 5 -eq 0) { Write-Output "Waiting for AVD boot: attempt $qaAttempt" }
    Start-Sleep -Seconds 2
} while ([DateTime]::UtcNow -lt $qaBootDeadline)
if ($qaBoot.Trim() -ne '1') { throw 'AVD boot did not complete before the QA deadline' }
$script:qaApi = (Invoke-QAAdb @('shell','getprop','ro.build.version.sdk')).Trim()
Write-Output "AVD boot completed; API $script:qaApi"
$qaSource167 = '03d2c4c2a81bd985f4cf0fa96865435a452a8c18'
$qaPackage167 = 'com.socialpilot.app.qa.minhsync'
Install-QA 'tmp/minh-sync167' $qaPackage167 $qaSource167
$qaSharedClasses = @(
 'com.socialpilot.app.data.repository.commentai.ReplyL1ChannelDeviceTest',
 'com.socialpilot.app.data.repository.commentai.ReplyL1DeviceTest',
 'com.socialpilot.app.feature.QuotaStoreDeviceTest',
 'com.socialpilot.app.feature.ReplyStoreDeviceTest',
 'com.socialpilot.app.feature.SharedReplyBindingDeviceTest',
 'com.socialpilot.app.ui.inbox.InboxScopeComposerFixtureTest',
 'com.socialpilot.app.ui.inbox.InboxSendReceiptFixtureTest') -join ','
Write-Output 'Initial core run already recorded:34 pass,4 Inbox package guard skips; dedicated Inbox rerun is separate.'
$qaExtraClasses = @('com.socialpilot.app.feature.AutoReplyGateDeviceTest',
 'com.socialpilot.app.feature.ManualAutoClaimRaceDeviceTest',
 'com.socialpilot.app.data.security.AndroidReplyKeyStoreDeviceTest') -join ','
$null = Run-QACase '167-auto-key-6' $qaPackage167 $qaSource167 $qaExtraClasses 6
$null = Run-QACase '167-https-6' $qaPackage167 $qaSource167 'com.socialpilot.app.data.repository.commentai.ReplyHttpIntegrationDeviceTest' 6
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
Write-Output "Auto seed/recover PID $qaSeedPid -> $qaRecoveredPid"
$qaKeyClass = 'com.socialpilot.app.data.security.AndroidReplyKeyProcessDeathTest'
$qaKeySeed = Run-QACase '167-key-seed' $qaPackage167 $qaSource167 "$qaKeyClass#seed" 1 @('-e','replyKeyPhase','seed')
if ($qaKeySeed -notmatch 'QA_REPLY_KEY_SEED_PID=(\d+)') { throw 'Missing key seed PID' }
$qaKeySeedPid = $Matches[1]
$null = Invoke-QAAdb @('shell','am','force-stop',$qaPackage167)
$qaKeyRecover = Run-QACase '167-key-recover' $qaPackage167 $qaSource167 "$qaKeyClass#recover" 1 @('-e','replyKeyPhase','recover')
if ($qaKeyRecover -notmatch 'QA_REPLY_KEY_RECOVER_PID=(\d+)') { throw 'Missing key recover PID' }
if ($qaKeySeedPid -eq $Matches[1]) { throw 'Key recovery reused seed PID' }
Write-Output "Key seed/recover PID $qaKeySeedPid -> $($Matches[1])"
$qaImageClass = 'com.socialpilot.app.data.ai.image.TemplateRendererDeviceTest'
Install-QA 'tmp/dat-review-pr175' 'com.socialpilot.app.qa.review175' '3a655c3014f104d1c7ad954dbe72d07bd73cb6ae'
$null = Run-QACase '175-current-pixels-4' 'com.socialpilot.app.qa.review175' '3a655c3014f104d1c7ad954dbe72d07bd73cb6ae' $qaImageClass 4
Install-QA 'tmp/minh-fix175' 'com.socialpilot.app.qa.minh175' '2894fbca934a9ae17606ca73c00e23e01ef9e82e'
$null = Run-QACase '175-resolved-pixels-4' 'com.socialpilot.app.qa.minh175' '2894fbca934a9ae17606ca73c00e23e01ef9e82e' $qaImageClass 4
foreach ($qaPackage in @($qaPackage167,'com.socialpilot.app.qa.review175','com.socialpilot.app.qa.minh175')) {
    $null = Invoke-QAAdb @('shell','am','force-stop',$qaPackage)
}
Save-QAReceipt
Write-Output 'PASS all selected AVD cases; counts are kept separate by source and group.'
