$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path $PSScriptRoot -Parent
$suiteFiles = Get-ChildItem "$repoRoot/android/app/build/test-results/testDebugUnitTest/TEST-*.xml"
$jvm = [ordered]@{ suites = $suiteFiles.Count; tests = 0; failures = 0; errors = 0; skipped = 0 }
foreach ($suiteFile in $suiteFiles) {
    [xml]$suite = Get-Content -LiteralPath $suiteFile.FullName
    foreach ($key in @('tests', 'failures', 'errors', 'skipped')) { $jvm[$key] += [int]$suite.testsuite.$key }
}
$build = Get-Content "$PSScriptRoot/sp-046-production-build.txt" -Raw
$lint = Get-Content "$repoRoot/android/app/build/reports/lint-results-debug.txt" -Raw
$devices = foreach ($device in @('emulator-5590', 'emulator-5592')) {
    $room = Get-Content "$PSScriptRoot/sp-046-$device-room.txt" -Raw
    $restart = Get-Content "$PSScriptRoot/sp-046-$device-restart.txt" -Raw
    [ordered]@{
        device = $device
        api = $(if ($device -eq 'emulator-5590') { 23 } else { 36 })
        roomTests = 16
        roomPassed = $room -match 'OK \(16 tests\)'
        processDeathInvocations = 2
        processDeathPassed = ([regex]::Matches($restart, 'OK \(1 test\)').Count -eq 2)
        offlineVerified = $restart -match 'Active default network: none'
        provider = 'MO_PHONG'
        persistence = 'Room projection candidate over full v5 roots; Snapshot history port simulated'
    }
}
$sourceFiles = @(
    Get-Item "$repoRoot/android/app/src/main/java/com/socialpilot/app/core/AppContainer.java"
    Get-Item "$repoRoot/android/app/src/main/java/com/socialpilot/app/domain/analytics/AnalyticsSource.java"
    Get-Item "$repoRoot/android/app/src/main/java/com/socialpilot/app/data/repository/analytics/DefaultAnalyticsRepository.java"
    Get-Item "$repoRoot/android/app/src/main/java/com/socialpilot/app/data/repository/analytics/AnalyticsProductionFactory.java"
    Get-ChildItem "$repoRoot/android/app/src/main/java/com/socialpilot/app/data/local/analytics" -Filter '*.java'
    Get-ChildItem "$repoRoot/android/app/src/androidTest/java/com/socialpilot/app/data/local/analytics" -Filter '*.java'
    Get-Item "$repoRoot/android/app/src/test/java/com/socialpilot/app/data/repository/analytics/SnapshotProjectionRegistryTest.java"
)
$files = foreach ($file in ($sourceFiles | Sort-Object FullName)) {
    [ordered]@{ path = $file.FullName.Substring($repoRoot.Length + 1).Replace('\', '/'); sha256 = (Get-FileHash $file.FullName -Algorithm SHA256).Hash.ToLowerInvariant() }
}
ConvertTo-Json -InputObject @($files) -Depth 8 | Set-Content "$PSScriptRoot/sp-046-production-file-manifest.json" -Encoding utf8
$result = [ordered]@{
    ticket = 'SP-046'; date = '2026-12-01'; timezone = 'Asia/Saigon'
    mainFetchedAndRemoteVerified = '8f1438f8a1a861d5bfd79a92b260ddc2e581ede5'
    branch = 'feat/sp-046-production-projection'; workingTreeChanges = $true
    validatedSourceRevision = 'f02fdc2948a9e83299374d29f8a6f673ae06244e'
    publicationBase = '1bbf86b1e61c4060ada05f47f54021a12f2053f7'
    captureBasis = 'workingTreeChanges retains capture-time provenance; source hashes match validatedSourceRevision'
    sourceManifest = 'sp-046-production-file-manifest.json'
    candidateCompared = 'bfa61be799ef96a1c4543c50c407d470c8405c94'
    candidateDependencyMerged = $false
    jdk = 'Temurin 21.0.13+9'; gradle = '8.13 offline'; minSdk = 23
    buildPassed = $build.Contains('BUILD SUCCESSFUL'); jvm = $jvm
    lintPassed = $lint -match '0 errors, 9 warnings'; lintErrors = 0; lintWarnings = 9
    devices = @($devices)
    analyticsFixtureChecks = 75
    productionDatabaseVersion = 5; productionSnapshotRegistered = $false; productionProjectionRegistered = $false
    defaultBinding = 'DEPENDENCIES_UNAVAILABLE'
    combinedSnapshotProjectionMigration = 'NOT_RUN_PENDING_ASSIGNED_SLOT'
    projectionOnlyCandidateMigration = 'PROPOSED_5_6_TEST_ONLY'
    queryPlan = 'Projection latest(queryKey,sequence) composite index; Snapshot SQL NOT_RUN on this branch'
    liveReconciliation = 'NOT_RUN'; metaRequests = 0
    limitations = @('SnapshotDao mapper history is simulated, not the unmerged RoomSnapshotDao.',
        'Production combined schema, collector/lifecycle bridge and cleanup are not enabled.',
        'No live compatible T1/T2 or SP-047 production ACK.', 'Full UI instrumentation not run.')
    correctedFailures = @('JDK25 unit-test task creation; switched to locked JDK21.',
        'Test database close used try-with-resources; corrected to finally.',
        'API24 Map helpers removed; minSdk remains23.',
        'Nullable attempt timestamp unboxing reproduced on both APIs and fixed; registration tests include empty history.')
}
$result | ConvertTo-Json -Depth 10 | Set-Content "$PSScriptRoot/sp-046-production-results-2026-12-01.json" -Encoding utf8
if (!$result.buildPassed -or !$result.lintPassed -or $jvm.failures -or $jvm.errors -or ($devices | Where-Object { !$_.roomPassed -or !$_.processDeathPassed -or !$_.offlineVerified })) {
    throw 'SP-046 independent checks are not all green; inspect results and logs.'
}
$result | ConvertTo-Json -Depth 5
