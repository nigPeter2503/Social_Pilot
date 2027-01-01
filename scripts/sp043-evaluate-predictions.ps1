param(
    [Parameter(Mandatory=$true)][string]$Predictions,
    [Parameter(Mandatory=$true)][string]$Output,
    [ValidateSet('Legacy60','ReviewedV3')][string]$Corpus = 'Legacy60'
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$inputPath = (Resolve-Path -LiteralPath $Predictions).Path
$outputPath = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Output)
$previous = [Environment]::GetEnvironmentVariable('SP043_PREDICTIONS')
$previousCorpus = [Environment]::GetEnvironmentVariable('SP043_CORPUS')
if ($Corpus -eq 'ReviewedV3') {
    & node (Join-Path $repo 'scripts/verify-tv4-m2-protocol.cjs')
    if ($LASTEXITCODE -ne 0) { throw 'Reviewed corpus/registry validation failed.' }
}
Push-Location (Join-Path $repo 'android')
try {
    $env:SP043_PREDICTIONS = $inputPath
    $env:SP043_CORPUS = $Corpus
    & .\gradlew.bat --offline --no-daemon :app:testDebugUnitTest --tests '*PredictionImportTest' --rerun-tasks
    if ($LASTEXITCODE -ne 0) { throw 'Prediction import/evaluation failed; no result published.' }
    Copy-Item -LiteralPath 'app\build\sp043-import-result.json' -Destination $outputPath
} finally {
    [Environment]::SetEnvironmentVariable('SP043_PREDICTIONS', $previous)
    [Environment]::SetEnvironmentVariable('SP043_CORPUS', $previousCorpus)
    Pop-Location
}
