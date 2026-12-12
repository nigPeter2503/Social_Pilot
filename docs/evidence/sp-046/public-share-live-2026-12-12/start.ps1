$ErrorActionPreference='Stop'
$dir=$PSScriptRoot;$repo='D:/CNTT/mobile/Social_Pilot-SP046-production'
$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe'
$emulator='C:/Users/ASUS/AppData/Local/Android/Sdk/emulator/emulator.exe'
if(@(Get-NetTCPConnection -LocalPort 18888 -State Listen -ErrorAction SilentlyContinue).Count){throw 'Unexpected listener STOP'}
if(((& $adb devices)-join '') -match 'emulator-'){throw 'Unexpected running emulator STOP'}
$manifest=Get-Content "$dir/test-manifest.json" -Raw|ConvertFrom-Json
$paths=@{'sp045-seven-manualqa-app.apk'=$manifest.productionAppSha256;'sp046-public-share-manualqa-test.apk'=$manifest.testApkSha256;'sp045-seven-manualqa-test.apk'='eb56d50ef671e13a80120416b24d4928b497ce617940f7ced1bb8cac9a65149f'}
$hashes=@();foreach($name in $paths.Keys){$actual=(Get-FileHash "D:/CNTT/mobile/SP045-Live-AVD/$name" -Algorithm SHA256).Hash.ToLowerInvariant();if($actual -cne $paths[$name]){throw 'APK hash mismatch STOP'};$hashes+=@{file=$name;sha256=$actual}}
$sourceManifest=$manifest
foreach($file in $sourceManifest.harnessOverlay){if((Get-FileHash "$repo/$($file.path)" -Algorithm SHA256).Hash.ToLowerInvariant() -cne $file.sha256){throw 'Source hash mismatch STOP'}}
$signer='C:/Users/ASUS/AppData/Local/Android/Sdk/build-tools/36.0.0/apksigner.bat'
$certs=@();foreach($name in @('sp045-seven-manualqa-app.apk','sp046-public-share-manualqa-test.apk')){
 $output=(& $signer verify --print-certs "D:/CNTT/mobile/SP045-Live-AVD/$name" 2>$null)-join "`n"
 if($LASTEXITCODE -ne 0 -or $output -notmatch ('Signer #1 certificate SHA-256 digest: '+$manifest.signerSha256)){throw 'Signer mismatch STOP'}
 $certs+=@{file=$name;signerSha256=$manifest.signerSha256}
}
@{apkHashes=$hashes;certificates=$certs;sourceOverlay='MATCH';sourceCommit=$sourceManifest.sourceCommit}|ConvertTo-Json -Depth 10|Set-Content "$dir/hash-signature-preflight.json"
$gate=Start-Process (Get-Command node).Source -ArgumentList "$dir/gate.cjs" -WindowStyle Hidden -PassThru -RedirectStandardOutput "$dir/gate.out" -RedirectStandardError "$dir/gate.err"
$deadline=[DateTime]::UtcNow.AddSeconds(8)
do{Start-Sleep -Milliseconds 200;$listeners=@(Get-NetTCPConnection -LocalPort 18888 -State Listen -ErrorAction SilentlyContinue)}while(!$listeners.Count -and [DateTime]::UtcNow -lt $deadline)
if($listeners.Count -ne 1 -or $listeners[0].OwningProcess -ne $gate.Id){throw 'Listener not ready STOP before boot'}
$gate.Id|Set-Content "$dir/gate.pid"
$listenerAt=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
$env:ANDROID_AVD_HOME='D:/CNTT/mobile/SP045-Live-AVD'
if([IO.File]::ReadAllText("$env:ANDROID_AVD_HOME/SP045_Live.ini") -notmatch 'path=D:\\CNTT\\mobile\\SP045-Live-AVD\\SP045_Live.avd'){throw 'Clone path mismatch STOP'}
$vm=Start-Process $emulator -ArgumentList @('-avd','SP045_Live','-port','5592','-no-snapshot-load','-no-snapshot-save','-no-boot-anim','-no-window','-no-audio','-http-proxy','http://127.0.0.1:18888') -WindowStyle Hidden -PassThru -RedirectStandardOutput "$dir/boot.txt" -RedirectStandardError "$dir/boot.err"
@{hostGate='DENY_DEFAULT_BEFORE_BOOT';listenerPid=$gate.Id;listenerVerifiedAt=$listenerAt;emulatorPid=$vm.Id;bootStartedAt=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds();clonePath='D:/CNTT/mobile/SP045-Live-AVD/SP045_Live.avd';priorUsedGet=8;maxTotalGet=23;originalAvdBooted=$false}|ConvertTo-Json|Set-Content "$dir/start.json"
Get-Content "$dir/start.json"
