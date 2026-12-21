param(
 [Parameter(Mandatory)][string]$Apk,
 [Parameter(Mandatory)][string]$BuildTools,
 [Parameter(Mandatory)][string]$Output,
 [Parameter(Mandatory)][ValidateSet('oauth-qa','instrumentation-fixture','reply-candidate')][string]$Kind,
 [string]$ArtifactUrl
)
$ErrorActionPreference='Stop'
$root=(Resolve-Path "$PSScriptRoot/..").Path
$apkPath=(Resolve-Path -LiteralPath $Apk).Path
$hash=(Get-FileHash -LiteralPath $apkPath -Algorithm SHA256).Hash.ToLowerInvariant()
$metadata=Get-Content -LiteralPath (Join-Path (Split-Path $apkPath) 'output-metadata.json') -Raw | ConvertFrom-Json
$elements=@($metadata.elements | Where-Object { $_.outputFile -eq (Split-Path $apkPath -Leaf) })
if($elements.Count -ne 1){throw 'APK must match exactly one Gradle output metadata entry'}
$badging=& (Join-Path $BuildTools 'aapt.exe') dump badging $apkPath
if($LASTEXITCODE){throw 'aapt failed'}
$package=@($badging | Where-Object {$_ -match "^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'"})
if($package.Count -ne 1){throw 'Missing package metadata'}
$null=$package[0] -match "^package: name='([^']+)' versionCode='([^']+)' versionName='([^']+)'"
$applicationId=$Matches[1]; $versionCode=$Matches[2]; $versionName=$Matches[3]
if($applicationId -ne $metadata.applicationId -or $versionCode -ne [string]$elements[0].versionCode -or $versionName -ne $elements[0].versionName){throw 'APK and Gradle metadata disagree'}
$signing=& (Join-Path $BuildTools 'apksigner.bat') verify --verbose --print-certs $apkPath 2>&1
if($LASTEXITCODE){throw 'APK signature verification failed'}
$signers=@($signing | ForEach-Object {if($_ -match '^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]{64})$'){$Matches[1].ToLowerInvariant()}})
if(!$signers.Count){throw 'No signer SHA256 found'}
if((Get-FileHash -LiteralPath $apkPath -Algorithm SHA256).Hash.ToLowerInvariant() -ne $hash){throw 'APK changed during inspection'}
$head=git -C $root rev-parse HEAD
if($LASTEXITCODE){throw 'Cannot inspect source HEAD'}
$dirty=@(git -C $root status --porcelain)
if($LASTEXITCODE){throw 'Cannot inspect source status'}
# Inspection cannot establish which tree built an existing APK. Never infer readiness.
$result=[ordered]@{
 inspectedAt=[DateTimeOffset]::UtcNow.ToString('o'); artifactKind=$Kind
 artifact=[ordered]@{path=$apkPath;url=$ArtifactUrl;sha256=$hash;bytes=(Get-Item -LiteralPath $apkPath).Length}
 applicationId=$applicationId;versionName=$versionName;versionCode=$versionCode
 buildVariant=$metadata.variantName;variantEvidence='adjacent Gradle output-metadata.json; not embedded in APK'
 signerSha256=$signers;signatureVerified=$true
 inspectedSourceHead=$head;sourceDirty=($dirty.Count -gt 0)
 androidSourceSha=$null;sourceArtifactBinding='UNVERIFIED: inspection is not a build receipt'
 preflightReady=$false;status='BLOCKED'
 bindingsPresent=@('candidate Inbox/composer/dispatcher/transport/Reader/SQLite implementation; E104 fixture evidence')
 bindingsMissing=@('AppContainer authority/drafts/sender','release schema/migration/slot','key/shared claim/quota','scope lock/identity/clock','lifecycle recovery/settlement')
 testScope='APK metadata/signature inspection only; no install, Meta or AI call'
 upgradeAssessment='Compare all signer SHA256 values with installed APK; no upgrade compatibility claim'
}
$result | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath $Output -Encoding utf8
Write-Output "Metadata verified; source binding UNVERIFIED; preflight BLOCKED: $Output"
