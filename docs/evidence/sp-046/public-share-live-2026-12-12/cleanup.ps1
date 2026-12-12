$ErrorActionPreference='Stop';$d=$PSScriptRoot
$adb='C:/Users/ASUS/AppData/Local/Android/Sdk/platform-tools/adb.exe'
if((Get-Content "$d/arm.json" -Raw).Trim() -ne '{}'){throw 'Gate still armed STOP'}
if(@(Get-NetTCPConnection -LocalPort 18888 -State Listen -ErrorAction SilentlyContinue).Count){throw 'Unexpected listener STOP'}
$preserved=$false
try {
 & $adb -s emulator-5592 shell am force-stop com.socialpilot.app.manualqa
 & $adb -s emulator-5592 shell svc wifi disable
 & $adb -s emulator-5592 shell svc data disable
 & $adb -s emulator-5592 shell cmd connectivity airplane-mode enable
 & "$d/local046.ps1" -Phase READBACK -Name offline-readback
 & "$d/local046.ps1" -Phase READBACK -Name offline-restart-readback
 $null=& "$d/local.ps1" -Phase postPrepare -Name final-grants
 & $adb -s emulator-5592 exec-out run-as com.socialpilot.app.manualqa tar -cf - databases > "$d/private/db-after.tar"
 if($LASTEXITCODE){throw 'After DB archive failed'}
 node "$d/preserve.cjs"
 if($LASTEXITCODE){throw 'Preservation comparison failed'}
 $preserved=$true
}finally {
 & $adb -s emulator-5592 install -r D:/CNTT/mobile/SP045-Live-AVD/sp045-seven-manualqa-test.apk
 if($LASTEXITCODE){throw 'Baseline restore failed'}
 $hashes=@()
 foreach($pkg in @('com.socialpilot.app.manualqa','com.socialpilot.app.manualqa.test')){
  $location=(& $adb -s emulator-5592 shell pm path $pkg)-join '';if($location -notmatch '^package:(/[^\r\n]+)'){throw 'Package missing'}
  $sum=(& $adb -s emulator-5592 shell sha256sum $Matches[1].Trim())-join '';$hash=($sum -split '\s+')[0]
  $expected=if($pkg.EndsWith('.test')){'eb56d50ef671e13a80120416b24d4928b497ce617940f7ced1bb8cac9a65149f'}else{'ae89aad6a47471f9246a35e12cd249575aec54fdaa7ff2763490021ea26d5ed7'}
  if($hash -cne $expected){throw 'Restored hash mismatch'}
  $hashes+=@{package=$pkg;sha256=$hash}
 }
 $hashes|ConvertTo-Json|Set-Content "$d/installed-restored.json"
 & $adb -s emulator-5592 shell am force-stop com.socialpilot.app.manualqa
 & $adb -s emulator-5592 shell am force-stop com.socialpilot.app.manualqa.test
 & $adb -s emulator-5592 shell svc wifi disable
 & $adb -s emulator-5592 shell svc data disable
 & $adb -s emulator-5592 shell cmd connectivity airplane-mode enable
 $airplane=((& $adb -s emulator-5592 shell settings get global airplane_mode_on)-join '').Trim()
 $routes=(& $adb -s emulator-5592 shell ip -4 route show table all)-join "`n"
 if($airplane -ne '1' -or $routes -match 'default via 10.0.2.2'){throw 'Clone not offline'}
 & $adb -s emulator-5592 shell sync
 & $adb -s emulator-5592 emu kill
 Start-Sleep -Seconds 3
 $orig=Get-Item C:/Users/ASUS/.android/avd/Pixel_9.avd/userdata-qemu.img.qcow2
 $before=Get-Content "$d/original-before.json" -Raw|ConvertFrom-Json -DateKind String
 if($orig.Length -ne $before.length -or $orig.LastWriteTimeUtc.ToString('o') -cne $before.lastWriteTimeUtc){throw 'Original image metadata changed'}
 @{status=if($preserved){'PASS'}else{'RESTORED_PRESERVATION_NOT_VERIFIED'};baselineTestApkRestored=$true;productionAppUnchanged=$true;cloneOffline=$true;cloneStopped=$true;hostGateClosed=$true;originalAvdBooted=$false;originalImageLengthAndMtimeUnchanged=$true;originalImageFullHashClaim=$false;newGetUsed=@(Get-Content "$d/ledger.json" -Raw|ConvertFrom-Json).Count;cumulativeGetUsed=8+@(Get-Content "$d/ledger.json" -Raw|ConvertFrom-Json).Count;newSnapshots=if($preserved){(Get-Content "$d/preservation.json" -Raw|ConvertFrom-Json).newSnapshots}else{$null};newAttempts=if($preserved){(Get-Content "$d/preservation.json" -Raw|ConvertFrom-Json).newAttempts}else{$null}}|ConvertTo-Json|Set-Content "$d/cleanup.json"
 Get-Content "$d/cleanup.json"
}
