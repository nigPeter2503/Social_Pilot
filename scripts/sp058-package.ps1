param([Parameter(Mandatory = $true)][string]$OauthApiBaseUrl)

$ErrorActionPreference = 'Stop'
$repoRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$originalLocation = Get-Location

function Invoke-Checked {
    param([string]$Workdir, [string]$Executable, [string[]]$Arguments)
    Push-Location -LiteralPath $Workdir
    try {
        & $Executable @Arguments
        if ($LASTEXITCODE -ne 0) {
            throw "Command failed with exit code $LASTEXITCODE in $Workdir"
        }
    } finally {
        Pop-Location
    }
}

function Artifact-Info {
    param([string]$Path)
    $item = Get-Item -LiteralPath $Path
    [ordered]@{
        file = $item.Name
        bytes = $item.Length
        sha256 = (Get-FileHash -LiteralPath $item.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
    }
}

try {
    $endpoint = $null
    if (-not [Uri]::TryCreate($OauthApiBaseUrl, [UriKind]::Absolute, [ref]$endpoint) -or
            $endpoint.Scheme -ne 'https' -or $endpoint.UserInfo -or
            $endpoint.Query -or $endpoint.Fragment -or
            -not $OauthApiBaseUrl.EndsWith('/')) {
        throw 'Provide an explicit HTTPS OAuth base URL ending in /, without credentials, query or fragment.'
    }
    Set-Location -LiteralPath $repoRoot
    $revision = (& git rev-parse --verify HEAD).Trim()
    if ($LASTEXITCODE -ne 0) { throw 'Cannot identify Git revision.' }
    $dirty = @(& git status --porcelain=v1 --untracked-files=normal)
    if ($LASTEXITCODE -ne 0 -or $dirty.Count -gt 0) {
        throw 'Build from a clean checkout. Commit or move local changes first.'
    }
    $tracked = @(& git ls-files)
    if ($LASTEXITCODE -ne 0) { throw 'Cannot inspect tracked files.' }
    $privateFiles = @($tracked | Where-Object {
        $_ -match '(^|/)(local\.properties|google-services\.json|\.env(?:\.[^/]*)?)$|\.(jks|keystore)$' -and
        $_ -notmatch '(^|/)\.env\.example$'
    })
    if ($privateFiles.Count -gt 0) {
        throw "Tracked private configuration found: $($privateFiles -join ', ')"
    }

    Invoke-Checked (Join-Path $repoRoot 'android') '.\gradlew.bat' @(
        ':app:assembleDebug', ':app:testDebugUnitTest', ':app:lintDebug', '--console=plain',
        "-PsocialpilotOauthApiBaseUrl=$OauthApiBaseUrl")
    Invoke-Checked (Join-Path $repoRoot 'backend') '.\gradlew.bat' @(
        'test', 'bootJar', '--console=plain')

    $outputRoot = [IO.Path]::GetFullPath((Join-Path $repoRoot 'dist'))
    $folder = 'sp058-{0}-{1}-{2}' -f $revision.Substring(0, 7),
        [DateTime]::UtcNow.ToString('yyyyMMddTHHmmssZ'),
        [Guid]::NewGuid().ToString('N').Substring(0, 6)
    $output = [IO.Path]::GetFullPath((Join-Path $outputRoot $folder))
    if (-not $output.StartsWith($outputRoot + [IO.Path]::DirectorySeparatorChar,
            [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Output path escaped the repository dist directory.'
    }
    New-Item -ItemType Directory -Path $outputRoot -Force -ErrorAction Stop | Out-Null
    New-Item -ItemType Directory -Path $output -ErrorAction Stop | Out-Null

    $apk = Join-Path $repoRoot 'android\app\build\outputs\apk\debug\app-debug.apk'
    $jar = Join-Path $repoRoot 'backend\build\libs\socialpilot-backend-0.1.0.jar'
    foreach ($file in @($apk, $jar)) {
        if (-not (Test-Path -LiteralPath $file -PathType Leaf)) {
            throw "Expected build artifact missing: $file"
        }
        Copy-Item -LiteralPath $file -Destination $output -ErrorAction Stop
    }
    $source = Join-Path $output 'socialpilot-source.zip'
    & git archive --format=zip "--output=$source" HEAD
    if ($LASTEXITCODE -ne 0) { throw 'Git source archive failed.' }

    $manifest = [ordered]@{
        schemaVersion = 2
        androidConfiguration = [ordered]@{
            oauthApiBaseUrl = $OauthApiBaseUrl
            variant = 'debug'
        }
        revision = $revision
        createdAtUtc = [DateTime]::UtcNow.ToString('o')
        verification = @(
            'android: :app:assembleDebug :app:testDebugUnitTest :app:lintDebug',
            'backend: test bootJar')
        artifacts = @(
            (Artifact-Info (Join-Path $output 'app-debug.apk')),
            (Artifact-Info (Join-Path $output 'socialpilot-backend-0.1.0.jar')),
            (Artifact-Info $source))
    }
    $manifestPath = Join-Path $output 'build-manifest.json'
    $manifest | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath $manifestPath -Encoding utf8
    Write-Output "Package: $output"
    Write-Output "Revision: $revision"
    Write-Output "Manifest: $manifestPath"
} finally {
    Set-Location -LiteralPath $originalLocation
}
