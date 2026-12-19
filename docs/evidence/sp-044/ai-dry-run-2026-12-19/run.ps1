param(
    [Parameter(Mandatory)][string]$CommentCheckout,
    [Parameter(Mandatory)][string]$ReportCheckout,
    [string]$OutputDirectory = (Join-Path ([IO.Path]::GetTempPath()) ("socialpilot-ai-dry-run-" + [guid]::NewGuid().ToString('N'))),
    [string]$GradleExecutable,
    [switch]$PrepareOnly
)

$ErrorActionPreference = 'Stop'
$corpusCheckout = & git -C $PSScriptRoot rev-parse --show-toplevel
if ($LASTEXITCODE) { throw 'Run from the dry-run folder in a Git checkout.' }
$commentRoot = (Resolve-Path -LiteralPath $CommentCheckout).Path
$reportRoot = (Resolve-Path -LiteralPath $ReportCheckout).Path
$output = (New-Item -ItemType Directory -Force -Path $OutputDirectory).FullName
$validator = Join-Path $PSScriptRoot 'validate.cjs'
$initScript = Join-Path $PSScriptRoot 'fixture.init.gradle'
$pins = @($output, $corpusCheckout, $commentRoot, $reportRoot)
if ($GradleExecutable) { $GradleExecutable = (Resolve-Path -LiteralPath $GradleExecutable).Path }

& node $validator prepare @pins
if ($LASTEXITCODE) { throw 'Pinned inputs failed validation.' }
Push-Location $corpusCheckout
try {
    foreach ($check in @('verify-sp044-corpus-review-v2-20261218.cjs','verify-sp044-owner-faq-approval-20261218.cjs')) {
        & node "docs/$check"
        if ($LASTEXITCODE) { throw "Failed corpus or FAQ validator: $check" }
    }
} finally { Pop-Location }
if ($PrepareOnly) {
    Write-Output "Prepared inputs in $output"
    return
}

function Invoke-FixtureTests([string]$Checkout, [string]$Suite, [string[]]$Filters) {
    $env:TV4_AI_QA_SUITE = $Suite
    $android = Join-Path $Checkout 'android'
    $gradle = if ($GradleExecutable) { $GradleExecutable }
              elseif ($env:OS -eq 'Windows_NT') { Join-Path $android 'gradlew.bat' }
              else { Join-Path $android 'gradlew' }
    $arguments = @('--offline','--no-daemon','--max-workers=2','--init-script', $initScript,
        ':app:testDebugUnitTest', '--rerun')
    foreach ($filter in $Filters) { $arguments += @('--tests', $filter) }
    $log = Join-Path $output "$Suite-build.txt"
    Push-Location $android
    try {
        & $gradle @arguments *> $log
        $code = $LASTEXITCODE
        Get-Content -LiteralPath $log -Tail 12
        if ($code) { throw "Gradle fixture suite failed: $log" }
    } finally { Pop-Location }
}

$oldOutput = $env:TV4_AI_QA_OUTPUT
$oldSuite = $env:TV4_AI_QA_SUITE
$oldSource = $env:TV4_AI_QA_SOURCE
try {
    $env:TV4_AI_QA_OUTPUT = $output
    $env:TV4_AI_QA_SOURCE = $PSScriptRoot
    Invoke-FixtureTests $commentRoot 'comment' @('*CommentDryRunTest','*CommentAiServiceTest','*BudgetLedgerTest','*DryRunBudgetTest')
    Invoke-FixtureTests $reportRoot 'report' @('*ReportDryRunTest','*WeeklyReportBackendTest','*WeeklyReportDuplicateFieldsTest')
} finally {
    $env:TV4_AI_QA_OUTPUT = $oldOutput
    $env:TV4_AI_QA_SUITE = $oldSuite
    $env:TV4_AI_QA_SOURCE = $oldSource
}
& node $validator finalize @pins
if ($LASTEXITCODE) { throw 'Dry-run result failed reconciliation.' }
Write-Output "Dry-run artifacts in $output"
