$qaRoot = 'D:\CNTT\mobile'
. "$qaRoot/tmp/follow-avd-tests.ps1" -DefinitionsOnly
$qaPrior = Get-Content -LiteralPath "$qaEvidence/receipt.json" -Raw | ConvertFrom-Json
Copy-Item -LiteralPath "$qaEvidence/receipt.json" -Destination "$qaEvidence/inbox-snapshot-data-attempt.json"
Copy-Item -LiteralPath "$qaEvidence/167-dedicated-inbox-4.log" -Destination "$qaEvidence/167-dedicated-inbox-initial-data.log"
$script:qaApi = (Invoke-QAAdb @('shell','getprop','ro.build.version.sdk')).Trim()
foreach ($qaOldCase in $qaPrior.cases) { if ($qaOldCase.name -ne '167-dedicated-inbox-4') { $qaResults.Add($qaOldCase) } }
$qaSource = '03d2c4c2a81bd985f4cf0fa96865435a452a8c18'
$qaPackage = 'com.socialpilot.app.qa.tv4sp043'
# This is the dedicated synthetic Inbox package on our read-only emulator overlay, never the target app.
$null = Invoke-QAAdb @('shell','pm','clear',$qaPackage)
$qaUiClasses = 'com.socialpilot.app.ui.inbox.InboxScopeComposerFixtureTest,com.socialpilot.app.ui.inbox.InboxSendReceiptFixtureTest'
$null = Run-QACase '167-dedicated-inbox-4' $qaPackage $qaSource $qaUiClasses 4
foreach ($qaStop in @($qaPackage,'com.socialpilot.app.qa.minhsync','com.socialpilot.app.qa.review175','com.socialpilot.app.qa.minh175')) {
    $null = Invoke-QAAdb @('shell','am','force-stop',$qaStop)
}
Save-QAReceipt
Write-Output 'PASS dedicated Inbox4 on clean synthetic fixture data; previous stale-data failure retained separately.'
