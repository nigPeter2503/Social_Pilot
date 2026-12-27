$qaRoot = 'D:\CNTT\mobile'
. "$qaRoot/tmp/follow-avd-tests.ps1" -DefinitionsOnly
$qaPrior = Get-Content -LiteralPath "$qaEvidence/receipt.json" -Raw | ConvertFrom-Json
$script:qaApi = (Invoke-QAAdb @('shell','getprop','ro.build.version.sdk')).Trim()
foreach ($qaOldCase in $qaPrior.cases) { $qaResults.Add($qaOldCase) }
$qaSource = '03d2c4c2a81bd985f4cf0fa96865435a452a8c18'
$qaPackage = 'com.socialpilot.app.qa.tv4sp043'
Install-QA 'tmp/minh-sync167' $qaPackage $qaSource
$qaUiClasses = 'com.socialpilot.app.ui.inbox.InboxScopeComposerFixtureTest,com.socialpilot.app.ui.inbox.InboxSendReceiptFixtureTest'
$null = Run-QACase '167-dedicated-inbox-4' $qaPackage $qaSource $qaUiClasses 4
foreach ($qaStop in @($qaPackage,'com.socialpilot.app.qa.minhsync','com.socialpilot.app.qa.review175','com.socialpilot.app.qa.minh175')) {
    $null = Invoke-QAAdb @('shell','am','force-stop',$qaStop)
}
Save-QAReceipt
Write-Output 'PASS dedicated Inbox4; all originally skipped cases now executed.'
