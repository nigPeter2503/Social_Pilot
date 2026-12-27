#requires -Version 7.0
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Manifest,
    [Parameter(Mandatory)][string]$Repository,
    [switch]$Apply
)
$ErrorActionPreference = 'Stop'

function Read-Git([string[]]$GitArguments) {
    $result = @(& git -C $Repository @GitArguments 2>&1)
    if ($LASTEXITCODE -ne 0) { throw ($result -join "`n") }
    return $result
}

$manifestPath = (Resolve-Path -LiteralPath $Manifest).Path
$packetRoot = Split-Path -Parent $manifestPath
$packet = Get-Content -LiteralPath $manifestPath -Raw | ConvertFrom-Json
if ($packet.schemaVersion -ne 1) { throw 'Unsupported manifest schema' }
foreach ($sha in @($packet.baseCommit, $packet.targetCommit)) {
    if ($sha -notmatch '^[0-9a-f]{40}$') { throw 'Invalid commit in manifest' }
}
if ($packet.importBranch -notmatch '^handoff/tv4-[a-z0-9-]+$') {
    throw 'Invalid import branch; expected a dedicated handoff/tv4-* branch'
}
if (!$packet.bundle.file -or
    [IO.Path]::GetFileName($packet.bundle.file) -cne $packet.bundle.file -or
    $packet.bundle.file.Contains('\') -or $packet.bundle.file.Contains('/') -or
    $packet.bundle.sha256 -notmatch '^[0-9a-f]{64}$') {
    throw 'Invalid bundle filename or digest'
}
$bundlePath = Join-Path $packetRoot $packet.bundle.file
$actualDigest = (Get-FileHash -LiteralPath $bundlePath -Algorithm SHA256).Hash.ToLowerInvariant()
if ($actualDigest -cne $packet.bundle.sha256) { throw 'Bundle checksum mismatch' }

$null = Read-Git -GitArguments @('rev-parse', '--git-dir')
$null = Read-Git -GitArguments @('cat-file', '-e', "$($packet.baseCommit)^{commit}")
$null = Read-Git -GitArguments @('bundle', 'verify', $bundlePath)
$heads = @(Read-Git -GitArguments @('bundle', 'list-heads', $bundlePath))
if ($heads.Count -ne 1 -or $heads[0] -cne "$($packet.targetCommit) HEAD") {
    throw 'Bundle HEAD does not match manifest target'
}
if (!$Apply) {
    Write-Output "VERIFIED $($packet.targetCommit); no refs or worktree changed. Add -Apply to import."
    return
}

$dirty = @(Read-Git -GitArguments @('status', '--porcelain'))
if ($dirty.Count) { throw 'Recipient worktree has changes; use a clean clone' }
$ref = "refs/heads/$($packet.importBranch)"
$existing = @(Read-Git -GitArguments @('for-each-ref', '--format=%(refname)', $ref))
if ($existing -contains $ref) { throw 'Import branch already exists; no branch overwritten' }

# Import creates a new branch only. It never checks out, resets, merges or pushes.
$null = Read-Git -GitArguments @('fetch', '--no-tags', '--no-write-fetch-head', $bundlePath, "HEAD:$ref")
$imported = @(Read-Git -GitArguments @('rev-parse', $ref))
if ($imported.Count -ne 1 -or $imported[0] -cne $packet.targetCommit) {
    throw 'Imported branch does not match manifest target'
}
$null = Read-Git -GitArguments @('merge-base', '--is-ancestor', $packet.baseCommit, $ref)
Write-Output "IMPORTED $ref at $($packet.targetCommit). Current branch and worktree unchanged."
