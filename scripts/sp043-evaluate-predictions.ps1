param([Parameter(Mandatory=$true)][string]$Predictions, [Parameter(Mandatory=$true)][string]$Output)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$inputPath = (Resolve-Path -LiteralPath $Predictions).Path
$outputPath = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Output)
$previous = [Environment]::GetEnvironmentVariable('SP043_PREDICTIONS')
Push-Location (Join-Path $repo 'android')
try {
    $env:SP043_PREDICTIONS = $inputPath
    & .\gradlew.bat --offline --no-daemon :app:testDebugUnitTest --tests '*PredictionImportTest' --rerun-tasks
    if ($LASTEXITCODE -ne 0) { throw 'Prediction import/evaluation failed; no result published.' }
    Copy-Item -LiteralPath 'app\build\sp043-import-result.json' -Destination $outputPath
} finally {
    [Environment]::SetEnvironmentVariable('SP043_PREDICTIONS', $previous)
    Pop-Location
}
